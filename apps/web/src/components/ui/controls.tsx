import type { ComponentProps, ReactNode } from "react";
import { Icon } from "./icon";

export function Button({ variant = "primary", busy, children, disabled, ...props }:
  Omit<ComponentProps<"button">, "className"> & {
    variant?: "primary" | "secondary" | "danger";
    busy?: boolean;
  }) {
  return (
    <button type="button" {...props} className={`button ${variant}`} disabled={busy || disabled} aria-busy={busy}>
      {children}
    </button>
  );
}

export function ChoiceBar({ label, options, value, onChange }: {
  label: string; options: [string, ReactNode][]; value: string; onChange: (value: string) => void;
}) {
  return <div className="work-switch" role="group" aria-label={label}>
    {options.map(([key, text]) => <Button key={key} aria-pressed={value === key} onClick={() => onChange(key)}>{text}</Button>)}
  </div>;
}

type FieldProps = { id: string; label: string; hint?: string; error?: string } & (
  | ({ as?: "input" } & ComponentProps<"input">)
  | ({ as: "select" } & ComponentProps<"select">)
  | ({ as: "textarea" } & ComponentProps<"textarea">)
);

function nativeProps<T extends { as?: string }>(field: T) {
  const attrs = { ...field };
  delete attrs.as;
  return attrs;
}

export function Field({ label, hint, error, ...field }: FieldProps) {
  const { id } = field;
  const description = [hint && id + "-hint", error && id + "-error"].filter(Boolean).join(" ");
  const access = { "aria-invalid": !!error, "aria-describedby": description || undefined };
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      {hint && <small id={id + "-hint"}>{hint}</small>}
      {field.as === "select" ? <select {...nativeProps(field)} {...access} /> :
        field.as === "textarea" ? <textarea {...nativeProps(field)} {...access} /> :
          <input {...nativeProps(field)} {...access} />}
      {error && <small className="danger" id={id + "-error"} role="alert">{error}</small>}
    </div>
  );
}

type Tone = "neutral" | "success" | "warning" | "danger";
type StatusProps = { tone?: Tone; children: ReactNode };

export function Badge({ tone = "neutral", children }: StatusProps) {
  return <span className={`badge ${tone}`}>{children}</span>;
}

export function Feedback({ tone = "neutral", children, toast = false }: StatusProps & { toast?: boolean }) {
  return (
    <div className={`notice ${tone} ${toast ? "toast" : ""}`} role={tone === "danger" ? "alert" : "status"}>
      <Icon name={tone === "success" ? "check" : "info"} />
      <div>{children}</div>
    </div>
  );
}

export function Empty({ title, children }: { title: string; children: ReactNode }) {
  return <div className="panel stack"><h2>{title}</h2>{children}</div>;
}

export function Skeleton({ label }: { label: string }) {
  return <div className="panel stack" role="status">{label}<span className="skeleton" /><span className="skeleton" /></div>;
}

export function LoadMore({ busy, onClick }: { busy: boolean; onClick: () => void }) {
  return <Button variant="secondary" busy={busy} onClick={onClick}>{busy ? "Loading…" : "Load more"}</Button>;
}
