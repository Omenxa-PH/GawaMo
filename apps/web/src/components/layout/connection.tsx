"use client";

import { useSyncExternalStore } from "react";
import { Feedback } from "../ui/controls";

function subscribe(notify: () => void) {
  window.addEventListener("offline", notify);
  window.addEventListener("online", notify);
  return () => {
    window.removeEventListener("offline", notify);
    window.removeEventListener("online", notify);
  };
}

export function ConnectionStatus() {
  const online = useSyncExternalStore(subscribe, () => window.navigator.onLine, () => true);
  return online ? null : <Feedback tone="warning">You are offline. Reconnect before submitting changes.</Feedback>;
}