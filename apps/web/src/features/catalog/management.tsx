"use client";

import { useState } from "react";
import { Badge, Button, Field, Feedback } from "../../components/ui/controls";
import { get, upload, write, Problem, type Schema } from "../../lib/api";
import { php } from "../../lib/money";
import { fields, useAction, useLoad, value } from "../identity/common";

function useCatalogPage() {
  const [cursor, setCursor] = useState("");
  return {
    cursor,
    query: cursor ? { cursor } : undefined,
    controls: (next: string | null) => <div className="row">
      {cursor && <Button variant="secondary" onClick={() => setCursor("")}>First page</Button>}
      {next && <Button variant="secondary" onClick={() => setCursor(next)}>Next page</Button>}
    </div>,
  };
}

export async function categoryOptions(signal: AbortSignal) {
  const items: Schema["CatalogCategory"][] = [];
  let cursor = "";
  do {
    const query: Record<string, string> = cursor ? { cursor, limit: "50" } : { limit: "50" };
    const page = await get("/categories", { signal, query });
    items.push(...page.items);
    cursor = page.nextCursor ?? "";
  } while (cursor);
  return items;
}

export function cents(amount: string) {
  if (!/^\d{1,6}(?:\.\d{1,2})?$/.test(amount)) throw new Problem("INVALID_INPUT", 400);
  const [whole, fraction = ""] = amount.split(".");
  return Number(whole) * 100 + Number(fraction.padEnd(2, "0"));
}

export function OfferingManager() {
  const [editing, setEditing] = useState<string>();
  const pager = useCatalogPage();
  const profile = useLoad(signal => get("/providers/me/profile", { signal }));
  const list = useLoad(signal => get("/providers/me/offerings", { signal, query: pager.query }), pager.cursor);
  const categories = useLoad(categoryOptions);
  const selected = list.data?.items.find(item => item.id === editing);
  const enabled = profile.data?.verified && profile.data.status === "APPROVED";
  return <>
    <h1>Service offerings</h1>
    {!profile.data ? profile.fallback : !enabled ?
      <Feedback>Creating, editing and publishing require an eligible provider profile.</Feedback> :
      !categories.data ? categories.fallback :
      !categories.data.length && !selected ?
        <Feedback>Operations needs to activate a service category before you can create an offering.</Feedback> :
        <OfferingEditor key={selected ? selected.id + ":" + selected.version : "new"} item={selected} categories={categories.data}
          reload={list.reload} close={() => setEditing(undefined)} />}
    <section className="panel stack">
      <h2>Your offerings</h2>
      {list.data ? <>
        {!list.data.items.length && <p>No offerings on this page.</p>}
        {list.data.items.map(item => <OfferingRow key={item.id} item={item} approved={!!enabled}
          edit={() => setEditing(item.id)} reload={list.reload} />)}
        {pager.controls(list.data.nextCursor)}
      </> : list.fallback}
    </section>
  </>;
}

