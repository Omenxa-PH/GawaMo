package com.omnexa.gawamo;

import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.assertThat;

final class RetentionDryRun {
    enum Kind { PENDING, REJECTED_VERIFICATION, LOG, BACKUP }
    enum Review { CLEAR, PROTECTED, UNKNOWN }
    enum Result { ELIGIBLE, RECENT, EXCLUDED, BLOCKED }
    record Entry(Kind kind,Instant since,Review review) {
        Result classify(Instant now) {
            if (review==Review.PROTECTED) return Result.EXCLUDED;
            if (review!=Review.CLEAR || since==null || since.isAfter(now)) return Result.BLOCKED;
            Duration age=kind==Kind.PENDING?Duration.ofHours(24):Duration.ofDays(30);
            return since.isBefore(now.minus(age))?Result.ELIGIBLE:Result.RECENT;
        }
    }

    static Map<Kind,Map<Result,Long>> counts(List<Entry> inventory,Instant now) {
        Map<Kind,Map<Result,Long>> counts=new EnumMap<>(Kind.class);
        for (Kind kind:Kind.values()) counts.put(kind,new EnumMap<>(Result.class));
        for (Entry entry:inventory) counts.get(entry.kind()).merge(entry.classify(now),1L,Long::sum);
        for (var bucket:counts.values()) if (bucket.isEmpty()) bucket.put(Result.BLOCKED,1L);
        return counts;
    }

    static void verify(IdentityIT api) {
        Instant now=api.time().instant();
        Instant yesterday=now.minus(Duration.ofHours(24));
        Instant month=now.minus(Duration.ofDays(30));
        var sample=counts(List.of(
                new Entry(Kind.PENDING,yesterday,Review.CLEAR),new Entry(Kind.PENDING,yesterday.minusSeconds(1),Review.CLEAR),
                new Entry(Kind.PENDING,month,Review.PROTECTED),new Entry(Kind.REJECTED_VERIFICATION,month,Review.CLEAR),
                new Entry(Kind.REJECTED_VERIFICATION,month.minusSeconds(1),Review.CLEAR),
                new Entry(Kind.REJECTED_VERIFICATION,month.minusSeconds(1),Review.PROTECTED),
                new Entry(Kind.LOG,month.minusSeconds(1),Review.CLEAR),new Entry(Kind.BACKUP,null,Review.CLEAR),
                new Entry(Kind.BACKUP,month.minusSeconds(1),Review.UNKNOWN)),now);
        assertThat(sample.get(Kind.PENDING)).isEqualTo(Map.of(Result.ELIGIBLE,1L,Result.RECENT,1L,Result.EXCLUDED,1L));
        assertThat(sample.get(Kind.REJECTED_VERIFICATION)).isEqualTo(sample.get(Kind.PENDING));
        assertThat(sample.get(Kind.LOG)).isEqualTo(Map.of(Result.ELIGIBLE,1L));
        assertThat(sample.get(Kind.BACKUP)).isEqualTo(Map.of(Result.BLOCKED,2L));
        System.out.println("ADR-024 boundary inventory (synthetic): "+sample);

        var read=new TransactionTemplate(Objects.requireNonNull(api.tx.getTransactionManager()));
        read.setReadOnly(true);
        var inventory=read.execute(transaction -> assets(api.db));
        System.out.println("ADR-024 isolated database (missing inventory = one blocker, not a record): "+counts(inventory,now));
    }

    private static List<Entry> assets(JdbcTemplate db) {
        assertThat(db.queryForObject("SHOW transaction_read_only",String.class)).isEqualTo("on");
        return db.query("""
                SELECT 'PENDING' kind,asset.created_at since,
                    CASE WHEN asset.purpose='DISPUTE' OR asset.visibility<>'PRIVATE'
                        OR EXISTS (SELECT FROM providers.verification_documents WHERE asset_id=asset.id)
                        OR EXISTS (SELECT FROM providers.profiles WHERE profile_asset_id=asset.id)
                        OR EXISTS (SELECT FROM catalog.offerings WHERE image_asset_id=asset.id)
                        OR EXISTS (SELECT FROM operations.image_derivatives WHERE asset_id=asset.id)
                        OR EXISTS (SELECT FROM booking.deactivation_blocks WHERE user_id=asset.owner_user_id)
                        THEN 'PROTECTED' ELSE 'UNKNOWN' END review
                FROM operations.assets asset WHERE asset.scan_status='PENDING' AND asset.deleted_at IS NULL
                UNION ALL
                SELECT 'REJECTED_VERIFICATION',max(application.decided_at),'PROTECTED'
                FROM providers.verification_documents document
                    JOIN providers.applications application ON application.id=document.application_id
                WHERE application.status='REJECTED' AND document.review_status='REJECTED' GROUP BY document.asset_id
                """,(row,index) -> new Entry(Kind.valueOf(row.getString("kind")),
                row.getObject("since",OffsetDateTime.class).toInstant(),Review.valueOf(row.getString("review"))));
    }
}