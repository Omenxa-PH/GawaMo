"use client";

import { useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { Button, Feedback, Skeleton } from "../../components/ui/controls";
import { Masthead } from "../../components/layout/brand";
import { explain, get, Problem, write } from "../../lib/api";

export function Panel({ children }: { children: ReactNode }) {
  return <>
    <Masthead><a href="/">Back to home</a></Masthead>
    <main className="wrap frame account-card" id="content" tabIndex={-1}>
      <div className="panel stack">{children}</div>
    </main>
  </>;
}

export function value(form: FormData, name: string) { return String(form.get(name) ?? ""); }
export function bookingDestination(path: string | null) {
  if (!path) return null;
  const id = "[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}";
  return new RegExp(`^/(?:book/${id}|requests/new(?:\\?categoryId=${id})?)$`).test(path) ? path : null;
}

function LoginLink() {
  const destination = bookingDestination(location.pathname + location.search);
  return <a href={destination ? "/login?next=" + encodeURIComponent(destination) : "/login"}>Log in</a>;
}

export function fields(event: FormEvent<HTMLFormElement>) {
  event.preventDefault();
  return new FormData(event.currentTarget);
}

export function useAction() {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>();
  const [message, setMessage] = useState("");
  const pending = useRef(false);
  const retry = useRef<{ input: string; key: string } | null>(null);

  async function run(task: (key: string) => Promise<string | void>, payload?: unknown) {
    if (pending.current) return;
    pending.current = true;
    setBusy(true);
    setError(null);
    setMessage("");
    try {
      const input = JSON.stringify(payload ?? null);
      if (retry.current?.input !== input) retry.current = { input, key: crypto.randomUUID() };
      setMessage(await task(retry.current.key) || "");
      retry.current = null;
    } catch (reason) {
      setError(reason);
    } finally {
      pending.current = false;
      setBusy(false);
    }
  }

  const feedback = error ? <Feedback tone="danger">{explain(error)}
    {error instanceof Problem && error.status === 401 && <> <LoginLink /></>}
    {error instanceof Problem && error.status === 409 && <> <a href="">Reload</a></>}
  </Feedback> : message ? <Feedback tone="success">{message}</Feedback> : null;
  return { run, busy, error, feedback };
}

export function useLoad<T>(loader: (signal: AbortSignal) => Promise<T>, key = "") {
  const [revision, setRevision] = useState(0);
  const [state, setState] = useState<{ data?: T; error?: unknown; id: string }>();
  const id = key + ":" + revision;
  const load = useRef(loader);
  useEffect(() => { load.current = loader; });
  useEffect(() => {
    const control = new AbortController();
    load.current(control.signal).then(data => {
      if (!control.signal.aborted) setState({ data, id });
    }).catch(error => { if (!control.signal.aborted) setState({ error, id }); });
    return () => control.abort();
  }, [id]);
  const reload = () => setRevision(n => n + 1);
  const current = state?.id === id ? state : undefined;
  const fallback = current?.error ? <Feedback tone="danger">{explain(current.error)}{" "}
    {current.error instanceof Problem && current.error.status === 401 ? <LoginLink /> :
      <Button variant="secondary" onClick={reload}>Try again</Button>}</Feedback> : <Skeleton label="Loading…" />;
  return { data: current?.data, error: current?.error, fallback, reload };
}

export function SignOut() {
  const action = useAction();
  return <div className="stack sign-out">{action.feedback}
    <Button variant="secondary" busy={action.busy} onClick={() => {
      if (window.confirm("Log out of this session?")) void action.run(async () => {
        await write("post", "/auth/logout", undefined);
        location.replace("/login");
      });
    }}>Log out</Button>
  </div>;
}

export function useAreas() { return useLoad(signal => get("/areas", { signal })); }
