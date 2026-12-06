import { describe, expect, test } from "bun:test";

import { touchesDb } from "@/utils/db-changes";

describe("touchesDb", () => {
  test("true when a file under db/ changed", () => {
    expect(touchesDb("js/src/app.tsx\ndb/migration/V0001__init.sql\n")).toBe(true);
  });

  test("true when the db/ file is the only or last line without a trailing newline", () => {
    expect(touchesDb("db/migration/V0001__init.sql")).toBe(true);
    expect(touchesDb("README.md\ndb/migration/V0001__init.sql")).toBe(true);
  });

  test("false when no file under db/ changed", () => {
    expect(touchesDb("js/src/app.tsx\nsrc/main/java/App.java\n")).toBe(false);
  });

  test("false for empty diff output", () => {
    expect(touchesDb("")).toBe(false);
    expect(touchesDb("\n")).toBe(false);
  });

  test("false for a nested db/ directory", () => {
    expect(touchesDb("js/db/schema.ts\nsrc/main/resources/db/seed.sql\n")).toBe(false);
  });

  test("false for top-level names that merely start with db", () => {
    expect(touchesDb("db-backup/dump.sql\ndbconfig.yml\n")).toBe(false);
  });
});
