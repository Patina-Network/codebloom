package org.patinanetwork.codebloom.scheduled.discord;

import java.awt.Color;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClub;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;
import org.patinanetwork.codebloom.common.db.repos.discord.club.DiscordClubRepository;
import org.patinanetwork.codebloom.common.db.repos.discord.outbox.DiscordOutboxRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserRepository;
import org.patinanetwork.codebloom.common.time.StandardizedOffsetDateTime;
import org.patinanetwork.codebloom.jda.client.JDAClient;
import org.patinanetwork.codebloom.jda.client.options.EmbeddedDirectMessageOptions;
import org.patinanetwork.codebloom.jda.client.options.EmbeddedImagesMessageOptions;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@Profile("!ci | thread")
public class DiscordOutboxWorker {
    private final DiscordOutboxRepository discordOutboxRepository;
    private final DiscordClubRepository discordClubRepository;
    private final UserRepository userRepository;
    private final JDAClient jdaClient;

    private static final int MAX_ATTEMPTS = 3;
    private static final int BATCH_SIZE = 10;

    public DiscordOutboxWorker(
            final DiscordOutboxRepository discordOutboxRepository,
            final DiscordClubRepository discordClubRepository,
            final UserRepository userRepository,
            final JDAClient jdaClient) {
        this.discordOutboxRepository = discordOutboxRepository;
        this.discordClubRepository = discordClubRepository;
        this.userRepository = userRepository;
        this.jdaClient = jdaClient;
    }

    private CompletableFuture<String> send(final DiscordOutbox message) {
        if (message.getClubId().isPresent()) {
            var metadata = discordClubRepository
                    .getDiscordClubById(message.getClubId().get())
                    .filter(club -> club.getDeletedAt().isEmpty())
                    .flatMap(DiscordClub::getDiscordClubMetadata)
                    .orElseThrow(() -> new IllegalStateException("Active club or its metadata is missing"));
            long guildId = metadata.getGuildId()
                    .map(Long::parseLong)
                    .orElseThrow(() -> new IllegalStateException("Club guild is missing"));
            long channelId = metadata.getLeaderboardChannelId()
                    .map(Long::parseLong)
                    .orElseThrow(() -> new IllegalStateException("Club channel is missing"));

            log.info("Sending DiscordOutbox message to club: {}", guildId);
            return jdaClient.sendEmbedWithImages(EmbeddedImagesMessageOptions.builder()
                    .guildId(guildId)
                    .channelId(channelId)
                    .description(message.getDescription())
                    .title(message.getTitle())
                    .footerText(message.getFooterText().orElse(null))
                    .footerIcon(message.getFooterIcon().orElse(null))
                    .color(new Color(message.getColor()))
                    .nonce(Optional.of(nonce(message)))
                    .build());
        } else if (message.getUserId().isPresent()) {
            var discordId = userRepository
                    .getUserById(message.getUserId().get())
                    .orElseThrow(() -> new IllegalStateException("Active user is missing"))
                    .getDiscordId();
            log.info("Sending DiscordOutbox message to user: {}", discordId);
            return jdaClient.sendDirectMessageEmbed(
                    discordId,
                    EmbeddedDirectMessageOptions.builder()
                            .description(message.getDescription())
                            .title(message.getTitle())
                            .footerText(message.getFooterText().orElse(null))
                            .footerIcon(message.getFooterIcon().orElse(null))
                            .color(new Color(message.getColor()))
                            .nonce(Optional.of(nonce(message)))
                            .build());
        } else {
            throw new IllegalStateException("DiscordOutbox message has neither clubId nor userId");
        }
    }

    /**
     * Stable per outbox row, so every retry of a row sends the same nonce and Discord drops the repeat. Discord only
     * remembers a nonce for a few minutes, so this does not cover a retry sent after that.
     */
    static String nonce(final DiscordOutbox message) {
        // Discord caps nonces at 25 chars; an unsigned long is at most 20.
        return Long.toUnsignedString(UUID.fromString(message.getId()).getMostSignificantBits());
    }

    @Scheduled(initialDelay = 0, fixedDelay = 1000 * 60)
    public void sendDiscordOutboxMessages() {
        log.debug("DiscordOutbox triggered.");
        try {
            discordOutboxRepository.recoverStale(
                    StandardizedOffsetDateTime.now().minusMinutes(15), MAX_ATTEMPTS);
            // Claim one message at a time, right before sending it. Claiming charges an attempt,
            // so an early exit must never leave other claimed but unsent messages behind.
            for (int i = 0; i < BATCH_SIZE && !Thread.currentThread().isInterrupted(); i++) {
                var claimed = discordOutboxRepository.claimBatch(1);
                if (claimed.isEmpty()) {
                    log.debug("No messages to send in DiscordOutbox.");
                    return;
                }
                processMessage(claimed.get(0));
            }
        } catch (Exception e) {
            log.error("DiscordOutbox failed", e);
        }
    }

    private void processMessage(final DiscordOutbox message) {
        String discordMessageId;
        try {
            discordMessageId = send(message).get(1, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        } catch (Exception e) {
            log.error("Failed to send DiscordOutbox message {}", message.getId(), e);
            String error = e.toString();
            // recoverStale only limits attempts for messages stuck in SENDING, such as after a crash.
            // A failed send is handled here, so it needs its own check or it would be retried forever.
            if (message.getAttempts() >= MAX_ATTEMPTS) {
                discordOutboxRepository.markFailed(message.getId(), message.getAttempts(), error);
            } else {
                discordOutboxRepository.markForRetry(
                        message.getId(),
                        message.getAttempts(),
                        error,
                        StandardizedOffsetDateTime.now().plusMinutes(5));
            }
            return;
        }
        if (!discordOutboxRepository.markSent(message.getId(), message.getAttempts(), discordMessageId)) {
            log.warn("DiscordOutbox message {} was sent but its claim was lost", message.getId());
        }
    }
}
