package org.patinanetwork.codebloom.common.db.models.discord;

import java.time.OffsetDateTime;
import java.util.Optional;
import lombok.*;
import org.patinanetwork.codebloom.common.time.StandardizedOffsetDateTime;

@Getter
@Setter
@Builder
@ToString
@EqualsAndHashCode
public class DiscordOutbox {
    private String id;
    private String idempotencyKey;

    @Builder.Default
    private Optional<String> clubId = Optional.empty();

    @Builder.Default
    private Optional<String> userId = Optional.empty();

    private String title;
    private String description;

    @Builder.Default
    private Optional<String> footerText = Optional.empty();

    @Builder.Default
    private Optional<String> footerIcon = Optional.empty();

    private int color;

    @Builder.Default
    private DiscordOutboxStatus status = DiscordOutboxStatus.PENDING;

    private int attempts;

    @Builder.Default
    private OffsetDateTime nextAttemptAt = StandardizedOffsetDateTime.now();

    @Builder.Default
    private Optional<OffsetDateTime> claimedAt = Optional.empty();

    @Builder.Default
    private Optional<OffsetDateTime> sentAt = Optional.empty();

    @Builder.Default
    private Optional<String> discordMessageId = Optional.empty();

    @Builder.Default
    private Optional<String> lastError = Optional.empty();

    private OffsetDateTime createdAt;
}
