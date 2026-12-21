package com.omnexa.gawamo.catalog.api;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import com.omnexa.gawamo.shared.AreaLookup;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.PrivateAssets;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL;
import static com.omnexa.gawamo.shared.web.Failure.*;
import static com.omnexa.gawamo.providers.api.ProviderCatalog.*;

@Service
public class Offerings implements PrivateAssets.Reference {
    public enum PriceMode { FIXED, QUOTE }

    public record ProviderSummary(UUID id, String publicName, @JsonInclude(NON_NULL) String profileImageUrl,
                                  boolean verified) {}
    public record ProviderDetail(UUID id, String slug, String publicName, String bio,
                                 @JsonInclude(NON_NULL) String profileImageUrl, boolean verified,
                                 List<UUID> areaIds, int reviewCount, Double averageRating, List<Offering> offerings) {}
    public record Offering(UUID id, ProviderSummary provider, UUID categoryId, String title, String description,
                           PriceMode priceMode, Long fixedPriceCentavos, Integer durationMinutes,
                           @JsonInclude(NON_NULL) String imageUrl, List<UUID> areaIds, long version,
                           @JsonInclude(NON_NULL) String status, @JsonInclude(NON_NULL) UUID imageAssetId,
                           @JsonInclude(NON_NULL) Boolean imageConsent) {}
    public record Create(UUID categoryId, String title, String description, String priceMode,
                         Long fixedPriceCentavos, Integer durationMinutes, UUID imageAssetId, Boolean imageConsent) {}
    public record Edit(UUID categoryId, String title, String description, String priceMode,
                       Long fixedPriceCentavos, Integer durationMinutes, UUID imageAssetId, Boolean imageConsent,
                       Long expectedVersion) {
        Create fields() {
            return new Create(categoryId,title,description,priceMode,fixedPriceCentavos,durationMinutes,imageAssetId,imageConsent);
        }
    }
    private record Stored(UUID id, UUID category, String title, String description, PriceMode mode, Long price,
                          Integer duration, String status, UUID image, boolean consent, long version) {}
    private record PublicProfile(UUID id, String slug, String name, String bio, UUID image, List<UUID> areas) {
        ProviderSummary summary() { return new ProviderSummary(id,name,profileImage(id,image),true); }
    }
    // A catalog read projection. The P08 implementation supplies real, visible review aggregates here.
    private record ReviewSummary(int count, Double average) {
        static ReviewSummary forProvider(UUID providerId) { return new ReviewSummary(0,null); }
    }
    // Keep eligibility checks correlated so PostgreSQL can read the bounded page in index order.
    private static final String PUBLIC_QUERY="""
            SELECT o.*,p.public_name,p.image_asset_id AS profile_image_asset_id,p.area_ids
            FROM catalog.offerings o
            JOIN LATERAL (SELECT p.* FROM %s p WHERE p.id=o.provider_id OFFSET 0) p ON true
            WHERE o.status='PUBLISHED'
              AND EXISTS (SELECT FROM catalog.categories c WHERE c.id=o.category_id
                  AND c.active AND c.credential_rule IS NULL OFFSET 0)
            """.formatted(PUBLIC_PROFILES);
    private static final Long MAX_PRICE=10_000_000L;
    private final JdbcTemplate db;
    private final Categories categories;
    private final ProviderCatalog providers;
    private final AreaLookup areas;
    private final PrivateAssets assets;
    private final Audit audit;

    Offerings(JdbcTemplate db, Categories categories, ProviderCatalog providers, AreaLookup areas,
              PrivateAssets assets, Audit audit) {
        this.db=db;
        this.categories=categories;
        this.providers=providers;
        this.areas=areas;
        this.assets=assets;
        this.audit=audit;
    }

    public Page<Offering> search(UUID area, UUID category, UUID provider, String q, PriceMode mode, String cursor, int limit) {
        if (area!=null) areas.requireActive(area);
        var query=new StringBuilder(PUBLIC_QUERY).append(" AND ?");
        List<Object> args=new ArrayList<>();
        args.add(categories.localCatalog());
        if (area!=null) {
            query.append(" AND EXISTS (SELECT FROM ").append(ACTIVE_SERVICE_AREAS)
                    .append(" sa WHERE sa.provider_id=o.provider_id AND sa.area_id=? OFFSET 0)");
            args.add(area);
        }
        if (category!=null) {
            query.append(" AND o.category_id=?");
            args.add(category);
        }
        if (provider!=null) {
            query.append(" AND o.provider_id=?");
            args.add(provider);
        }
        if (q!=null) {
            check(q.length()<=100 && q.indexOf(0)<0);
            if (!q.isBlank()) {
                query.append(" AND o.search_document @@ plainto_tsquery('simple'::regconfig,?)");
                args.add(q.strip());
            }
        }
        if (mode!=null) {
            query.append(" AND o.price_mode=?");
            args.add(mode.name());
        }
        return Page.query(db,query.toString(),Offerings::publicOffering,cursor,limit,args.toArray());
    }

