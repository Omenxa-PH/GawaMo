"use client";

import { PrivacyQueue, PrivacyReview } from "./privacy";
import { useEffect, type ReactNode } from "react";
import { usePathname } from "next/navigation";
import { Shell } from "../../components/layout/shell";
import { Button, Feedback, Field } from "../../components/ui/controls";
import { get, Problem, write, type Role, type Schema } from "../../lib/api";
import { fields, Panel, SignOut, useAction, useLoad, value } from "./common";
import { Account, Addresses } from "./account";
import { Application, Profile, ProviderHome } from "./provider";
import { CategoryManager, OfferingManager } from "../catalog/management";
import { AdminHome, AuditSearch, ProviderQueue, Reviews } from "./admin";

import { BookingDetail, BookingList, BookService } from "../booking/bookings";
import { JobDetail, JobList, NewRequest, ProviderQueue as JobQueue } from "../booking/requests";
import { Calendar } from "../booking/calendar";
import { ConversationList, ConversationThread, NotificationList } from "../messaging/communication";
import { DisputeDetail, DisputeQueue } from "../trust/disputes";
import { ReviewQueue } from "../trust/reviews";

type Destination = Parameters<typeof Shell>[0]["links"][number];

export function linksFor(roles: Role[]) {
  const links: Destination[] = [];
  if (roles.includes("CUSTOMER")) {
    links.push({ label: "Bookings", href: "/bookings", icon: "calendar" },
      { label: "Requests", href: "/requests", icon: "list" },
      { label: "Messages", href: "/messages", icon: "chat" },
      { label: "Account", href: "/account", icon: "user" },
      { label: "Addresses", href: "/account/addresses", icon: "pin", secondary: true },
      { label: "Notifications", href: "/notifications", icon: "info", secondary: true });
    if (roles.includes("PROVIDER")) links.push({ label: "Provider", href: "/provider", icon: "user", secondary: true });
    else links.push({ label: "Apply", href: "/provider/apply", icon: "plus", secondary: true });
  }
  if (roles.includes("ADMIN_VERIFIER")) links.push({ label: "Verification", href: "/admin/verifications", icon: "check", secondary: true });
  if (roles.includes("ADMIN_AUDITOR")) links.push({ label: "Audit log", href: "/admin/audit", icon: "clock", secondary: true });
  if (roles.includes("ADMIN_PRIVACY")) links.push({ label: "Privacy requests", href: "/admin/privacy-requests", icon: "list", secondary: true });
  if (roles.includes("ADMIN_OPS")) links.push({ label: "Providers", href: "/admin/providers", icon: "user", secondary: true },
    { label: "Categories", href: "/admin/categories", icon: "list", secondary: true });
  if (roles.includes("ADMIN_SUPPORT")) links.push({ label: "Disputes", href: "/admin/disputes", icon: "info", secondary: true },
    { label: "Reviews", href: "/admin/reviews", icon: "chat", secondary: true });
  return links;
}

function Mfa() {
  const action = useAction();
  return <Panel>
    <h1>Verify your sign-in</h1>
    <p>Open your authenticator app and enter the current code.</p>
    <form method="post" className="stack" onSubmit={event => {
      const code = value(fields(event), "code");
      void action.run(async () => {
        const challenge = await write("post", "/auth/admin-mfa/challenge", undefined);
        await write("post", "/auth/admin-mfa/verify", { ...challenge, code });
        location.reload();
      });
    }}>
      <Field id="code" label="Six-digit code" name="code" inputMode="numeric" pattern="[0-9]{6}"
        autoComplete="one-time-code" maxLength={6} required />
      {action.error instanceof Problem && action.error.status === 403 ?
        <Feedback tone="danger">We couldn’t verify this code. Wait for a new one and try again.</Feedback> : action.feedback}
      <Button type="submit" busy={action.busy}>Verify sign-in</Button>
    </form>
    <SignOut />
  </Panel>;
}

function content(path: string, actor: Schema["Actor"], id?: string): ReactNode {
  if (id && path.startsWith("/admin/disputes/")) return <DisputeDetail id={id} />;
  if (id && path.startsWith("/messages/")) return <ConversationThread key={id} id={id} actor={actor} />;
  if (id && path.startsWith("/book/")) return <BookService id={id} />;
  if (id && path.includes("/bookings/")) return <BookingDetail id={id} provider={path.startsWith("/provider/")} />;
  if (id && path.includes("/requests/")) return <JobDetail id={id} provider={path.startsWith("/provider/")} />;
  switch (path) {
    case "/bookings": return <BookingList />;
    case "/requests": return <JobList />;
    case "/requests/new": return <NewRequest />;
    case "/messages": return <ConversationList />;
    case "/notifications": return <NotificationList />;
    case "/provider/bookings": return <BookingList provider />;
    case "/provider/calendar": return <Calendar />;
    case "/provider/requests": return <JobQueue />;
    case "/account": return <Account actor={actor} />;
    case "/account/addresses": return <Addresses />;
    case "/provider": return <ProviderHome />;
    case "/provider/offerings": return <OfferingManager />;
    case "/provider/profile": return <Profile />;
    case "/provider/apply": return actor.roles.includes("PROVIDER") ? <Application /> : <Profile create />;
    case "/admin/audit": return <AuditSearch />;
    case "/admin/categories": return <CategoryManager />;
    case "/admin/disputes": return <DisputeQueue />;
    case "/admin/privacy-requests": return <PrivacyQueue />;
    case "/admin/reviews": return <ReviewQueue />;
    case "/admin": return <AdminHome actor={actor} />;
    default:
      if (path.startsWith("/admin/privacy-requests/") && id) return <PrivacyReview id={id} />;
      return path.startsWith("/admin/verifications") ? <Reviews id={id} /> : <ProviderQueue id={id} />;
  }
}

