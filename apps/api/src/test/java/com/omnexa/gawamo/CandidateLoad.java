package com.omnexa.gawamo;

import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static java.util.concurrent.TimeUnit.*;
import static org.assertj.core.api.Assertions.assertThat;

final class CandidateLoad {
    record Sample(long offsetMs,String route,int status,long micros) {}
    record User(IdentityIT.Browser browser,String offering,LocalDate day,byte[] booking) {
        Sample request(long offset,int step) throws Exception {
            String route=switch (step%10) {
                case 0 -> "booking";
                case 1,4,7 -> "browse";
                case 2,5,8 -> "detail";
                default -> "availability";
            };
            String path=switch (route) {
                case "booking" -> "/bookings";
                case "browse" -> "/offerings?limit=20";
                case "detail" -> "/offerings/"+offering;
                default -> "/offerings/"+offering+"/slots?from="+day+"&to="+day;
            };
            long begin=System.nanoTime();
            int status;
            try {
                status=(route.equals("booking")
                        ?browser.raw("POST",path,"application/json",booking,IdentityIT.ORIGIN,browser.csrf,UUID.randomUUID())
                        :browser.raw("GET",path,null,new byte[0],null,null,null)).statusCode();
            } catch (java.io.IOException error) {
                status=0;
            }
            return new Sample(offset,route,status,NANOSECONDS.toMicros(System.nanoTime()-begin));
        }
    }

    private static List<User> prepare(IdentityIT api) throws Exception {
        var users=new ArrayList<User>();
        var offerings=new ArrayList<String>();
        var fixture=new BookingChecks(api);
        try (var setup=Executors.newSingleThreadScheduledExecutor()) {
            for (int batch=0;batch<10;batch++) {
                int index=batch;
                setup.schedule(() -> {
                    for (int provider=0;provider<2;provider++) {
                        var owner=fixture.provider();
                        for (int service=0;service<3;service++) offerings.add(fixture.offer(owner,true));
                    }
                    for (int client=0;client<10;client++) {
                        String offering=offerings.get((index*6+client)%offerings.size());
                        if (users.isEmpty()) users.add(fixture.firstLoadUser(offering));
                        else {
                            var buyer=api.new Browser().active();
                            users.add(fixture.loadUser(buyer,BookingChecks.address(buyer),offering));
                        }
                    }
                    System.out.println("Candidate fixture: "+users.size()+" customers, "+offerings.size()+" offerings");
                    return null;
                },index==0?0:61,SECONDS).get();
            }
        }
        return users;
    }

    private static long deadlocks(IdentityIT api) {
        return api.db.queryForObject("SELECT deadlocks FROM pg_stat_database WHERE datname=current_database()",Long.class);
    }

    static void run(IdentityIT api) throws Exception {
        assertThat(api.env.getProperty("app.env")).isEqualTo("test");
        assertThat(api.db.queryForObject("SELECT count(*) FROM booking.bookings",Integer.class)).isZero();
        var users=prepare(api);
        assertThat(users).hasSize(100);
        assertThat(api.db.queryForObject("SELECT count(*) FROM providers.profiles",Integer.class)).isEqualTo(20);
        assertThat(api.db.queryForObject("SELECT count(*) FROM catalog.offerings WHERE status='PUBLISHED'",Integer.class)).isEqualTo(60);
        var start=System.nanoTime();
        long before=deadlocks(api);
        var samples=new ConcurrentLinkedQueue<Sample>();
        var waits=new AtomicInteger();
        var jobs=new ArrayList<Future<?>>();
        try (var workers=Executors.newVirtualThreadPerTaskExecutor()) {
            for (int index=0;index<users.size();index++) {
                int number=index;
                jobs.add(workers.submit(() -> {
                    int step=number;
                    long due=start+MILLISECONDS.toNanos(number*300L);
                    while (due<start+SECONDS.toNanos(150)) {
                        NANOSECONDS.sleep(due-System.nanoTime());
                        long offset=NANOSECONDS.toMillis(System.nanoTime()-start);
                        if (offset>=150000) break;
                        samples.add(users.get(number).request(offset,step++));
                        due=Math.max(due+SECONDS.toNanos(1),System.nanoTime());
                    }
                    return null;
                }));
            }
            while (System.nanoTime()-start<SECONDS.toNanos(150)) {
                int waiting=api.db.queryForObject("""
                        SELECT count(*) FROM pg_stat_activity WHERE datname=current_database() AND wait_event_type='Lock'
                        """,Integer.class);
                waits.accumulateAndGet(waiting,Math::max);
                SECONDS.sleep(1);
            }
            for (var job:jobs) job.get();
        }
        var steady=samples.stream().filter(sample -> sample.offsetMs()>=30000).toList();
        var reads=steady.stream().filter(sample -> !sample.route().equals("booking")).toList();
        var commands=steady.stream().filter(sample -> sample.route().equals("booking")).toList();
        long errors=reads.stream().filter(sample -> sample.status()!=200).count()
                +commands.stream().filter(sample -> sample.status()!=201).count();
        long deadlocks=deadlocks(api)-before;
        int persisted=api.db.queryForObject("SELECT count(*) FROM booking.bookings WHERE status='PENDING'",Integer.class);
        var report=Map.of("measuredAt",Instant.now().toString(),"rampSeconds",30,"steadySeconds",120,"users",users.size(),
                "peakWaiting",waits.get(),"deadlocks",deadlocks,"pending",persisted,"samples",samples);
        api.json.writeValue(Path.of("target","candidate-load.json").toFile(),report);
        System.out.printf(Locale.ROOT,"T21 steady: reads=%d p95=%.3fms commands=%d p95=%.3fms unexpected=%d/%d expectedConflicts=0 peakWaiting=%d deadlocks=%d pending=%d%n",
                reads.size(),p95(reads),commands.size(),p95(commands),errors,steady.size(),waits.get(),deadlocks,persisted);
        assertThat(samples.stream().filter(sample -> sample.status()==201).count()).isEqualTo(persisted);
        assertThat(deadlocks).isZero();
        assertThat(p95(reads)).isLessThan(500);
        assertThat(p95(commands)).isLessThan(1000);
        assertThat(errors*100).isLessThan(steady.size());
    }

    private static double p95(List<Sample> samples) {
        long[] times=samples.stream().mapToLong(Sample::micros).sorted().toArray();
        return times[(int)Math.ceil(times.length*0.95)-1]/1000.0;
    }
}