    public static final String QUOTE_COVERAGE = "catalog.quote_coverage";

    // Match catalog mutations' provider → offering → category lock order.
    public Offering lockPublished(UUID id) {
        check(id!=null);
        UUID provider=db.queryForList("SELECT provider_id FROM catalog.offerings WHERE id=?",UUID.class,id)
                .stream().findFirst().orElseThrow(Failure::missing);
        UUID user=providers.account(provider,true);
        Stored stored=ownForUpdate(providers.owner(user,false),id);
        categories.requireBookable(stored.category());
        return detail(id);
    }

    public Offering detail(UUID id) {
        return db.query(PUBLIC_QUERY+" AND ? AND o.id=?",Offerings::publicOffering,categories.localCatalog(),id)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    public boolean bookable(UUID id, UUID provider, UUID category, UUID area, PriceMode mode) {
        return categories.localCatalog() && db.queryForObject("SELECT EXISTS("+PUBLIC_QUERY+"""
                AND o.id=? AND o.provider_id=? AND o.category_id=? AND o.price_mode=? AND ?=ANY(p.area_ids))
                """,Boolean.class,id,provider,category,mode.name(),area);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public ProviderDetail provider(UUID id) {
        PublicProfile profile=publicProfile(id);
        ReviewSummary reviews=ReviewSummary.forProvider(id);
        return new ProviderDetail(id,profile.slug(),profile.name(),profile.bio(),profileImage(id,profile.image()),true,
                profile.areas(),reviews.count(),reviews.average(),search(null,null,id,null,null,null,20).items());
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public PrivateAssets.Content providerImage(UUID id) {
        UUID image=publicProfile(id).image();
        if (image==null) throw missing();
        return assets.derivative(image);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public PrivateAssets.Content offeringImage(UUID id) {
        Stored offering=db.query(PUBLIC_QUERY+" AND ? AND o.id=?",(r,n) -> stored(r),categories.localCatalog(),id)
                .stream().findFirst().orElseThrow(Failure::missing);
        if (!offering.consent() || offering.image()==null) throw missing();
        return assets.derivative(offering.image());
    }

    private PublicProfile publicProfile(UUID id) {
        return db.query("SELECT * FROM "+PUBLIC_PROFILES+" WHERE ? AND id=?",(r,n) -> new PublicProfile(id,
                r.getString("slug"),r.getString("public_name"),r.getString("bio"),r.getObject("image_asset_id",UUID.class),
                areaIds(r)),categories.localCatalog(),id).stream().findFirst().orElseThrow(Failure::missing);
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Page<Offering> own(UUID user, String cursor, int limit) {
        var provider=providers.owner(user,false);
        return Page.query(db,"SELECT * FROM catalog.offerings WHERE provider_id=?",
                (r,n) -> ownerOffering(provider,stored(r)),cursor,limit,provider.id());
    }

    @Transactional
    public Offering create(UUID user, Create input) {
        var owner=approvedOwner(user);
        Create fields=validate(user,input,false);
        var row=db.queryForObject("""
                INSERT INTO catalog.offerings(provider_id,category_id,title,description,price_mode,
                    fixed_price_centavos,duration_minutes,image_asset_id,image_consent)
                VALUES(?,?,?,?,?,?,?,?,?) RETURNING *
                """,(r,n) -> stored(r),owner.id(),fields.categoryId(),fields.title(),fields.description(),
                fields.priceMode(),fields.fixedPriceCentavos(),fields.durationMinutes(),fields.imageAssetId(),
                fields.imageConsent());
        audit.record(user,"OFFERING_DRAFT_CREATED","OFFERING",row.id(),null);
        return ownerOffering(owner,row);
    }

    @Transactional
    public Offering edit(UUID user, UUID id, Edit input) {
        var owner=approvedOwner(user);
        Stored current=ownForUpdate(owner,id);
        version(input.expectedVersion(),current.version());
        Create fields=validate(user,input.fields(),"PUBLISHED".equals(current.status()));
        var row=db.queryForObject("""
                UPDATE catalog.offerings SET category_id=?,title=?,description=?,price_mode=?,
                    fixed_price_centavos=?,duration_minutes=?,image_asset_id=?,image_consent=?,
                    updated_at=statement_timestamp(),version=version+1 WHERE id=? RETURNING *
                """,(r,n) -> stored(r),fields.categoryId(),fields.title(),fields.description(),fields.priceMode(),
                fields.fixedPriceCentavos(),fields.durationMinutes(),fields.imageAssetId(),fields.imageConsent(),id);
        return ownerOffering(owner,row);
    }

    @Transactional
    public Offering publication(UUID user, UUID id, Long expected, boolean publish) {
        var owner=publish ? approvedOwner(user) : providers.owner(user,true);
        var row=ownForUpdate(owner,id);
        version(expected,row.version());
        if (publish) {
            if ("PUBLISHED".equals(row.status())) throw conflict();
            categories.requireForOffering(row.category(),true);
            if (row.consent()) assets.requireDerivative(user,row.image(),"OFFERING");
        } else if (!"PUBLISHED".equals(row.status())) throw conflict();
        var updated=db.queryForObject("""
                UPDATE catalog.offerings SET status=?,version=version+1,updated_at=statement_timestamp()
                WHERE id=? RETURNING *
                """,(r,n) -> stored(r),publish?"PUBLISHED":"UNPUBLISHED",id);
        audit.record(user,publish?"OFFERING_PUBLISHED":"OFFERING_UNPUBLISHED","OFFERING",id,null);
        return ownerOffering(owner,updated);
    }

    @Transactional
    public void deleteDraft(UUID user, UUID id, Long expected) {
        var owner=providers.owner(user,true);
        Stored row=ownForUpdate(owner,id);
        version(expected,row.version());
        if (!"DRAFT".equals(row.status())) throw conflict();
        db.update("DELETE FROM catalog.offerings WHERE id=?",id);
        audit.record(user,"OFFERING_DRAFT_DELETED","OFFERING",id,null);
    }

    @Override
    public boolean references(UUID asset) {
        return db.queryForObject("SELECT EXISTS(SELECT FROM catalog.offerings WHERE image_asset_id=?)",Boolean.class,asset);
    }

    private Owner approvedOwner(UUID user) {
        Owner owner=providers.owner(user,true);
        if (!owner.eligible() || !categories.localCatalog()) throw forbidden();
        return owner;
    }

    private Stored ownForUpdate(Owner owner, UUID id) {
        return db.query("SELECT * FROM catalog.offerings WHERE id=? AND provider_id=? FOR UPDATE",
                (r,n) -> stored(r),id,owner.id()).stream().findFirst().orElseThrow(Failure::missing);
    }

    private Create validate(UUID user, Create input, boolean publishing) {
        categories.requireForOffering(input.categoryId(),publishing);
        String title=text(input.title(),100);
        String description=text(input.description(),2000);
        var price=input.fixedPriceCentavos();
        var duration=input.durationMinutes();
        boolean fixed="FIXED".equals(input.priceMode());
        check(fixed || "QUOTE".equals(input.priceMode()));
        check(duration==null || duration>0 && duration%15==0);
        check(fixed ? price!=null && price>0 && price<=MAX_PRICE && duration!=null
                : price==null);
        boolean consent=Boolean.TRUE.equals(input.imageConsent());
        check(!consent || input.imageAssetId()!=null);
        if (consent) assets.requireDerivative(user,input.imageAssetId(),"OFFERING");
        else if (input.imageAssetId()!=null) assets.requireClean(user,input.imageAssetId(),"OFFERING");
        return new Create(input.categoryId(),title,description,input.priceMode(),price,duration,input.imageAssetId(),consent);
    }

    private static String profileImage(UUID provider, UUID asset) {
        return asset==null ? null : "/api/v1/providers/"+provider+"/image";
    }

    private static List<UUID> areaIds(ResultSet r) throws SQLException {
        return List.of((UUID[])r.getArray("area_ids").getArray());
    }

    private static Stored stored(ResultSet r) throws SQLException {
        return new Stored(r.getObject("id",UUID.class),r.getObject("category_id",UUID.class),r.getString("title"),
                r.getString("description"),PriceMode.valueOf(r.getString("price_mode")),
                r.getObject("fixed_price_centavos",Long.class),r.getObject("duration_minutes",Integer.class),
                r.getString("status"),r.getObject("image_asset_id",UUID.class),r.getBoolean("image_consent"),r.getLong("version"));
    }

    private static Offering publicOffering(ResultSet r, int number) throws SQLException {
        var row=stored(r);
        UUID provider=r.getObject("provider_id",UUID.class);
        var summary=new ProviderSummary(provider,r.getString("public_name"),
                profileImage(provider,r.getObject("profile_image_asset_id",UUID.class)),true);
        return new Offering(row.id(),summary,row.category(),row.title(),row.description(),row.mode(),row.price(),row.duration(),
                row.consent()?"/api/v1/offerings/"+row.id()+"/image":null,areaIds(r),row.version(),null,null,null);
    }

    private static Offering ownerOffering(Owner owner, Stored row) {
        var summary=new ProviderSummary(owner.id(),owner.publicName(),null,owner.eligible());
        return new Offering(row.id(),summary,row.category(),row.title(),row.description(),row.mode(),row.price(),row.duration(),
                null,owner.areaIds(),row.version(),row.status(),row.image(),row.consent());
    }
}
