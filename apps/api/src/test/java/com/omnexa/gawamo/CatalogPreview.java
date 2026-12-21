package com.omnexa.gawamo;

import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;

final class CatalogPreview {
    private record Service(String photo, String title, int pesos, int minutes, String description) {
        Service(String photo, String title, String description) { this(photo, title, 0, 0, description); }

        String uploadPhoto(IdentityIT.Browser owner) throws Exception {
            try (var source = CatalogPreview.class.getResourceAsStream("/catalog/" + photo + ".jpg")) {
                assertThat(source).as("Photo for %s", title).isNotNull();
                var asset = owner.upload(source.readAllBytes(), "image/jpeg", "OFFERING", 201);
                assertThat(asset.get("scanStatus").asString()).as(title).isEqualTo("CLEAN");
                return asset.get("id").asString();
            }
        }
    }

    private record Provider(String category, String name, String bio, DayOfWeek restDay, String start, String end,
                            Service shortVisit, Service second, Service featured) {}

    private record Shop(Provider provider, IdentityIT.Browser owner, String categoryId) {}

    private static final List<Provider> PROVIDERS = List.of(
        new Provider("Home cleaning", "Mika Villarin", "I handle regular upkeep and move-out cleaning for apartments around Banay-Banay and Sala. I bring my own mop, cloths and mild cleaners.", DayOfWeek.MONDAY, "08:00", "17:00",
            new Service("bathroom", "Bathroom scrub and tile cleaning", 450, 75, "One bathroom, including the shower screen, sink, toilet and floor grout. Please have running water available."),
            new Service("move-out", "Move-out deep cleaning", "For empty apartments and townhouses. Share the floor area, bathroom count and any grease or hard-water buildup for a quote."),
            new Service("cleaning", "Two-bedroom home cleaning", 950, 180, "Dusting, sweeping and mopping for up to 60 sqm, plus one bathroom and kitchen counters. Includes cleaning supplies.")),
        new Provider("Furniture assembly", "Paolo Dalisay", "I assemble flat-pack furniture in Cabuyao. I bring hand tools, check the fittings against the manual and tidy up the packaging.", DayOfWeek.SUNDAY, "09:00", "18:00",
            new Service("desk", "Study desk assembly", 550, 75, "Assembly of one boxed desk up to 140 cm wide. Includes drawer alignment and a final stability check."),
            new Service("bookshelf", "Flat-pack bookshelf assembly", 650, 90, "One low freestanding bookcase with up to five shelves. Please keep the instructions and original fittings with the box."),
            new Service("bedroom", "Bedroom furniture assembly", "Send the model numbers and number of boxes for a bed, side tables or wardrobe. Freestanding pieces only; no wall mounting.")),
        new Provider("Garden care", "Tess Malinao", "I care for small residential gardens and potted plants, from balcony herbs to front yards in Mamatid and nearby neighborhoods.", DayOfWeek.WEDNESDAY, "07:00", "16:00",
            new Service("repotting", "Balcony plant repotting", 400, 60, "Repot up to six small plants and trim dry leaves. Please prepare your preferred potting mix and replacement pots."),
            new Service("backyard", "Overgrown backyard cleanup", "Weeding, ground-level shrub trimming and bagging garden waste. Share the approximate yard size and access details. Hauling is separate."),
            new Service("garden", "Small garden trim and tidy", 750, 120, "Hand weeding, light pruning and sweeping for a front garden up to 25 sqm. I bring the tools and bag the clippings.")),
        new Provider("Laundry care", "Bea Montesa", "I offer in-home ironing and folding, with extra care for uniforms, barong shirts and everyday office wear.", DayOfWeek.TUESDAY, "08:30", "17:30",
            new Service("uniform", "School uniform pressing", 300, 60, "Press up to five sets of clean, dry school uniforms. Please provide an iron, ironing board and hangers."),
            new Service("linen", "Curtain and linen pressing", "In-home pressing for larger batches of curtains, tablecloths and bed linen. Share fabric types, sizes and piece counts."),
            new Service("folding", "Ironing and folding for 20 pieces", 500, 120, "Everyday shirts, trousers and dresses pressed and sorted by person. Uses your iron and board. Delicate fabrics quoted separately.")),
        new Provider("Upholstery care", "Enzo Manalo", "I bring a portable extractor for fabric seats and mattresses. I check care labels and spot-test a hidden area before starting.", DayOfWeek.THURSDAY, "09:00", "17:00",
            new Service("chairs", "Four fabric dining chairs", 700, 90, "Vacuum and extraction cleaning of four upholstered dining seats. Allow several hours to air-dry after the visit."),
            new Service("mattress", "Queen mattress cleaning", 1100, 120, "Vacuum and low-moisture cleaning of one side of a queen mattress. Please remove bedding and allow time for drying."),
            new Service("sofa", "Sectional sofa deep cleaning", "For L-shaped sofas and removable cushions. Include the seat count, fabric type and stain details so I can estimate the work.")),
        new Provider("Home organizing", "Lara Dimayuga", "I help households set up practical storage using shelves, baskets and containers they already own. Nothing is discarded without permission.", DayOfWeek.FRIDAY, "08:00", "16:30",
            new Service("pantry", "Pantry sorting and labeling", 600, 90, "Organize one pantry cabinet by meal type, group open packs and label containers. Includes basic removable labels."),
            new Service("unpacking", "Move-in unpacking and organizing", "Room-by-room unpacking for a new home. Share your box count and priority rooms. Excludes moving heavy furniture."),
            new Service("wardrobe", "Wardrobe reset and clothes sorting", 850, 150, "Sort one double-door wardrobe, fold everyday clothes and arrange a separate donation pile for your review."))
    );

