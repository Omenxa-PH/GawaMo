package com.omnexa.gawamo.providers.internal;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.shared.AreaLookup;
import com.omnexa.gawamo.shared.web.*;

@RestController
class Areas implements AreaLookup {
    record Area(UUID id,String slug,String label,String municipality,String province) {}
    private final JdbcTemplate db;
    Areas(JdbcTemplate db) { this.db=db; }

    public void requireActive(UUID id) {
        Failure.check(id!=null && db.queryForObject("SELECT EXISTS(SELECT FROM providers.areas WHERE id=? AND active)",
                Boolean.class,id));
    }

    @GetMapping("/api/v1/areas")
    Page<Area> areas(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return Page.query(db,"SELECT * FROM providers.areas WHERE active",
                (r,i) -> new Area(r.getObject("id",UUID.class),r.getString("slug"),r.getString("label"),
                        r.getString("municipality"),r.getString("province")),cursor,limit);
    }
}
