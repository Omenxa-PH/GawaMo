"use client";

import { Badge, Button, Field, Feedback } from "../../components/ui/controls";
import { get, upload, write } from "../../lib/api";
import { BookingRows } from "../booking/bookings";
import { Icon } from "../../components/ui/icon";
import { fields, useAction, useAreas, useLoad, value } from "./common";

export function Profile({ create = false }: { create?: boolean }) {
  const profile = useLoad(async signal => create ? null : get("/providers/me/profile", { signal }));
  const areas = useAreas();
  const action = useAction();
  if (!areas.data) return areas.fallback;
  if (!create && !profile.data) return profile.fallback;
  const current = profile.data;
  const locked = current?.status === "SUSPENDED" || current?.status === "PENDING";
  return <>
    <h1>{create ? "Apply as a provider" : "Provider profile"}</h1>
    <p>For adult solo providers in the Cabuyao pilot. Use synthetic details only. A verification decision does not authorize trade work.</p>
    {locked && <Feedback>Profile changes are unavailable during review or suspension.</Feedback>}
    <form method="post" className="panel stack" onSubmit={event => {
      const data = fields(event);
      const body = { publicName: value(data, "publicName"), bio: value(data, "bio"), areaIds: data.getAll("area").map(String) };
      void action.run(async () => {
        if (current) {
          const file = data.get("photo");
          const profileAssetId = file instanceof File && file.size ? await upload(file, "PROFILE") : undefined;
          const profileImageConsent = !!(profileAssetId || current.profileImageUrl) && data.has("profileImageConsent");
          await write("patch", "/providers/me/profile", { ...body, expectedVersion: current.version, profileAssetId, profileImageConsent });
          profile.reload();
          return "Your profile was saved.";
        }
        await write("post", "/providers/me/profile", body);
        location.replace("/provider/apply");
      });
    }}>
      <fieldset className="stack" disabled={locked}>
        <Field id="publicName" name="publicName" label="Provider name" defaultValue={current?.publicName} required maxLength={80} />
        <Field as="textarea" id="bio" name="bio" label="About your services" defaultValue={current?.bio} required maxLength={2000}
          hint="Leave out contact information and home addresses." />
        <Field as="select" id="area" name="area" label="Service area" multiple={areas.data.items.length > 1}
          defaultValue={areas.data.items.length > 1 ? current?.areaIds : current?.areaIds[0]} required>
          {areas.data.items.map(area => <option key={area.id} value={area.id}>{area.label}, {area.province}</option>)}
        </Field>
        {!create && <Field id="photo" name="photo" label="Replace profile photo (optional)" type="file"
          accept="image/jpeg,image/png" hint="Use a synthetic JPEG or PNG up to 10 MB."
          onChange={event => {
            const consent = event.currentTarget.form?.elements.namedItem("profileImageConsent");
            if (consent instanceof HTMLInputElement) consent.checked = false;
          }} />}
        {!create && <label className="consent">
          <input type="checkbox" name="profileImageConsent" defaultChecked={current?.profileImageConsent} />
          Show a sanitized copy of this photo on the public provider profile when eligible.
        </label>}
        {create && <label className="consent"><input type="checkbox" required /> This application is for an adult solo test provider.</label>}
      </fieldset>
      {current?.profileImageUrl && <a href={current.profileImageUrl} download>Download current private photo</a>}
      {action.feedback}
      {!locked && <Button busy={action.busy} type="submit">{create ? "Create profile and continue" : "Save profile"}</Button>}
    </form>
  </>;
}

