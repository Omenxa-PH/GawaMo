package com.omnexa.gawamo.providers.internal;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.omnexa.gawamo.identity.api.Access;
import com.omnexa.gawamo.providers.internal.Applications.*;
import com.omnexa.gawamo.providers.internal.Profiles.OwnerProvider;
import com.omnexa.gawamo.shared.Idempotency;
import com.omnexa.gawamo.shared.web.Page;
import static com.omnexa.gawamo.shared.web.Failure.version;

@RestController
@Transactional
@RequestMapping("/api/v1/providers/me")
class ProviderRoutes {
    record Create(String publicName,String bio,List<UUID> areaIds) {}
    record Edit(String publicName,String bio,List<UUID> areaIds,UUID profileAssetId,Boolean profileImageConsent,Long expectedVersion) {}
    record Draft(List<Evidence> documents) {}
    record EditDraft(List<Evidence> documents,Long expectedVersion) {}
    record Submit(Long expectedVersion) {}

    private final Access access;
    private final Profiles profiles;
    private final Applications applications;
    private final Idempotency keys;

    ProviderRoutes(Access access,Profiles profiles,Applications applications,Idempotency keys) {
        this.access=access;
        this.profiles=profiles;
        this.applications=applications;
        this.keys=keys;
    }

    private UUID owner() { return access.require("PROVIDER").id(); }

    @PostMapping("/profile")
    @ResponseStatus(HttpStatus.CREATED)
    public OwnerProvider create(@RequestBody Create input) {
        UUID user=access.require("CUSTOMER").id();
        profiles.save(user,null,input.publicName(),input.bio(),input.areaIds(),null,null);
        access.grantProvider(user);
        return profiles.view(profiles.own(user,false));
    }

    @GetMapping("/profile")
    public OwnerProvider profile() { return profiles.view(profiles.own(owner(),false)); }

    @PatchMapping("/profile")
    public OwnerProvider edit(@RequestBody Edit input) {
        var p=profiles.own(owner(),true);
        version(input.expectedVersion(),p.version());
        profiles.save(p.user(),p,input.publicName(),input.bio(),input.areaIds(),input.profileAssetId(),input.profileImageConsent());
        return profiles.view(profiles.own(p.user(),false));
    }

    @PostMapping("/applications")
    @ResponseStatus(HttpStatus.CREATED)
    public Application draft(@RequestBody Draft draft) { return applications.draft(owner(),null,null,draft.documents()); }

    @PatchMapping("/applications/{id}")
    public Application edit(@PathVariable UUID id,@RequestBody EditDraft draft) {
        return applications.draft(owner(),id,draft.expectedVersion(),draft.documents());
    }

    @GetMapping("/applications")
    public Page<Application> list(@RequestParam(required=false) String cursor,@RequestParam(defaultValue="20") int limit) {
        return applications.own(profiles.own(owner(),false).id(),cursor,limit);
    }

    @PostMapping("/applications/{id}/submit")
    public Application submit(@PathVariable UUID id,@RequestBody Submit input,@RequestHeader("Idempotency-Key") UUID key) {
        UUID user=owner();
        UUID result=keys.once(user,"submit:"+id,key,input,200,() -> applications.submit(user,id,input.expectedVersion()));
        return applications.detail(applications.find(result,profiles.own(user,false).id(),false));
    }
}
