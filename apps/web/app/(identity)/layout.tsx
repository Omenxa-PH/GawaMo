import type { ReactNode } from "react";
import "../../src/styles/identity.css";

export const dynamic = "force-dynamic";
export const metadata = { robots: { index: false, follow: false }, referrer: "no-referrer" };

export default function IdentityLayout({ children }: { children: ReactNode }) {
  return children;
}
