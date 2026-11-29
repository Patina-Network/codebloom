CREATE TYPE "DiscordOutboxStatus" AS ENUM ('PENDING', 'SENDING', 'SENT', 'FAILED');

CREATE TABLE "DiscordOutbox" (
    id UUID PRIMARY KEY,
    "idempotencyKey" TEXT NOT NULL UNIQUE,
    "clubId" UUID REFERENCES "DiscordClub"(id) ON DELETE CASCADE ON UPDATE CASCADE,
    "userId" UUID REFERENCES "User"(id) ON DELETE CASCADE ON UPDATE CASCADE,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    "footerText" TEXT,
    "footerIcon" TEXT,
    color INTEGER NOT NULL,
    status "DiscordOutboxStatus" NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    "nextAttemptAt" TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    "claimedAt" TIMESTAMP WITH TIME ZONE,
    "sentAt" TIMESTAMP WITH TIME ZONE,
    "discordMessageId" TEXT,
    "lastError" TEXT,
    "createdAt" TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT "DiscordOutbox_one_target" CHECK (num_nonnulls("clubId", "userId") = 1)
);

CREATE INDEX "DiscordOutbox_pending_idx"
    ON "DiscordOutbox" ("nextAttemptAt") WHERE status = 'PENDING';