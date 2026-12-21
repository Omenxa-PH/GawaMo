package com.omnexa.gawamo.providers.internal;

import java.util.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import com.omnexa.gawamo.shared.*;
import com.omnexa.gawamo.providers.api.ProviderCatalog;
import com.omnexa.gawamo.providers.api.ProviderRatings;
import com.omnexa.gawamo.shared.web.*;
import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
class Profiles implements ProviderCatalog {
    record Profile(UUID id, UUID user, String publicName, String slug, String bio, String status,
                   UUID image, boolean imageConsent, long version) {}
    record OwnerProvider(UUID id,String publicName,String slug,String bio,List<UUID> areaIds,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String profileImageUrl,
                         boolean profileImageConsent,boolean verified,int reviewCount,Double averageRating,String status,long version) {}
    private static final RowMapper<Profile> PROFILE=(r,n) -> new Profile(r.getObject("id",UUID.class),
            r.getObject("user_id",UUID.class),r.getString("public_name"),r.getString("slug"),r.getString("bio"),
            r.getString("status"),r.getObject("profile_asset_id",UUID.class),r.getBoolean("profile_image_consent"),r.getLong("version"));
    private final JdbcTemplate db;
    private final AreaLookup areas;
    private final PrivateAssets assets;
    private final ProviderRatings ratings;

    Profiles(JdbcTemplate db,AreaLookup areas,PrivateAssets assets,ProviderRatings ratings) {
        this.db=db;
        this.areas=areas;
        this.assets=assets;
        this.ratings=ratings;
    }

    Profile own(UUID user,boolean lock) {
        return db.query("SELECT * FROM providers.profiles WHERE user_id=?"+(lock?" FOR UPDATE":""),PROFILE,user)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    Profile find(UUID id,boolean lock) {
        return db.query("SELECT * FROM providers.profiles WHERE id=?"+(lock?" FOR UPDATE":""),PROFILE,id)
                .stream().findFirst().orElseThrow(Failure::missing);
    }

    Page<OwnerProvider> list(String status,String cursor,int limit) {
        check(status==null || Set.of("DRAFT","PENDING","REJECTED","APPROVED","SUSPENDED").contains(status));
        return Page.query(db,"SELECT * FROM providers.profiles WHERE (?::text IS NULL OR status=?)",PROFILE,
                cursor,limit,status,status).map(this::view);
    }

    OwnerProvider view(Profile p) {
        var ids=areaIds(p.id());
        var rating=ratings.visible(p.id());
        return new OwnerProvider(p.id(),p.publicName(),p.slug(),p.bio(),ids,
                p.image()==null?null:"/api/v1/assets/"+p.image(),
                p.imageConsent(),"APPROVED".equals(p.status()) && validApproval(p.id()),rating.count(),rating.average(),p.status(),p.version());
    }

    private List<UUID> areaIds(UUID id) {
        return db.queryForList("SELECT area_id FROM providers.service_areas WHERE provider_id=? ORDER BY area_id",UUID.class,id);
    }

    @Override
    public Owner owner(UUID user, boolean lock) {
        Profile profile=own(user,lock);
        boolean eligible=db.queryForObject("SELECT EXISTS(SELECT FROM " + PUBLIC_PROFILES + " WHERE id=?)",
                Boolean.class,profile.id());
        return new Owner(profile.id(),profile.publicName(),areaIds(profile.id()),eligible);
    }

    @Override
    public UUID account(UUID provider, boolean lock) {
        return find(provider,lock).user();
    }

    boolean validApproval(UUID id) {
        return db.queryForObject("""
                SELECT EXISTS(SELECT FROM providers.applications a JOIN providers.verification_documents d
                    ON d.application_id=a.id WHERE a.provider_id=? AND a.status='APPROVED'
                    AND d.review_status='ACCEPTED' AND d.expires_on>=(now() AT TIME ZONE 'Asia/Manila')::date)
                """,Boolean.class,id);
    }

    void state(UUID id,String status) {
        db.update("""
                UPDATE providers.profiles SET status=?,updated_at=now(),version=version+1,
                    approved_at=CASE WHEN ?='APPROVED' THEN now() ELSE approved_at END WHERE id=?
                """,status,status,id);
    }

    void save(UUID user,Profile existing,String name,String bio,List<UUID> ids,UUID image,Boolean imageConsent) {
        check(ids!=null && !ids.isEmpty() && ids.size()<=50 && new HashSet<>(ids).size()==ids.size());
        ids.forEach(areas::requireActive);
        name=text(name,80);
        bio=text(bio,2000);
        UUID id;
        if (existing==null) {
            id=UUID.randomUUID();
            db.update("""
                    INSERT INTO providers.profiles(id,user_id,public_name,bio,slug) VALUES(?,?,?,?,?)
                    """,id,user,name,bio,"provider-"+id);
        } else {
            if (Set.of("PENDING","SUSPENDED").contains(existing.status())) throw conflict();
            id=existing.id();
            UUID selected=image==null ? existing.image() : image;
            boolean consent=imageConsent!=null ? imageConsent : image==null && existing.imageConsent();
            if (consent) assets.requireDerivative(user,selected,"PROFILE");
            else if (image!=null) assets.requireClean(user,image,"PROFILE");
            db.update("""
                    UPDATE providers.profiles SET public_name=?,bio=?,profile_asset_id=?,profile_image_consent=?,
                    version=version+1,updated_at=now() WHERE id=?
                    """,name,bio,selected,consent,id);
            db.update("DELETE FROM providers.service_areas WHERE provider_id=?",id);
        }
        for (UUID area:ids) db.update("INSERT INTO providers.service_areas(provider_id,area_id) VALUES(?,?)",id,area);
    }
}