export function Workspace({ id }: { id?: string }) {
  const path = usePathname();
  const staff = path.startsWith("/admin");
  const provider = path.startsWith("/provider");
  const session = useLoad(async signal => {
    const actor = await get("/me", { signal });
    if (!actor.emailVerified) return { actor, unverified: true };
    const role: Role = path.startsWith("/admin/verifications") ? "ADMIN_VERIFIER" :
      (path === "/admin/audit" || (path === "/admin" && actor.roles.includes("ADMIN_AUDITOR"))) ? "ADMIN_AUDITOR" :
      (path.startsWith("/admin/providers") || path === "/admin/categories") ? "ADMIN_OPS" :
      (path.startsWith("/admin/disputes") || path === "/admin/reviews") ? "ADMIN_SUPPORT" :
      (path.startsWith("/admin/privacy-requests") || (path === "/admin" && actor.roles.includes("ADMIN_PRIVACY"))) ? "ADMIN_PRIVACY" :
      staff ? actor.roles.includes("ADMIN_VERIFIER") ? "ADMIN_VERIFIER" : actor.roles.includes("ADMIN_OPS") ? "ADMIN_OPS" : "ADMIN_SUPPORT" :
      provider && path !== "/provider/apply" ? "PROVIDER" : "CUSTOMER";
    if (!actor.roles.includes(role)) return { actor, denied: true };
    if (staff) {
      try {
        const queue = role === "ADMIN_AUDITOR" ? "/admin/audit" : role === "ADMIN_PRIVACY" ? "/admin/privacy-requests" : role === "ADMIN_VERIFIER" ? "/admin/verifications" : role === "ADMIN_SUPPORT" ?
          path === "/admin/reviews" ? "/admin/reviews" : "/admin/disputes" : "/admin/providers";
        await get(queue, { signal, query: { limit: "1" } });
      } catch (error) {
        if (error instanceof Problem && error.status === 403) return { actor, mfa: true };
        throw error;
      }
    }
    return { actor };
  }, path);

  useEffect(() => {
    const restore = (event: PageTransitionEvent) => { if (event.persisted) location.reload(); };
    window.addEventListener("pageshow", restore);
    return () => window.removeEventListener("pageshow", restore);
  }, []);

  if (!session.data) return <Panel>{session.fallback}</Panel>;
  const { actor, denied, unverified, mfa } = session.data;
  if (unverified) return <Panel><h1>Verify your email</h1>
    <p>Open the verification link in the local test mailbox. This preview does not send email to your regular inbox.</p>
    <a href="/verify-email">Request a new link</a><SignOut /></Panel>;
  if (denied) return <Panel><h1>Access unavailable</h1><p>This page isn’t available to your account.</p>
    <a href={actor.roles.includes("CUSTOMER") ? "/account" : "/"}>Go back</a><SignOut /></Panel>;
  if (mfa) return <Mfa />;
  const links = linksFor(actor.roles);
  if (provider && actor.roles.includes("PROVIDER")) links.push(
    { label: "Job queue", href: "/provider/requests", icon: "list" },
    { label: "Schedule", href: "/provider/calendar", icon: "calendar" },
    { label: "Provider bookings", href: "/provider/bookings", icon: "clock" },
    { label: "Offerings", href: "/provider/offerings", icon: "list" },
    { label: "Profile", href: "/provider/profile", icon: "user" },
    { label: "Application", href: "/provider/apply", icon: "check" });
  if (staff) links.unshift({ label: "Overview", href: "/admin", icon: "list" });
  const workspace = staff ? "Administration" : provider ? "Provider" : undefined;
  const prefix = staff ? "/admin" : provider ? "/provider" : "";
  const destinations = links.filter(link => link.href.startsWith(prefix));
  if (provider) destinations.push(...links.filter(link => link.href === "/messages" || link.href === "/notifications"));
  return <Shell workspace={workspace} active={path.startsWith("/book/") ? "/bookings" : path}
    links={destinations} related={links.filter(link => !destinations.includes(link))}>
    <div className="workspace stack">
      {content(path, actor, id)}
      <SignOut />
    </div>
  </Shell>;
}
