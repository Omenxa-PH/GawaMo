package com.omnexa.gawamo.providers.internal;

import java.io.IOException;
import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.omnexa.gawamo.identity.api.*;
import com.omnexa.gawamo.shared.PrivateAssets;
import static com.omnexa.gawamo.shared.web.Failure.*;

@RestController
@RequestMapping("/api/v1/assets")
class AssetRoutes {
    private final Access access;
    private final PrivateAssets assets;
    private final JdbcTemplate db;

    AssetRoutes(Access access,PrivateAssets assets,JdbcTemplate db) {
        this.access=access;
        this.assets=assets;
        this.db=db;
    }

    @PostMapping(consumes="multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    PrivateAssets.Asset upload(@RequestParam MultipartFile file,@RequestParam String purpose,
                               HttpServletRequest request) throws Exception {
        UUID owner=access.require("CUSTOMER").id();
        access.limitUpload(owner);
        var parts=request.getParts();
        check(parts.size()==2 && parts.stream().map(p -> p.getName()).sorted().toList().equals(List.of("file","purpose"))
                && request.getQueryString()==null);
        try {
            return assets.upload(owner,purpose,file.getContentType(),file.getBytes());
        } catch (IOException e) { throw unavailable(); }
    }

    private boolean reviewer(Actor actor,UUID id) {
        return actor.roles().contains("ADMIN_VERIFIER") && db.queryForObject("""
                SELECT EXISTS(SELECT FROM providers.verification_documents d
                JOIN providers.applications a ON a.id=d.application_id
                JOIN providers.profiles p ON p.id=a.provider_id
                WHERE d.asset_id=? AND a.status='SUBMITTED' AND p.user_id<>?)
                """,Boolean.class,id,actor.id());
    }

    @GetMapping("/{id}/status")
    PrivateAssets.Asset status(@PathVariable UUID id) {
        Actor actor=access.verified();
        return assets.status(actor.id(),id,reviewer(actor,id));
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> read(@PathVariable UUID id) {
        Actor actor=access.verified();
        var content=assets.read(actor.id(),id,reviewer(actor,id));
        String ext=switch (content.mediaType()) {
            case "image/png" -> "png";
            case "image/jpeg" -> "jpg";
            default -> "pdf";
        };
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(content.mediaType()))
                .header("Content-Security-Policy","default-src 'none'; sandbox")
                .header("Content-Disposition","attachment; filename=\"evidence."+ext+"\"").body(content.data());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@PathVariable UUID id) {
        assets.remove(access.verified().id(),id,() -> db.queryForObject("""
                SELECT EXISTS(SELECT FROM providers.verification_documents WHERE asset_id=?)
                    OR EXISTS(SELECT FROM providers.profiles WHERE profile_asset_id=?)
                """,Boolean.class,id,id));
    }
}
