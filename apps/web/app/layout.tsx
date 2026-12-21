import type { Metadata } from "next";
import type { ReactNode } from "react";
import { ConnectionStatus } from "../src/components/layout/connection";
import "./globals.css";

export const metadata: Metadata = {
  title: "GawaMo | Home services in Cabuyao",
  icons: { icon: "/mark.svg" },
  robots: { index: false, follow: false },
};

export default function Layout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body><ConnectionStatus />{children}</body>
    </html>
  );
}
