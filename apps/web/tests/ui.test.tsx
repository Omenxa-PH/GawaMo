import { renderToStaticMarkup as render } from "react-dom/server";
import { expect, test } from "vitest";
import { Button, Feedback, Field } from "../src/components/ui/controls";
import { ManilaTime, SlotList, php } from "../src/components/ui/service";

test("field descriptions include both hint and error", () => {
  const output = render(<Field label="Notes" as="textarea" id="notes" hint="Optional" error="Too long" />);
  expect(output).toContain('for="notes"');
  expect(output).toContain('aria-invalid="true"');
  expect(output).toContain('aria-describedby="notes-hint notes-error"');
  expect(output).toContain('id="notes-error" role="alert"');
  expect(output).not.toContain(' as=');
});

test("pending controls prevent clicks and feedback has a live region", () => {
  expect(render(<Button busy>Checking</Button>)).toContain("disabled");
  expect(render(<Feedback>Loading</Feedback>)).toContain('role="status"');
  expect(render(<Feedback tone="danger">Retry</Feedback>)).toContain('role="alert"');
});

test("formats integer centavos and Manila time independently of the host", () => {
  expect(php(105025)).toBe("₱1,050.25");
  expect(() => php(1.2)).toThrow(RangeError);
  expect(render(<ManilaTime instant="2027-02-02T01:00:00Z" />)).toMatch(/9:00\sAM/i);
});

test("empty slots give a recovery instruction without a false choice", () => {
  const html = render(<SlotList instants={[]} name="time" value="" onChange={() => {}} />);
  expect(html).toContain("Choose another date");
  expect(html).not.toContain("<input");
});
