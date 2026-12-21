"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useEffectEvent, useRef, useState, type FormEvent } from "react";
import { Badge, Button, Feedback, Field, Skeleton } from "../../components/ui/controls";
import { Avatar } from "../../components/ui/service";
import { Icon } from "../../components/ui/icon";
import { explain, get, Problem, write, type Schema } from "../../lib/api";
import { when } from "../booking/shared";
import { useAction } from "../identity/common";

type ChatMessage = Schema["ChatMessage"];
type Conversation = Schema["Conversation"];
type Notification = Schema["Notification"];

function useVisiblePoll(load: (signal: AbortSignal) => Promise<void>) {
  const [error, setError] = useState<unknown>(null);
  const [attempt, setAttempt] = useState(0);
  const request = useEffectEvent(load);
  useEffect(() => {
    let timer: ReturnType<typeof setTimeout> | undefined;
    let controller: AbortController | undefined;
    let delay = 15_000;
    let stopped = false;
    const stop = () => { clearTimeout(timer); controller?.abort(); };
    const poll = async () => {
      if (stopped || document.visibilityState !== "visible") return;
      const current = new AbortController();
      controller = current;
      try {
        await request(current.signal);
        if (current.signal.aborted) return;
        setError(null);
        delay = 15_000;
      } catch (failure) {
        if (current.signal.aborted) return;
        setError(failure);
        if (failure instanceof Problem && [401, 403, 404].includes(failure.status)) {
          stopped = true;
          return;
        }
        delay = Math.min(delay * 2, 120_000);
      }
      if (!current.signal.aborted) timer = setTimeout(() => { void poll(); }, delay);
    };
    const visibility = () => { stop(); if (!stopped) void poll(); };
    document.addEventListener("visibilitychange", visibility);
    void poll();
    return () => { stopped = true; stop(); document.removeEventListener("visibilitychange", visibility); };
  }, [attempt]);
  return { error, retry: () => setAttempt(value => value + 1) };
}

function unavailable(error: unknown) {
  return error instanceof Problem && [401, 403, 404].includes(error.status);
}

function RefreshError({ error, retry }: { error: unknown; retry: () => void }) {
  return error ? <Feedback tone="danger">{explain(error)}
    {!unavailable(error) && <Button variant="secondary" onClick={retry}>Try again</Button>}
  </Feedback> : null;
}

function merge<T extends { id: string }>(first: T[], second: T[]) {
  return [...new Map([...first, ...second].map(item => [item.id, item])).values()];
}

export function OpenThread({ target }: { target: Schema["OpenConversation"] }) {
  const router = useRouter();
  const action = useAction();
  const key = useRef<string>(null);
  return <div className="stack">
    {action.feedback}
    <Button variant="secondary" busy={action.busy} onClick={() => {
      key.current ??= crypto.randomUUID();
      void action.run(async () => {
        const row = await write("post", "/conversations", target, { key: key.current ?? undefined });
        router.push(`/messages/${row.id}`);
      });
    }}>Messages</Button>
  </div>;
}

