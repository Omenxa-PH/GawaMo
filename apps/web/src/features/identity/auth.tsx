"use client";

import { useEffect, useRef, useState, type FormEvent } from "react";
import { Button, Feedback, Field } from "../../components/ui/controls";
import { Problem, write } from "../../lib/api";
import { bookingDestination, fields, Panel, useAction, value } from "./common";

const titles = {
  login: "Log in", register: "Create an account", "forgot-password": "Forgot your password?",
  "verify-email": "Verify your email", "reset-password": "Choose a new password",
};
type Screen = keyof typeof titles;

export function Auth({ screen }: { screen: Screen }) {
  const action = useAction();
  const [emailError, setEmailError] = useState("");
  const [passwordVisible, setPasswordVisible] = useState(false);
  const [done, setDone] = useState(false);
  const token = useRef("");
  const [hasToken, setHasToken] = useState(false);
  useEffect(() => {
    const raw = new URLSearchParams(location.hash.slice(1)).get("token");
    if (raw) {
      token.current = raw;
      history.replaceState(history.state, "", location.pathname);
      setHasToken(true);
    }
  }, []);
  const login = screen === "login";
  const register = screen === "register";
  const verify = screen === "verify-email";
  const reset = screen === "reset-password";
  const needsEmail = !(reset || (verify && hasToken));
  function submit(event: FormEvent<HTMLFormElement>) {
    const data = fields(event);
    setPasswordVisible(false);
    const email = value(data, "email");
    const password = value(data, "password");
    void action.run(async () => {
      if (login) {
        const actor = await write("post", "/auth/login", { email, password });
        const destination = bookingDestination(new URLSearchParams(location.search).get("next"));
        location.replace(!actor.emailVerified ? "/verify-email" :
          actor.roles.some(r => r.startsWith("ADMIN_")) ? "/admin" : destination ?? "/account");
        return;
      }
      if (register) {
        await write("post", "/auth/register", { email, password, displayName: value(data, "name"),
          termsVersion: "local-v1", privacyNoticeVersion: "local-v1" });
      } else if (verify && hasToken) {
        await write("post", "/auth/verify-email", { token: token.current });
      } else if (reset) {
        await write("post", "/auth/reset-password", { token: token.current, newPassword: password });
      } else if (verify) await write("post", "/auth/resend-verification", { email });
      else await write("post", "/auth/forgot-password", { email });
      token.current = "";
      setDone(true);
    });
  }

  return <Panel>
    <h1>{titles[screen]}</h1>
    {done ? <Feedback tone="success">{reset ? "Your password was changed. Log in again on each device." :
      verify && hasToken ? "Your email is verified. You can now log in." :
        "If this email is eligible, the link will appear in the local test mailbox. Open the newest .eml file for your address. This preview does not send email to your regular inbox."}</Feedback> :
      reset && !hasToken ? <p>Open the reset link in the local test mailbox to set a new password.</p> :
      <form method="post" className="stack auth-form" onSubmit={submit}>
        {register && <>
          <p>Use a made-up name, a test email and a unique test password. Verification goes to the local test mailbox only.</p>
          <Field label="Name" name="name" id="name" autoComplete="name" required maxLength={80} />
        </>}
        {verify && <p>{hasToken ? "Confirm this email address to activate your account." :
          "Open the verification link in the local test mailbox or enter your address to request a new link."}</p>}
        {needsEmail && <Field label="Email" id="email" name="email" type="email" required maxLength={254}
          autoComplete="username" error={emailError} onInvalid={() => setEmailError("Enter a complete email address.")}
          onInput={() => setEmailError("")} />}
        {(login || register || reset) && <div className="password-field">
          <Field label={reset ? "New password" : "Password"} id="password" name="password"
            type={passwordVisible ? "text" : "password"} required maxLength={256} minLength={login ? 1 : 12}
            hint={login ? undefined : "Use at least 12 characters."} autoComplete={login ? "current-password" : "new-password"} />
          <button type="button" aria-controls="password" aria-label={passwordVisible ? "Hide password" : "Show password"}
            onClick={() => setPasswordVisible(!passwordVisible)}>{passwordVisible ? "Hide" : "Show"}</button>
        </div>}
        {register && <label className="consent"><input type="checkbox" required /> I agree to the local test terms and
          privacy notice (v1). This account is for testing only. GawaMo stores the details I enter locally.
          I will use synthetic data and won’t upload real identity documents.</label>}
        {action.error instanceof Problem && login && action.error.status === 401 ?
          <Feedback tone="danger">We couldn’t log you in. Check your email and password.</Feedback> :
          action.error instanceof Problem && (verify || reset) && action.error.status === 400 ?
            <Feedback tone="danger">This link is invalid or expired. Request a new one.</Feedback> : action.feedback}
        <Button type="submit" busy={action.busy}>{login ? "Log in" : register ? "Create account" :
          verify ? (hasToken ? "Verify email" : "Send a new link") : reset ? "Save new password" : "Send reset link"}</Button>
      </form>}
    <div className="row auth-actions">
      {login ? <><a href="/forgot-password">Forgot password?</a><a href="/register">Create account</a></> :
        <a href="/login">Back to log in</a>}
      {reset && !done && <a href="/forgot-password">Request another link</a>}
      {verify && hasToken && !done && <a href="/verify-email">Request another link</a>}
      {register && done && <a href="/verify-email">Resend verification</a>}
    </div>
  </Panel>;
}
