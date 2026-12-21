import Link from "next/link";
import { Masthead } from "../src/components/layout/brand";

export default function NotFound() {
  return (
    <>
      <Masthead />
      <main className="wrap recovery" id="content" tabIndex={-1}>
        <h1>Page not found</h1>
        <p>Check the link or go back to the home page.</p>
        <Link className="button" href="/">GawaMo home</Link>
      </main>
    </>
  );
}
