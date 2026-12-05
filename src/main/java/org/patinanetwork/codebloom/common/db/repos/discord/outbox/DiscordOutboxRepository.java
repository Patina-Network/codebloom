package org.patinanetwork.codebloom.common.db.repos.discord.outbox;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;

public interface DiscordOutboxRepository {
    /** @return false if the idempotency key already exists. */
    boolean createDiscordOutbox(DiscordOutbox message);

    Optional<DiscordOutbox> findDiscordOutboxById(String id);

    boolean deleteDiscordOutboxById(String id);

    List<DiscordOutbox> claimBatch(int limit);

    boolean markSent(String id, int attempts, String discordMessageId);

    boolean markForRetry(String id, int attempts, String error, OffsetDateTime nextAttemptAt);

    boolean markFailed(String id, int attempts, String error);

    int recoverStale(OffsetDateTime cutoff, int maxAttempts);

    int createAll(List<DiscordOutbox> messages);
}
