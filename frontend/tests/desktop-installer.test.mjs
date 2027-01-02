import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";

const tauriConfig = JSON.parse(
  readFileSync(
    new URL("../../desktop/src-tauri/tauri.conf.json", import.meta.url),
    "utf8",
  ),
);

test("Windows installer does not gate installation or attach data cleanup hooks", () => {
  assert.equal(tauriConfig.bundle.windows.nsis.installerHooks, undefined);
  assert.match(
    readFileSync(
      new URL("../../docs/infrastructure/README.md", import.meta.url),
      "utf8",
    ),
    /does not check whether Financial System is running/,
  );
});
