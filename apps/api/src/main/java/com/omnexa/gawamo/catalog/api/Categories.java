package com.omnexa.gawamo.catalog.api;

import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Set;
import java.util.UUID;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.omnexa.gawamo.shared.Audit;
import com.omnexa.gawamo.shared.web.Failure;
import com.omnexa.gawamo.shared.web.Page;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.omnexa.gawamo.shared.web.Failure.*;

@Service
public class Categories {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Category(UUID id, String slug, String label, String description) {}
    public record AdminCategory(UUID id, String slug, String label, String description, String credentialRule,
                                boolean active, long version) {}
    public record Create(String slug, String label, String description, String credentialRule, Boolean active) {}
    public record Edit(String label, String description, String credentialRule, Boolean active, Long expectedVersion) {}

    private final JdbcTemplate db;
    private final Audit audit;
    private final boolean local;

    Categories(JdbcTemplate db, Audit audit, Environment environment) {
        this.db=db;
        this.audit=audit;
        String stage=environment.getRequiredProperty("app.env");
        String host=URI.create(environment.getRequiredProperty("app.public-base-url")).getHost();
        local=Set.of("local","test").contains(stage) && Set.of("localhost","127.0.0.1","[::1]").contains(host);
    }

    public Page<Category> publicPage(String cursor, int limit) {
        return Page.query(db,"SELECT * FROM catalog.categories WHERE active AND ?",(r,n) ->
                new Category(r.getObject("id",UUID.class),r.getString("slug"),r.getString("label"),
                        r.getString("description")),cursor,limit,local);
    }

    public Page<AdminCategory> adminPage(String cursor, int limit) {
        return Page.query(db,"SELECT * FROM catalog.categories",Categories::map,cursor,limit);
    }

    @Transactional
    public AdminCategory create(UUID actor, Create input) {
        String slug=text(input.slug(),80);
        check(slug.matches("[a-z0-9]+(-[a-z0-9]+)*"));
        check(input.active()!=null);
        if (input.active() && !local) throw conflict();
        var row=db.queryForObject("""
                INSERT INTO catalog.categories(slug,label,description,credential_rule,active)
                VALUES (?,?,?,?,?) RETURNING *
                """,Categories::map,slug,text(input.label(),80),optional(input.description(),2000),
                optional(input.credentialRule(),500),input.active());
        audit.record(actor,"CATEGORY_CREATED","CATEGORY",row.id(),null);
        return row;
    }

    @Transactional
    public AdminCategory edit(UUID actor, UUID id, Edit input) {
        var current=get(id,true);
        version(input.expectedVersion(),current.version());
        check(input.active()!=null);
        if (input.active() && !local) throw conflict();
        var row=db.queryForObject("""
                UPDATE catalog.categories SET label=?,description=?,credential_rule=?,active=?,
                    updated_at=statement_timestamp(),version=version+1 WHERE id=? RETURNING *
                """,Categories::map,text(input.label(),80),optional(input.description(),2000),
                optional(input.credentialRule(),500),input.active(),id);
        audit.record(actor,"CATEGORY_UPDATED","CATEGORY",id,null);
        return row;
    }

    void requireForOffering(UUID id, boolean publishing) {
        check(id!=null);
        AdminCategory category=get(id,true);
        if (!category.active() || publishing && (!local || category.credentialRule()!=null)) throw conflict();
    }

    public void requireBookable(UUID id) {
        requireForOffering(id,true);
    }

    public boolean localCatalog() { return local; }

    private AdminCategory get(UUID id, boolean lock) {
        return db.query("SELECT * FROM catalog.categories WHERE id=?" + (lock ? " FOR UPDATE" : ""),
                Categories::map,id).stream().findFirst().orElseThrow(Failure::missing);
    }

    private static AdminCategory map(ResultSet r, int row) throws SQLException {
        return new AdminCategory(r.getObject("id",UUID.class),r.getString("slug"),r.getString("label"),
                r.getString("description"),r.getString("credential_rule"),r.getBoolean("active"),r.getLong("version"));
    }
}
