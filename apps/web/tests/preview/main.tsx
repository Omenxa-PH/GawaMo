import { createRoot } from "react-dom/client";
import { Shell } from "../../src/components/layout/shell";
import { Booking, Explore, Login, Messages, Professional, Quotes, Search, States } from "./customer";
import { Calendar, Queue, Review } from "./operations";
import "../../app/globals.css";
import "./preview.css";

const screens = {
  "/": <Explore />,
  "/services": <Search />,
  "/professionals/sample": <Professional />,
  "/login": <Login />,
  "/book/sample": <Booking conflict={location.search.includes("conflict")} />,
  "/requests/sample": <Quotes />,
  "/messages/sample": <Messages />,
  "/provider/requests": <Queue />,
  "/provider/calendar": <Calendar />,
  "/admin/verifications": <Queue admin />,
  "/admin/verifications/A": <Review />,
  "/admin/verifications/B": <Review />,
  "/admin/verifications/C": <Review />,
  "/states": <States />,
};

function Preview() {
  const path = location.pathname;
  const screen = Object.hasOwn(screens, path) ? screens[path as keyof typeof screens] : <h1>Unknown preview</h1>;
  const admin = path.startsWith("/admin/");
  const provider = path.startsWith("/provider/");
  return (
    <>
      <div className="preview" role="region" aria-label="Design preview">
        <div className="wrap row">
          <strong>Design preview · Sample data</strong>
          <a href={admin ? "/" : provider ? "/admin/verifications" : "/provider/requests"}>
            {admin ? "Customer" : provider ? "Admin" : "Provider"} view
          </a>
        </div>
      </div>
      <Shell workspace={admin ? "Admin" : provider ? "Provider" : undefined}
        area="Cabuyao, Laguna" active={admin ? "/admin/verifications" : path}
        links={admin ? [
          { label: "Verifications", href: "/admin/verifications", icon: "list" },
        ] : provider ? [
          { label: "Requests", href: "/provider/requests", icon: "list" },
          { label: "Calendar", href: "/provider/calendar", icon: "calendar" },
        ] : [
          { label: "Explore", href: "/", icon: "search" },
          { label: "Requests", href: "/requests/sample", icon: "list" },
          { label: "Messages", href: "/messages/sample", icon: "chat" },
          { label: "Log in", href: "/login", icon: "user" },
        ]}>
        {screen}
      </Shell>
    </>
  );
}

createRoot(document.getElementById("root")!).render(<Preview />);