    static void populate(IdentityIT api) throws Exception {
        var operations = api.admin("ADMIN_OPS");
        var verifier = api.admin("ADMIN_VERIFIER");
        var visitor = api.new Browser();
        var shops = new ArrayList<Shop>();
        var listings = new HashSet<String>();
        var tomorrow = LocalDate.now(ZoneId.of("Asia/Manila")).plusDays(1);
        for (var provider : PROVIDERS) {
            String slug = provider.category().toLowerCase(java.util.Locale.ROOT).replace(' ', '-');
            String category = operations.post("/admin/categories", Map.of("label", provider.category(), "slug", slug, "active", true), 201).get("id").asString();
            var owner = api.new Browser() {
                private String csrfSession;

                @Override void bootstrap() throws Exception {
                    if (!cookie.equals(csrfSession)) {
                        super.bootstrap();
                        csrfSession = cookie;
                    }
                }
            }.active();
            owner.post("/providers/me/profile", Map.of("publicName", provider.name(), "bio", provider.bio() + " (Demo profile)",
                "areaIds", List.of(IdentityIT.AREA)), 201);
            String application = "/admin/verifications/" + api.submitCatalogApplication(owner);
            String document = verifier.get(application, 200).at("/documents/0/id").asString();
            verifier.post(application + "/approve", Map.of("expectedVersion", 1, "reason", "Isolated synthetic catalog fixture",
                "documentDecisions", List.of(Map.of("documentId", document, "decision", "ACCEPTED"))), 200);
            var weekly = IntStream.rangeClosed(1, 7).filter(day -> day != provider.restDay().getValue())
                .mapToObj(day -> Map.of("dayOfWeek", day, "startLocal", provider.start(), "endLocal", provider.end())).toList();
            owner.write("PUT", "/providers/me/schedule", Map.of("expectedVersion", 0, "weekly", weekly, "overrides", List.of()), null, 200);
            shops.add(new Shop(provider, owner, category));
        }
        for (int round = 0; round < 3; round++) {
            for (var shop : shops) {
                var provider = shop.provider();
                var service = List.of(provider.shortVisit(), provider.second(), provider.featured()).get(round);
                boolean fixed = service.pesos() > 0;
                var fields = new HashMap<String, Object>(Map.of("categoryId", shop.categoryId(), "title", service.title(),
                    "description", service.description(), "priceMode", fixed ? "FIXED" : "QUOTE",
                    "imageAssetId", service.uploadPhoto(shop.owner()), "imageConsent", true));
                if (fixed) {
                    fields.put("fixedPriceCentavos", service.pesos() * 100);
                    fields.put("durationMinutes", service.minutes());
                }
                String offering = shop.owner().post("/providers/me/offerings", fields, 201).get("id").asString();
                shop.owner().post("/providers/me/offerings/" + offering + "/publish", Map.of("expectedVersion", 0), 200);
                listings.add(offering);
                if (fixed) assertThat(visitor.get("/offerings/" + offering + "/slots?from=" + tomorrow + "&to=" + tomorrow.plusDays(2), 200)
                    .get("items").size()).isPositive();
            }
        }
        var published = visitor.get("/offerings?limit=50", 200).get("items");
        assertThat(published.size()).isEqualTo(18);
        var photos = new HashSet<ByteBuffer>();
        for (var listing : published) {
            String id = listing.get("id").asString();
            assertThat(listings.remove(id)).isTrue();
            String path = "/offerings/" + id + "/image";
            assertThat(listing.get("imageUrl").asString()).isEqualTo("/api/v1" + path);
            var media = visitor.raw("GET", path, null, new byte[0], null, null, null);
            assertThat(media.statusCode()).as(path).isEqualTo(200);
            assertThat(media.headers().firstValue("Content-Type")).contains("image/jpeg");
            assertThat(ImageIO.read(new ByteArrayInputStream(media.body()))).as(path).isNotNull();
            assertThat(photos.add(ByteBuffer.wrap(media.body()))).as("Distinct photo for %s", listing.get("title")).isTrue();
        }
        assertThat(listings).isEmpty();
        var featured = visitor.get("/offerings?limit=6", 200).get("items");
        var categories = new HashSet<String>();
        var modes = new HashSet<String>();
        for (var item : featured) {
            categories.add(item.get("categoryId").asString());
            modes.add(item.get("priceMode").asString());
        }
        assertThat(categories).hasSize(PROVIDERS.size());
        assertThat(modes).containsExactlyInAnyOrder("FIXED", "QUOTE");
    }

    static void serve(IdentityIT api) throws Exception {
        var source = Path.of("../web").toRealPath();
        var preview = Files.createTempDirectory(Path.of("target"), "catalog-web-");
        for (var entry : List.of("app", "src", "public", "package.json", "tsconfig.json", "next.config.ts")) {
            try (var paths = Files.walk(source.resolve(entry))) {
                for (var path : paths.toList()) Files.copy(path, preview.resolve(source.relativize(path)));
            }
        }
        Files.createSymbolicLink(preview.resolve("node_modules"), source.resolve("node_modules"));
        String port = Integer.toString(java.net.URI.create(IdentityIT.ORIGIN).getPort());
        var web = new ProcessBuilder("node", "node_modules/next/dist/bin/next", "dev", "-H", "127.0.0.1", "-p", port)
            .directory(preview.toFile()).redirectErrorStream(true);
        web.environment().put("APP_INTERNAL_API_URL", "http://127.0.0.1:" + api.env.getRequiredProperty("local.server.port"));
        var process = web.start();
        try (var output = process.inputReader()) {
            output.lines().forEach(System.out::println);
            assertThat(process.waitFor()).isZero();
        } finally {
            process.destroy();
        }
    }
}