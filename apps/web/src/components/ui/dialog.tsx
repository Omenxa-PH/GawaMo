"use client";

import { useId, useRef, type ReactNode } from "react";
import { Button } from "./controls";
import { Icon } from "./icon";

type DialogProps = {
  trigger: ReactNode;
  title: string;
  children: ReactNode;
  drawer?: boolean;
  confirm?: { label: string; action: () => void };
};

export function Dialog({ title, trigger, drawer, children, confirm }: DialogProps) {
  const ref = useRef<HTMLDialogElement>(null);
  const heading = useId();
  return (
    <>
      <Button variant="secondary" aria-haspopup="dialog" onClick={() => ref.current?.showModal()}>
        {trigger}
      </Button>
      <dialog ref={ref} className={drawer ? "drawer" : ""} aria-labelledby={heading}>
        <div className="stack">
          <div className="row">
            <h2 id={heading}>{title}</h2>
            <button type="button" className="close" aria-label="Close" onClick={() => ref.current?.close()}>
              <Icon name="close" />
            </button>
          </div>
          {children}
          {confirm && <div className="row">
            <Button variant="secondary" onClick={() => ref.current?.close()}>Cancel</Button>
            <Button onClick={() => { ref.current?.close(); confirm.action(); }}>{confirm.label}</Button>
          </div>}
        </div>
      </dialog>
    </>
  );
}
