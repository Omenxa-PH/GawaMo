package com.omnexa.gawamo;

import java.util.Set;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import com.omnexa.gawamo.catalog.api.Categories;
import com.omnexa.gawamo.catalog.api.Offerings;
import com.omnexa.gawamo.catalog.api.Offerings.PriceMode;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.shared.PrivateAssets;
import com.omnexa.gawamo.shared.web.Page;
import com.omnexa.gawamo.trust.api.ReviewProjection;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import static com.omnexa.gawamo.shared.web.Failure.check;

@RestController
@RequestMapping("/api/v1")
class CatalogRoutes {
    private static final Set<String> FILTERS=Set.of("areaId","categoryId","providerId","q","priceMode","cursor","limit");
    record Change(Long expectedVersion) {}

    private final Access access;
    private final Categories categories;
    private final Offerings offerings;
    private final ReviewProjection reviews;

    CatalogRoutes(Access access, Categories categories, Offerings offerings, ReviewProjection reviews) {
        this.access=access;
        this.categories=categories;
        this.offerings=offerings;
        this.reviews=reviews;
    }

    @GetMapping("/categories")
    Page<Categories.Category> categories(@RequestParam(required=false) String cursor,
                                        @RequestParam(defaultValue="20") int limit) {
        return categories.publicPage(cursor,limit);
    }

    @GetMapping("/offerings")
    Page<Offerings.Offering> search(@RequestParam(required=false) UUID areaId,
                                    @RequestParam(required=false) UUID categoryId,
                                    @RequestParam(required=false) UUID providerId,
                                    @RequestParam(required=false) String q,
                                    @RequestParam(required=false) PriceMode priceMode,
                                    @RequestParam(required=false) String cursor,
                                    @RequestParam(defaultValue="20") int limit,
                                    HttpServletRequest request) {
        check(request.getParameterMap().entrySet().stream()
                .allMatch(entry -> FILTERS.contains(entry.getKey()) && entry.getValue().length==1));
        return offerings.search(areaId,categoryId,providerId,q,priceMode,cursor,limit);
    }

    @GetMapping("/offerings/{id}")
    Offerings.Offering offering(@PathVariable UUID id) { return offerings.detail(id); }

    @GetMapping("/providers/{id}")
    Offerings.ProviderDetail provider(@PathVariable UUID id) { return offerings.provider(id); }

    @GetMapping("/providers/{id}/reviews")
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Page<ReviewProjection.Review> providerReviews(@PathVariable UUID id,@RequestParam(required=false) String cursor,
                                                         @RequestParam(defaultValue="20") int limit) {
        offerings.requirePublicProvider(id);
        return reviews.visible(id,cursor,limit);
    }

    @GetMapping("/offerings/{id}/image")
    ResponseEntity<byte[]> offeringImage(@PathVariable UUID id) { return image(offerings.offeringImage(id)); }

    @GetMapping("/providers/{id}/image")
    ResponseEntity<byte[]> providerImage(@PathVariable UUID id) { return image(offerings.providerImage(id)); }

    private static ResponseEntity<byte[]> image(PrivateAssets.Content image) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(image.mediaType()))
                .header("Content-Security-Policy","default-src 'none'; sandbox").body(image.data());
    }

    @GetMapping("/providers/me/offerings")
    Page<Offerings.Offering> own(@RequestParam(required=false) String cursor, @RequestParam(defaultValue="20") int limit) {
        return offerings.own(access.require("PROVIDER").id(),cursor,limit);
    }

    @PostMapping("/providers/me/offerings")
    @ResponseStatus(HttpStatus.CREATED)
    Offerings.Offering create(@RequestBody Offerings.Create input) {
        return offerings.create(access.require("PROVIDER").id(),input);
    }

    @PatchMapping("/providers/me/offerings/{id}")
    Offerings.Offering edit(@PathVariable UUID id, @RequestBody Offerings.Edit input) {
        return offerings.edit(access.require("PROVIDER").id(),id,input);
    }

    @DeleteMapping("/providers/me/offerings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID id, @RequestParam Long expectedVersion) {
        offerings.deleteDraft(access.require("PROVIDER").id(),id,expectedVersion);
    }

    @PostMapping("/providers/me/offerings/{id}/publish")
    Offerings.Offering publish(@PathVariable UUID id, @RequestBody Change change) {
        return offerings.publication(access.require("PROVIDER").id(),id,change.expectedVersion(),true);
    }

    @PostMapping("/providers/me/offerings/{id}/unpublish")
    Offerings.Offering unpublish(@PathVariable UUID id, @RequestBody Change change) {
        return offerings.publication(access.require("PROVIDER").id(),id,change.expectedVersion(),false);
    }

    @GetMapping("/admin/categories")
    Page<Categories.AdminCategory> adminCategories(@RequestParam(required=false) String cursor,
                                                    @RequestParam(defaultValue="20") int limit) {
        access.require("ADMIN_OPS");
        return categories.adminPage(cursor,limit);
    }

    @PostMapping("/admin/categories")
    @ResponseStatus(HttpStatus.CREATED)
    Categories.AdminCategory createCategory(@RequestBody Categories.Create input) {
        return categories.create(access.require("ADMIN_OPS").id(),input);
    }

    @PatchMapping("/admin/categories/{id}")
    Categories.AdminCategory editCategory(@PathVariable UUID id, @RequestBody Categories.Edit input) {
        return categories.edit(access.require("ADMIN_OPS").id(),id,input);
    }
}