export function ProviderHome() {
  const profile = useLoad(signal => get("/providers/me/profile", { signal }));
  if (!profile.data) return profile.fallback;
  const item = profile.data;
  return <>
    <div className="workspace-heading row">
      <div><div className="eyebrow">Provider overview</div><h1>{item.publicName}</h1></div>
      {item.verified && <a className="button" href="/provider/requests">Open job queue<Icon name="arrow" /></a>}
    </div>
    <section className="provider-status">
      <Badge tone={item.verified ? "success" : "warning"}>{item.status.toLowerCase()}</Badge>
      <p>{item.status === "PENDING" ? "Your application is with a verifier." :
        item.status === "SUSPENDED" ? "New work is unavailable while your profile is suspended." :
        item.verified ? "Your test identity was reviewed. You can manage synthetic service listings." :
        "Open your application to review the next steps."}</p>
    </section>
    {item.verified && <section className="agenda stack">
      <h2>Pending bookings</h2>
      <BookingRows provider status="PENDING" />
    </section>}
    {(item.verified || item.status === "SUSPENDED") && <section className="agenda stack">
      <div className="row"><h2>Confirmed bookings</h2>{item.verified && <a href="/provider/calendar">Manage schedule</a>}</div>
      <BookingRows provider status="CONFIRMED" compact />
    </section>}
    <nav className="workspace-shortcuts" aria-label="Manage business">
      {item.verified && <a href="/provider/offerings"><Icon name="list" />Manage offerings<Icon name="arrow" /></a>}
      <a href="/provider/profile"><Icon name="user" />View profile<Icon name="arrow" /></a>
      <a href="/provider/apply"><Icon name="check" />View application<Icon name="arrow" /></a>
    </nav>
  </>;
}

export function Application() {
  const action = useAction();
  const page = useLoad(signal => get("/providers/me/applications", { signal }));
  if (!page.data) return page.fallback;
  const current = page.data.items[0];
  const draft = current?.status === "DRAFT" ? current : undefined;
  const doc = draft?.documents[0];
  return <>
    <h1>Provider application</h1>
    {action.feedback}
    {current && <section className="panel stack">
      <div className="row"><h2>Latest application</h2><Badge>{current.status.toLowerCase()}</Badge></div>
      {current.reason && <p>Review reason · {current.reason}</p>}
      {current.status === "SUBMITTED" && <p>A verifier will review your document. Changes are locked during review.</p>}
      {current.status === "APPROVED" && <p>Identity review complete. Check your provider status for any restrictions.</p>}
      {current.documents.map(d => <p key={d.id}>Test identity document · {d.reviewStatus.toLowerCase()} · expires {d.expiresOn}</p>)}
    </section>}
    {(!current || draft || current.status === "REJECTED") &&
      <form method="post" className="panel stack" onSubmit={event => {
        const data = fields(event);
        void action.run(async () => {
          const file = data.get("document");
          const assetId = file instanceof File && file.size ? await upload(file, "VERIFICATION") : doc?.assetId;
          const documents = assetId ? [{ assetId, documentType: "SYNTHETIC_ID" as const, expiresOn: value(data, "expiresOn") }] : [];
          if (draft) await write("patch", "/providers/me/applications/{id}", { documents, expectedVersion: draft.version }, { id: draft.id });
          else await write("post", "/providers/me/applications", { documents });
          page.reload();
          return "Draft saved.";
        });
      }}>
        <h2>{current?.status === "REJECTED" ? "Start a new application" : "Identity evidence"}</h2>
        <Feedback tone="warning">Use a synthetic test file only. Never upload a real ID. Files must pass a security scan before review.</Feedback>
        <Field id="document" name="document" type="file" label={doc ? "Replace test document" : "Test document"}
          accept="image/jpeg,image/png,application/pdf" hint="JPEG, PNG or PDF up to 10 MB. A draft may be saved without a document."
          onChange={event => {
            const date = event.currentTarget.form?.elements.namedItem("expiresOn");
            if (date instanceof HTMLInputElement) date.required = !!doc || !!event.currentTarget.files?.length;
          }} />
        <Field id="expiresOn" name="expiresOn" type="date" label="Document expiry date" required={!!doc} defaultValue={doc?.expiresOn} />
        <Button variant="secondary" busy={action.busy} type="submit">Save draft</Button>
      </form>}
    {draft && doc && <Button busy={action.busy} onClick={() => {
      if (window.confirm("Submit the saved draft for verification? It will be locked for review.")) {
        void action.run(async key => {
          await write("post", "/providers/me/applications/{id}/submit", { expectedVersion: draft.version }, { id: draft.id, key });
          page.reload();
          return "Application sent for review.";
        }, [draft.id, draft.version]);
      }
    }}>Submit saved application</Button>}
  </>;
}