export function ConversationList() {
  const [rows, setRows] = useState<Conversation[] | null>(null);
  const [cursor, setCursor] = useState<string | null>(null);
  const paged = useRef(false);
  const action = useAction();
  const { error, retry } = useVisiblePoll(async signal => {
    const page = await get("/conversations", { signal });
    if (signal.aborted) return;
    setRows(current => paged.current ? merge(page.items, (current ?? []).filter(old => !page.items.some(item => item.id === old.id))) : page.items);
    if (!paged.current) setCursor(page.nextCursor);
  });
  return <section className="stack"><h1>Messages</h1><RefreshError error={error} retry={retry} />
    {!rows && !error && <Skeleton label="Loading conversations" />}
    {rows && !unavailable(error) && (!rows.length ? <p>No conversations yet.</p> : <ul className="communication-list">
      {rows.map(row => <li key={row.id} className="conversation-row">
        <Link href={`/messages/${row.id}`}>
          <Avatar name={row.counterpartyDisplayName} />
          <span className="conversation-info">
            <strong>{row.counterpartyDisplayName}</strong>
            <small>{row.bookingId ? "Booking" : "Quote"}{row.readOnly ? " · Read-only" : ""}</small>
            {row.lastMessageAt && <time dateTime={row.lastMessageAt}>{when(row.lastMessageAt)}</time>}
          </span>
          {row.unreadCount > 0 ? <Badge>{row.unreadCount} unread</Badge> : <Icon name="arrow" />}
        </Link>
      </li>)}
    </ul>)}
    {!unavailable(error) && cursor && <Button variant="secondary" busy={action.busy} onClick={() => void action.run(async () => {
      const page = await get("/conversations", { query: { cursor } });
      paged.current = true;
      setRows(current => merge(current ?? [], page.items));
      setCursor(page.nextCursor);
    })}>Older conversations</Button>}
    {action.feedback}
  </section>;
}

function messageOrder(first: ChatMessage, second: ChatMessage) {
  const stamp = (value: string) => value.replace(/(?:\.(\d+))?Z$/, (_, fraction?: string) => `.${(fraction ?? "").padEnd(9, "0")}Z`);
  const left = stamp(first.createdAt) + first.id;
  const right = stamp(second.createdAt) + second.id;
  return left < right ? -1 : left > right ? 1 : 0;
}

function ReportMessage({ conversation, message }: { conversation: string; message: string }) {
  const action = useAction();
  const [receipt, setReceipt] = useState<string>();
  const key = useRef<string>(null);
  if (receipt) return <p role="status">Report received. Reference: {receipt}</p>;
  return <details><summary>Report message</summary><form className="stack" onSubmit={event => {
    event.preventDefault();
    const reason = String(new FormData(event.currentTarget).get("reason") ?? "").trim();
    key.current ??= crypto.randomUUID();
    void action.run(async () => setReceipt((await write("post", "/conversations/{id}/reports", { messageId: message, reason },
      { id: conversation, key: key.current ?? undefined })).id));
  }}>
    <Field as="textarea" name="reason" id={`report-${message}`} label="Reason for reporting" required maxLength={500}
      onChange={() => { key.current = null; }} />
    <Button type="submit" variant="secondary" busy={action.busy}>Submit report</Button>{action.feedback}
  </form></details>;
}

