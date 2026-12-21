import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import test from "node:test";
import openapiTS, { astToString } from "openapi-typescript";

test("the contract can add an operation without publishing a test route", async () => {
  const source = JSON.parse(execFileSync("redocly", ["bundle", "openapi.yaml", "--ext", "json"], {
    encoding: "utf8",
  }));
  for (const path of Object.keys(source.paths)) {
    assert.doesNotMatch(path, /^\/(actuator|health|typegen-fixture)(\/|$)/);
  }
  source.paths["/typegen-fixture"] = {
    get: {
      operationId: "inspectFixture",
      responses: {
        200: {
          description: "Test fixture",
          content: {
            "application/json": {
              schema: {
                type: "object",
                required: ["count"],
                properties: { count: { type: "integer" } },
              },
            },
          },
        },
      },
    },
  };
  const generated = astToString(await openapiTS(source));
  assert.match(generated, /"\/typegen-fixture"/);
  assert.match(generated, /count: number/);
  assert.match(generated, /inspectFixture/);
});
