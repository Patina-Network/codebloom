import { $ } from "bun";

import type { Environment } from "@/types";

export async function shouldSkipDbStep(environment: Environment, sha: string): Promise<boolean> {
  if (environment !== "staging") {
    return false;
  }

  await $`git fetch origin main:main`;
  const changedDbFiles = await $`git diff --name-only main...${sha} -- :/db/`.text();
  if (changedDbFiles.trim()) {
    return false;
  }

  console.log("in staging, skipping db migration.");
  return true;
}