export function ConversationThread({ id, actor }: { id: string; actor: Schema["Actor"] }) {
  const [thread, setThread] = useState<Conversation>();
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [older, setOlder] = useState<string | null>(null);
  const [draft, setDraft] = useState("");
  const [pending, setPending] = useState<Schema["SendMessage"] | null>(null);
  const [sent, setSent] = useState(false);
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState<unknown>(null);
  const pollAnchor = useRef<string>(null);
  const initial = useRef(false);
  const read = useRef<string>(null);
  const scroller = useRef<HTMLDivElement>(null);
  const follow = useRef(true);
  const action = useAction();
  const { error, retry } = useVisiblePoll(async signal => {
    const afterId = pollAnchor.current;
    const [details, page] = await Promise.all([
      get("/conversations/{id}", { id, signal }),
      get("/conversations/{id}/messages", { id, signal, query: afterId ? { afterId } : undefined }),
    ]);
    if (signal.aborted) return;
    setThread(details);
    if (!initial.current) setOlder(page.nextCursor);
    initial.current = true;
    const newest = afterId ? page.items.at(-1) : page.items[0];
    if (newest) {
      pollAnchor.current = newest.id;
      setMessages(current => merge(current, page.items).sort(messageOrder));
    }
    const mark = newest?.id ?? pollAnchor.current;
    if (mark && follow.current && mark !== read.current && details.unreadCount > 0 && !signal.aborted) {
      await write("post", "/conversations/{id}/read", { lastReadMessageId: mark }, { id, signal });
      if (!signal.aborted) read.current = mark;
    }
  });

  useEffect(() => {
    if (follow.current && scroller.current) scroller.current.scrollTop = scroller.current.scrollHeight;
  }, [messages]);

  async function send(input: Schema["SendMessage"]) {
    setPending(input); setSending(true); setSent(false); setSendError(null);
    try {
      const message = await write("post", "/conversations/{id}/messages", input, { id, key: input.clientMessageId });
      setMessages(current => merge(current, [message]).sort(messageOrder));
      setDraft(""); setPending(null); setSent(true);
    } catch (failure) {
      setSendError(failure);
      if (failure instanceof Problem && ![429, 503].includes(failure.status)) retry();
    } finally { setSending(false); }
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    if (!thread?.readOnly && !sending && draft.trim()) void send(pending ?? { body: draft.trim(), clientMessageId: crypto.randomUUID() });
  }

  return <section className="panel stack"><Link href="/messages">All messages</Link><h1>{unavailable(error) ? "Messages" : thread?.counterpartyDisplayName ?? "Messages"}</h1>
    <RefreshError error={error} retry={retry} />
    {!thread && !error && <Skeleton label="Loading messages" />}
    {thread && !unavailable(error) && <>
      <div className="actions">
        {thread.previousConversationId && <Link href={`/messages/${thread.previousConversationId}`}>Previous quote conversation</Link>}
        <Button variant="secondary" busy={action.busy} onClick={() => void action.run(async () => {
          setThread(await write("put", "/conversations/{id}/block", { blocked: !thread.blockedByMe }, { id }));
        })}>{thread.blockedByMe ? "Unblock messages" : "Block messages"}</Button>
      </div>
      {older && <Button variant="secondary" busy={action.busy} onClick={() => void action.run(async () => {
        const page = await get("/conversations/{id}/messages", { id, query: { cursor: older } });
        follow.current = false;
        setMessages(current => merge(page.items, current).sort(messageOrder));
        setOlder(page.nextCursor);
      })}>Older messages</Button>}
      <div ref={scroller} tabIndex={0} role="log" aria-label="Conversation history" className="communication-history"
        onScroll={event => { const element = event.currentTarget; follow.current = element.scrollHeight - element.scrollTop - element.clientHeight < 48; }}>
        {messages.length === 0 ? <p>No messages yet.</p> : <ol className="communication-list">
          {messages.map(message => <li key={message.id} className={message.senderId === actor.id ? "outgoing" : "incoming"}>
            <div><strong>{message.senderId === actor.id ? "You" : message.senderDisplayName}</strong>
            <time dateTime={message.createdAt}>{when(message.createdAt)}</time></div>
            <p className="message-body">{message.body}</p>
            {message.senderId !== actor.id && <ReportMessage conversation={id} message={message.id} />}
          </li>)}
        </ol>}
      </div>
      {thread.unreadCount > 0 && pollAnchor.current && <Button variant="secondary" busy={action.busy} onClick={() => void action.run(async () => {
        const lastReadMessageId = pollAnchor.current;
        if (!lastReadMessageId) return;
        await write("post", "/conversations/{id}/read", { lastReadMessageId }, { id });
        read.current = lastReadMessageId; retry();
      })}>Mark as read</Button>}
      {action.feedback}
      {thread.readOnly ? <Feedback>This conversation is read-only.</Feedback> : <form className="stack" onSubmit={submit}>
        <Field as="textarea" id="chat-body" label="Message" rows={3} maxLength={2000} required disabled={sending || pending !== null}
          value={draft} onChange={event => { setDraft(event.currentTarget.value); setSent(false); }} />
        <div className="actions"><Button type="submit" busy={sending} disabled={!draft.trim()}>{pending && !sending ? "Retry send" : "Send message"}</Button>
          {sendError != null && pending && <Button variant="secondary" onClick={() => { setPending(null); setSendError(null); }}>Edit draft</Button>}
        </div>
        {sending && <p role="status">Queued to send.</p>}
        {sent && <p role="status">Sent.</p>}
        {sendError != null && <Feedback tone="danger">Send failed. {explain(sendError)}</Feedback>}
      </form>}
    </>}
  </section>;
}

