package org.patinanetwork.codebloom.common.db.repos.discord.outbox;

import java.util.Optional;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;

public interface DiscordOutboxRepository {
    /** @return false if the idempotency key already exists. */
    boolean createDiscordOutbox(DiscordOutbox message);

    Optional<DiscordOutbox> findDiscordOutboxById(String id);

    boolean deleteDiscordOutboxById(String id);
}