function OfferingEditor({ item, categories, reload, close }: {
  item?: Schema["OwnerOffering"]; categories: Schema["CatalogCategory"][]; reload: () => void; close: () => void;
}) {
  const action = useAction();
  const [mode, setMode] = useState<Schema["PriceMode"]>(item?.priceMode ?? "FIXED");
  const present = categories.some(category => category.id === item?.categoryId);
  return <form className="panel stack" method="post" onSubmit={event => {
    const data = fields(event);
    void action.run(async () => {
      const file = data.get("image");
      const detach = data.has("removeImage");
      const price = mode === "FIXED" ? cents(value(data, "price")) : null;
      const duration = value(data, "duration");
      const imageAssetId = detach ? undefined : file instanceof File && file.size ? await upload(file, "OFFERING") : item?.imageAssetId;
      const input: Schema["NewOffering"] = {
        title: value(data, "title"), description: value(data, "description"), categoryId: value(data, "category"),
        priceMode: mode, fixedPriceCentavos: price, durationMinutes: duration ? Number(duration) : null,
        imageAssetId, imageConsent: !!imageAssetId && data.has("imageConsent"),
      };
      if (item) {
        await write("patch", "/providers/me/offerings/{id}", { ...input, expectedVersion: item.version }, { id: item.id });
      } else {
        await write("post", "/providers/me/offerings", input);
      }
      reload();
      return item ? "Changes saved." : "Offering draft saved.";
    });
  }}>
    <h2>{item ? "Edit " + item.title : "Create an offering"}</h2>
    <Field as="select" id="offering-category" name="category" label="Category" required defaultValue={item?.categoryId ?? ""}>
      <option value="" disabled>Choose a category</option>
      {!present && item && <option value={item.categoryId} disabled>Current category is inactive</option>}
      {categories.map(category => <option key={category.id} value={category.id}>{category.label}</option>)}
    </Field>
    <Field id="offering-title" name="title" label="Service title" required maxLength={100} defaultValue={item?.title} />
    <Field as="textarea" id="offering-description" name="description" label="Service description" required maxLength={2000}
      defaultValue={item?.description} hint="Leave out contact information and exact addresses." />
    <Field as="select" id="offering-mode" name="mode" label="Price mode" value={mode}
      onChange={event => setMode(event.target.value === "QUOTE" ? "QUOTE" : "FIXED")}>
      <option value="FIXED">Fixed price</option><option value="QUOTE">Quote required</option>
    </Field>
    {mode === "FIXED" && <Field id="offering-price" name="price" label="Fixed price (PHP)" inputMode="decimal" required
      pattern="[0-9]{1,6}(\.[0-9]{1,2})?" maxLength={9} defaultValue={item?.fixedPriceCentavos ? (item.fixedPriceCentavos / 100).toFixed(2) : ""}
      hint="Enter up to ₱100,000 with at most two decimal places." />}
    <Field id="offering-duration" name="duration" label="Duration in minutes" type="number" min={15} step={15} max={2147483647}
      required={mode === "FIXED"} defaultValue={item?.durationMinutes ?? ""} hint="Use multiples of 15. Optional for quotes." />
    <Field id="offering-image" name="image" label="Service image (optional)" type="file" accept="image/jpeg,image/png"
      hint="Upload a synthetic JPEG or PNG up to 10 MB." onChange={event => {
        const consent = event.currentTarget.form?.elements.namedItem("imageConsent");
        if (consent instanceof HTMLInputElement) consent.checked = false;
      }} />
    {item?.imageAssetId && <div className="row">
      <a href={"/api/v1/assets/" + item.imageAssetId} download>Download current private image</a>
      <label className="consent"><input type="checkbox" name="removeImage" /> Remove current image</label>
    </div>}
    <label className="consent"><input type="checkbox" name="imageConsent" defaultChecked={item?.imageConsent} />
      Show a sanitized copy of this image when the offering is public.
    </label>
    {action.feedback}
    <div className="row"><Button type="submit" busy={action.busy}>{item ? "Save changes" : "Save draft"}</Button>
      {item && <Button variant="secondary" onClick={close}>Close editor</Button>}</div>
  </form>;
}

