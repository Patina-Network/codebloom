import { $ } from "bun";

import type { Environment } from "@/types";

import { hasDbChanges } from "@/utils/db-changes";
import { getEnvVariablesByPrefix } from "@/utils/env";

export async function _migrateDb({
  environment,
  sha,
}: {
  environment: Environment;
  sha?: string;
}): Promise<"success" | "skipped"> {
  if (environment === "staging" && !(await hasDbChanges(sha))) {
    console.log("in staging, skipping db migration.");
    return "skipped";
  }

  const migratorEnv = getEnvVariablesByPrefix("DB_MIGRATIOR_");
  const DATABASE_NAME = environment === "production" ? "codebloom-prod" : "codebloom-stg";

  await $.env({
    ...migratorEnv,
    DATABASE_NAME,
  })`./mvnw -B -ntp flyway:migrate -Dflyway.locations=filesystem:./db/migration`;
  return "success";
}
