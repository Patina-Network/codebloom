package org.patinanetwork.codebloom.scheduled.discord;

import java.awt.Color;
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
                            .build());
        } else {
            throw new IllegalStateException("DiscordOutbox message has neither clubId nor userId");
        }
    }

    @Scheduled(initialDelay = 0, fixedDelay = 1000 * 60)
    public void sendDiscordOutboxMessages() {
        log.debug("DiscordOutbox triggered.");
        try {
            discordOutboxRepository.recoverStale(
                    StandardizedOffsetDateTime.now().minusMinutes(15), MAX_ATTEMPTS);
            var batch = discordOutboxRepository.claimBatch(10);

            if (batch.isEmpty()) {
                log.debug("No messages to send in DiscordOutbox.");
                return;
            }

            for (var message : batch) {
                String discordMessageId;
                try {
                    discordMessageId = send(message).get(30, TimeUnit.SECONDS);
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
                    continue;
                }
                if (!discordOutboxRepository.markSent(message.getId(), message.getAttempts(), discordMessageId)) {
                    log.warn("DiscordOutbox message {} was sent but its claim was lost", message.getId());
                }
            }
        } catch (Exception e) {
            log.error("DiscordOutbox failed", e);
        }
    }
}