function OfferingRow({ item, approved, edit, reload }: {
  item: Schema["OwnerOffering"]; approved: boolean; edit: () => void; reload: () => void;
}) {
  const action = useAction();
  const id = item.id;
  const published = item.status === "PUBLISHED";
  return <article className="entry stack">
    <div className="row"><h3>{item.title}</h3><Badge>{item.status.toLowerCase()}</Badge></div>
    <p>{item.fixedPriceCentavos === null ? "Quote required" : php(item.fixedPriceCentavos)}</p>
    {action.feedback}
    <div className="row">
      {approved && <Button variant="secondary" onClick={edit}>Edit offering</Button>}
      {(approved || published) && <Button variant="secondary" busy={action.busy} onClick={() => {
        void action.run(async () => {
          await write("post", published ? "/providers/me/offerings/{id}/unpublish" : "/providers/me/offerings/{id}/publish",
            { expectedVersion: item.version }, { id });
          reload();
        });
      }}>{published ? "Unpublish" : "Publish saved offering"}</Button>}
      {item.status === "DRAFT" && <Button variant="danger" busy={action.busy} onClick={() => {
        if (window.confirm("Delete this unpublished draft?")) void action.run(async () => {
          await write("delete", "/providers/me/offerings/{id}", undefined,
            { id, query: { expectedVersion: String(item.version) } });
          reload();
        });
      }}>Delete draft</Button>}
      {published && <a href={"/services/" + id}>Open public listing</a>}
    </div>
  </article>;
}

export function CategoryManager() {
  const [editing, setEditing] = useState<string>();
  const pager = useCatalogPage();
  const list = useLoad(signal => get("/admin/categories", { signal, query: pager.query }), pager.cursor);
  const selected = list.data?.items.find(category => category.id === editing);
  return <>
    <h1>Service categories</h1>
    <p>Activate categories for synthetic catalog testing. Categories with a credential rule cannot publish services in this phase.</p>
    <CategoryEditor key={selected ? selected.id + ":" + selected.version : "new"} item={selected}
      reload={list.reload} close={() => setEditing(undefined)} />
    <section className="panel stack">
      <h2>All categories</h2>
      {list.data ? <>
        {!list.data.items.length && <p>No categories on this page.</p>}
        {list.data.items.map(category => <article className="entry stack" key={category.id}>
          <div className="row"><h3>{category.label}</h3><Badge>{category.active ? "Active" : "Inactive"}</Badge></div>
          <p>{category.slug}</p>
          {category.description && <p>{category.description}</p>}
          {category.credentialRule && <p>Credential rule · {category.credentialRule}</p>}
          <Button variant="secondary" onClick={() => setEditing(category.id)}>Edit {category.label}</Button>
        </article>)}
        {pager.controls(list.data.nextCursor)}
      </> : list.fallback}
    </section>
  </>;
}

function CategoryEditor({ item, reload, close }: { item?: Schema["AdminCategory"]; reload: () => void; close: () => void }) {
  const action = useAction();
  return <form className="panel stack" method="post" onSubmit={event => {
    const data = fields(event);
    const input = {
      label: value(data, "label"), description: value(data, "description").trim() || null,
      credentialRule: value(data, "credentialRule").trim() || null, active: data.has("active"),
    };
    void action.run(async () => {
      if (item) await write("patch", "/admin/categories/{id}", { ...input, expectedVersion: item.version }, { id: item.id });
      else await write("post", "/admin/categories", { ...input, slug: value(data, "slug") });
      reload();
      return "Category saved.";
    });
  }}>
    <h2>{item ? "Edit " + item.label : "Create a category"}</h2>
    {!item && <Field id="category-slug" name="slug" label="Slug" required maxLength={80} pattern="[a-z0-9]+(-[a-z0-9]+)*"
      hint="Use lowercase letters, numbers and hyphens." />}
    <Field id="category-label" name="label" label="Label" defaultValue={item?.label} required maxLength={80} />
    <Field as="textarea" id="category-description" name="description" label="Description (optional)"
      maxLength={2000} defaultValue={item?.description ?? ""} />
    <Field as="textarea" id="credentialRule" name="credentialRule" label="Credential rule (optional)"
      maxLength={500} defaultValue={item?.credentialRule ?? ""} />
    <label className="consent"><input type="checkbox" name="active" defaultChecked={item?.active} /> Active</label>
    {action.feedback}
    <div className="row"><Button type="submit" busy={action.busy}>Save category</Button>
      {item && <Button variant="secondary" onClick={close}>Close editor</Button>}</div>
  </form>;
}
