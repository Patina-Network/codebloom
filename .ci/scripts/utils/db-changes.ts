import { $ } from "bun";

export function touchesDb(diffOutput: string): boolean {
  return diffOutput.split("\n").some((file) => file.startsWith("db/"));
}

export async function hasDbChanges(sha: string | undefined): Promise<boolean> {
  await $`git fetch origin main:main`;
  return touchesDb(await $`git diff --name-only main...${sha}`.text());
}