const noticeLabels: Record<string, string> = {
  BookingRequested: "New booking request", BookingConfirmed: "Booking confirmed", BookingDeclined: "Booking declined",
  BookingStarted: "Work started", BookingCompletionRequested: "Completion requested", BookingCompleted: "Booking completed",
  BookingCancelled: "Booking cancelled", BookingExpired: "Booking request expired", QuoteSubmitted: "New quote",
  QuoteAccepted: "Quote accepted", QuoteWithdrawn: "Quote withdrawn", QuoteRejected: "Another quote was accepted",
  QuoteExpired: "Quote expired", JobRequestExpired: "Job request expired", JobRequestClosed: "Job request closed",
  ProviderApplicationSubmitted: "Provider application submitted", ProviderDecisionRecorded: "Provider decision available",
  MessageSent: "New message",
};

function noticeHref(row: Notification) {
  switch (row.resourceType) {
    case "BOOKING": return `/bookings/${row.resourceId}`;
    case "PROVIDER_BOOKING": return `/provider/bookings/${row.resourceId}`;
    case "REQUEST": return `/requests/${row.resourceId}`;
    case "PROVIDER_REQUEST": return `/provider/requests/${row.resourceId}`;
    case "CONVERSATION": return `/messages/${row.resourceId}`;
    case "APPLICATION": return "/provider/apply";
  }
}

export function NotificationList() {
  const [rows, setRows] = useState<Notification[] | null>(null);
  const [cursor, setCursor] = useState<string | null>(null);
  const [unread, setUnread] = useState(false);
  const paged = useRef(false);
  const action = useAction();
  const { error, retry } = useVisiblePoll(async signal => {
    const page = await get("/notifications", { signal, query: { unread: String(unread) } });
    if (signal.aborted) return;
    setRows(current => paged.current ? merge(page.items, (current ?? []).filter(old => !page.items.some(row => row.id === old.id))) : page.items);
    if (!paged.current) setCursor(page.nextCursor);
  });
  return <section className="stack">
    <div className="row workspace-heading"><h1>Notifications</h1>
    <label className="unread-filter"><input type="checkbox" checked={unread} onChange={event => {
      setUnread(event.currentTarget.checked); setRows(null); setCursor(null); paged.current = false; retry();
    }} /> Unread only</label>
    </div>
    <RefreshError error={error} retry={retry} />
    {!rows && !error && <Skeleton label="Loading notifications" />}
    {rows && !unavailable(error) && (!rows.length ? <p>{unread ? "No unread notifications." : "No notifications yet."}</p> :
      <ul className="communication-list">{rows.map(row => <li key={row.id} className="notification-row">
        <div><Link href={noticeHref(row)}>{noticeLabels[row.type] ?? "GawaMo update"}</Link>
          <time dateTime={row.createdAt}>{when(row.createdAt)}</time></div>
        {!row.readAt && <Button variant="secondary" busy={action.busy} onClick={() => void action.run(async () => {
          await write("post", "/notifications/{id}/read", undefined, { id: row.id });
          paged.current = false; retry();
        })}>Mark as read</Button>}
      </li>)}</ul>)}
    {!unavailable(error) && cursor && <Button variant="secondary" busy={action.busy} onClick={() => void action.run(async () => {
      const page = await get("/notifications", { query: { cursor, unread: String(unread) } });
      paged.current = true;
      setRows(current => merge(current ?? [], page.items));
      setCursor(page.nextCursor);
    })}>Older notifications</Button>}
    {action.feedback}
  </section>;
}