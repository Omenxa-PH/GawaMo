"use client";

import { Masthead } from "../src/components/layout/brand";
import { Button } from "../src/components/ui/controls";

export default function PageError({ reset }: { reset: () => void }) {
  return (
    <>
      <Masthead />
      <main className="wrap recovery" id="content" tabIndex={-1}>
        <h1>We couldn’t load this page</h1>
        <p role="alert">Check your connection and try again.</p>
        <Button onClick={reset}>Try again</Button>
      </main>
    </>
  );
}
