"use client";

import { useState } from "react";
import { Button, ChoiceBar, Field } from "../../components/ui/controls";
import { Icon } from "../../components/ui/icon";
import { get, Problem, write } from "../../lib/api";
import { State, usePager, when } from "../booking/shared";
import { fields, useAction, useLoad, value } from "../identity/common";

export function ReviewQueue() {
  const [visibility, setVisibility] = useState("");
  const pager = usePager();
  const action = useAction();
  const rows = useLoad(signal => get("/admin/reviews", {
    signal, query: { ...pager.query, ...(visibility ? { visibility } : {}) },
  }), `${visibility}:${pager.cursor}`);

  return <>
    <h1>Review moderation</h1>
    <ChoiceBar label="Review visibility" value={visibility} onChange={value => { setVisibility(value); pager.first(); }}
      options={[["", "All reviews"], ["VISIBLE", "Visible"], ["HIDDEN", "Hidden"]]} />
    <section className="stack queue-list">
      {action.feedback}
      {rows.data ? <>
        {!rows.data.items.length && <p>No matching reviews.</p>}
        {rows.data.items.map(review => {
          const visible = review.visibility === "VISIBLE";
          return <article className="entry stack moderation" key={review.id}>
            <div className="row"><h2>{review.reviewerDisplayName} · {review.rating} / 5</h2><State status={review.visibility} /></div>
            <p>{when(review.createdAt)} Manila · <a href={`/professionals/${review.providerId}`}>Provider profile</a></p>
            <p className="review-text">{review.comment ?? "No written comment."}</p>
            {review.moderationReason && <p><strong>Last moderation reason:</strong> {review.moderationReason}</p>}
            <details>
              <summary>{visible ? "Moderate review" : "Review restoration"}<Icon name="plus" /></summary>
              <form method="post" className="stack" onSubmit={event => {
                const reason = value(fields(event), "reason").trim();
                const input = { expectedVersion: review.version, reason };
                void action.run(async () => {
                  try {
                    await write("post", visible ? "/admin/reviews/{id}/hide" : "/admin/reviews/{id}/restore", input, { id: review.id });
                    rows.reload();
                    return visible ? "Review hidden." : "Review restored.";
                  } catch (error) {
                    if (error instanceof Problem && error.code === "STALE_VERSION") rows.reload();
                    throw error;
                  }
                });
              }}>
                <Field as="textarea" id={`moderation-${review.id}`} name="reason" label="Moderation reason" maxLength={500} required />
                <Button type="submit" variant={visible ? "danger" : "primary"} busy={action.busy}>{visible ? "Hide review" : "Restore review"}</Button>
              </form>
            </details>
          </article>;
        })}
        {pager.links(rows.data.nextCursor)}
      </> : rows.fallback}
    </section>
  </>;
}