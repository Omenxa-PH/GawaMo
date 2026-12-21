import type { ReactNode } from "react";
import { Area, Masthead } from "./brand";
import { Dialog } from "../ui/dialog";
import { Icon, type IconName } from "../ui/icon";

type Destination = { label: string; icon: IconName; href: string; secondary?: boolean };

export function Shell({ children, workspace, links, related = [], active, area }: {
  children: ReactNode; workspace?: string; links: Destination[]; related?: Destination[]; active: string; area?: string;
}) {
  const current = links.filter(link => active === link.href || active.startsWith(`${link.href}/`))
    .sort((first, second) => second.href.length - first.href.length)[0];
  const primary = links.filter(link => !link.secondary);
  const more = links.filter(link => link.secondary);
  const navigation = (destinations: Destination[], name = workspace ?? "Customer") => (
    <nav aria-label={name}>
      {destinations.map(({ href, label, icon }) => (
        <a key={href} href={href} aria-current={active === href ? "page" : current?.href === href ? "location" : undefined}>
          <Icon name={icon} />{label}
        </a>
      ))}
    </nav>
  );
  const workNavigation = <div className="work-navigation">
    {navigation(links)}
    {related.length > 0 && <details>
      <summary><Icon name="user" />Other destinations<Icon name="plus" /></summary>
      {navigation(related, "Other destinations")}
    </details>}
  </div>;
  return (
    <div className={workspace ? "operations" : "customer"}>
      <Masthead>
        {workspace ? <>
          <strong className="workspace-name">{workspace}</strong>
          <div className="compact"><Dialog drawer title={workspace} trigger={<><Icon name="menu" /> Menu</>}>
            {workNavigation}
          </Dialog></div>
        </> : <>
          {area && <Area>{area}</Area>}
          {more.length > 0 && <div className="customer-menu">
            <Dialog drawer title="More options" trigger={<><Icon name="menu" />Menu</>}>
              {navigation(more, "More options")}
            </Dialog>
          </div>}
          <div className="wide">{navigation(links)}</div>
        </>}
      </Masthead>
      {!workspace && <div className="compact">{navigation(primary)}</div>}
      <div className="wrap frame">
        {workspace && <div className="wide">{workNavigation}</div>}
        <main id="content" tabIndex={-1} className="stack">{children}</main>
      </div>
    </div>
  );
}
