import type { ReactNode } from "react";
import Link from "next/link";
import { Icon } from "../ui/icon";

export function Brand() {
  return <span className="brand">GawaMo</span>;
}

export function Area({ children }: { children: ReactNode }) {
  return <span className="area"><Icon name="pin" />{children}</span>;
}

export function SkipLink() {
  return <a className="skip" href="#content">Skip to content</a>;
}

export function Masthead({ children }: { children?: ReactNode }) {
  return (
    <header className="masthead">
      <SkipLink />
      <div className="wrap bar"><Link prefetch={false} href="/" className="home-link" aria-label="GawaMo home"><Brand /></Link>{children}</div>
    </header>
  );
}
