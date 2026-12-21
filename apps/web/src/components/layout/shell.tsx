import type { ReactNode } from "react";
import { Area, Masthead } from "./brand";
import { Dialog } from "../ui/dialog";
import { Icon, type IconName } from "../ui/icon";

type Destination = { label: string; icon: IconName; href: string };

export function Shell({ children, workspace, links, active, area }: {
  children: ReactNode; workspace?: string; links: Destination[]; active: string; area?: string;
}) {
  const navigation = (
    <nav aria-label={workspace ?? "Customer"}>
      {links.map(({ href, label, icon }) => (
        <a key={href} href={href} aria-current={active === href ? "page" : undefined}>
          <Icon name={icon} />{label}
        </a>
      ))}
    </nav>
  );
  return (
    <div className={workspace ? "operations" : "customer"}>
      <Masthead>
        {workspace ? <>
          <strong>{workspace}</strong>
          <div className="compact"><Dialog drawer title={workspace} trigger={<><Icon name="menu" /> Menu</>}>
            {navigation}
          </Dialog></div>
        </> : <>
          {area && <Area>{area}</Area>}
          <div className="wide">{navigation}</div>
        </>}
      </Masthead>
      {!workspace && <div className="compact">{navigation}</div>}
      <div className="wrap frame">
        {workspace && <div className="wide">{navigation}</div>}
        <main id="content" tabIndex={-1} className="stack">{children}</main>
      </div>
    </div>
  );
}
