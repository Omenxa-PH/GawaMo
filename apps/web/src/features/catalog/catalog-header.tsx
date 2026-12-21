"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Masthead } from "../../components/layout/brand";
import { Dialog } from "../../components/ui/dialog";
import { Icon } from "../../components/ui/icon";
import { get } from "../../lib/api";

export function CatalogHeader() {
  const [account, setAccount] = useState<{ href: string; provider: boolean }>();
  useEffect(() => {
    const controller = new AbortController();
    get("/me", { signal: controller.signal }).then(actor => {
      const staff = actor.roles.some(role => role.startsWith("ADMIN_"));
      setAccount({ href: !actor.emailVerified ? "/verify-email" : staff ? "/admin" : "/account",
        provider: actor.roles.includes("PROVIDER") });
    }).catch(() => setAccount(undefined));
    return () => controller.abort();
  }, []);

  const links = <nav aria-label="Public navigation">
    <Link prefetch={false} href="/services">Find services</Link>
    <Link prefetch={false} href="/bookings">Bookings</Link>
    {account?.provider ? <Link prefetch={false} href="/provider">Provider</Link> :
      <Link prefetch={false} href="/provider/apply">Offer services</Link>}
  </nav>;
  return <Masthead>
    <div className="public-wide">{links}</div>
    <div className="public-actions">
      {account ? <Link prefetch={false} href={account.href} className="account-link"><Icon name="user" />Account</Link> : <>
        <Link prefetch={false} href="/login">Log in</Link>
        <Link prefetch={false} href="/register" className="button public-wide">Sign up</Link>
      </>}
      <div className="public-menu"><Dialog drawer trigger={<><Icon name="menu" />Menu</>} title="Menu">
        {links}{!account && <Link prefetch={false} href="/register" className="button">Sign up</Link>}
      </Dialog></div>
    </div>
  </Masthead>;
}