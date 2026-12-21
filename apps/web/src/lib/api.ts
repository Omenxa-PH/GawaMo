import type { components, paths } from "@gawamo/api-client";

export type Schema = components["schemas"];
export type Role = Schema["Actor"]["roles"][number];
type Method = "get" | "put" | "post" | "patch" | "delete";
type Endpoint<M extends Method> = {
  [P in keyof paths]: paths[P][M] extends { responses: unknown } ? P : never
}[keyof paths];
type ResponseOf<O> = O extends { responses: infer R }
  ? R[keyof R & (200 | 201 | 202 | 204)] extends { content: { "application/json": infer T } } ? T : void
  : never;
type Input<O> = O extends { requestBody: { content: { "application/json": infer T } } }
  ? T : O extends { requestBody: { content: { "multipart/form-data": unknown } } } ? FormData : undefined;

export class Problem extends Error {
  constructor(readonly code: Schema["Problem"]["code"], readonly status: number) { super(code); }
}

export function explain(error: unknown) {
  if (!(error instanceof Problem)) return "We couldn’t reach GawaMo. Check your connection and try again.";
  switch (error.code) {
    case "AUTH_REQUIRED": return "Please log in again to continue.";
    case "CSRF_INVALID": return "This form expired. Please try again.";
    case "RATE_LIMITED": return "Too many attempts. Wait a minute and try again.";
    case "EMAIL_NOT_VERIFIED": return "Verify your email before continuing.";
    case "NOT_FOUND": case "FORBIDDEN": return "This information isn’t available to your account.";
    case "SLOT_UNAVAILABLE": return "This time conflicts with the current calendar. Check the available times and try again.";
    case "QUOTE_EXPIRED": return "This quote has expired. Refresh the comparison to see current quotes.";
    case "REQUEST_ALREADY_BOOKED": return "A quote was already accepted for this request. Check your bookings.";
    case "IDEMPOTENCY_CONFLICT": return "This submission differs from the previous one. Check the latest details before trying again.";
    case "STALE_VERSION": return "This record changed. Reload the page before editing it again.";
    case "CASH_AMOUNT_MISMATCH": return "The amount does not match the booking. No cash report was saved.";
    case "INVALID_TRANSITION": return "This action isn’t available in the current state. Check the details and refresh.";
    case "FILE_TOO_LARGE": return "Choose a file no larger than 10 MB.";
    case "UNSUPPORTED_MEDIA": return "Check the file type and contents, then try again.";
    case "INVALID_INPUT": return "Check the details you entered and try again.";
    default: return "We couldn’t complete that request. Please try again later.";
  }
}

type Options = { id?: string; query?: Record<string, string>; key?: string; signal?: AbortSignal };

async function send<T>(method: Method, path: string, data: unknown, options: Options): Promise<T> {
  const headers = new Headers({ Accept: "application/json, application/problem+json" });
  if (method !== "get") {
    const { csrfToken } = await get("/auth/csrf");
    headers.set("X-CSRF-Token", csrfToken);
    if (!(data instanceof FormData)) headers.set("Content-Type", "application/json");
    if (options.key) headers.set("Idempotency-Key", options.key);
  }
  const query = new URLSearchParams(options.query).toString();
  const url = "/api/v1" + path.replace("{id}", encodeURIComponent(options.id ?? "")) + (query ? "?" + query : "");
  const response = await fetch(url, {
    method: method.toUpperCase(), headers, credentials: "same-origin", cache: "no-store",
    body: data instanceof FormData ? data : JSON.stringify(data), signal: options.signal, redirect: "error",
  });
  if (!response.ok) {
    const problem: Schema["Problem"] | null = await response.json().catch(() => null);
    throw new Problem(problem?.code ?? "DEPENDENCY_UNAVAILABLE", response.status);
  }
  return response.status === 204 ? undefined as T : response.json();
}

export function get<P extends Endpoint<"get">>(path: P, options: Options = {}) {
  return send<ResponseOf<paths[P]["get"]>>("get", path, undefined, options);
}

export function write<M extends Exclude<Method,"get">, P extends Endpoint<M>>(
  method: M, path: P, body: Input<paths[P][M]>, options: Options = {},
) {
  return send<ResponseOf<paths[P][M]>>(method, path, body, options);
}

export async function upload(file: File, purpose: Schema["Upload"]["purpose"]) {
  if (file.size > 10485760) throw new Problem("FILE_TOO_LARGE", 413);
  const data = new FormData();
  data.set("file", file);
  data.set("purpose", purpose);
  const result = await write("post", "/assets", data);
  if (result.scanStatus !== "CLEAN") {
    throw new Problem(result.scanStatus === "PENDING" ? "DEPENDENCY_UNAVAILABLE" : "UNSUPPORTED_MEDIA", 415);
  }
  return result.id;
}
