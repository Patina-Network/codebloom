ALTER TABLE "UserMetrics" ADD COLUMN IF NOT EXISTS "metricDate" DATE NULL;

CREATE UNIQUE INDEX IF NOT EXISTS "UserMetrics_userId_metricDate_idx"
    ON "UserMetrics" ("userId", "metricDate")
    WHERE "metricDate" IS NOT NULL AND "deletedAt" IS NULL;

CREATE INDEX IF NOT EXISTS "Question_userId_submittedAt_idx" ON "Question" ("userId", "submittedAt");