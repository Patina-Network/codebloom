package org.patinanetwork.codebloom.scheduled.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClub;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClubMetadata;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;
import org.patinanetwork.codebloom.common.db.models.user.User;
import org.patinanetwork.codebloom.common.db.repos.discord.club.DiscordClubRepository;
import org.patinanetwork.codebloom.common.db.repos.discord.outbox.DiscordOutboxRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserRepository;
import org.patinanetwork.codebloom.jda.client.JDAClient;

public class DiscordOutboxWorkerTest {
    private final DiscordOutboxWorker discordOutboxWorker;
    private final DiscordOutboxRepository discordOutboxRepository = mock(DiscordOutboxRepository.class);
    private final DiscordClubRepository discordClubRepository = mock(DiscordClubRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final JDAClient jdaClient = mock(JDAClient.class);

    public DiscordOutboxWorkerTest() {
        this.discordOutboxWorker =
                new DiscordOutboxWorker(discordOutboxRepository, discordClubRepository, userRepository, jdaClient);
    }

    private DiscordClub newClub() {
        return DiscordClub.builder()
                .id("club-id")
                .discordClubMetadata(Optional.of(DiscordClubMetadata.builder()
                        .guildId(Optional.of("1"))
                        .leaderboardChannelId(Optional.of("2"))
                        .build()))
                .build();
    }

    @Test
    public void testSendDiscordOutboxMessagesSuccess() {
        var club = newClub();
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .clubId(Optional.of("club-id"))
                .attempts(1)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message), List.of());
        when(discordClubRepository.getDiscordClubById("club-id")).thenReturn(Optional.of(club));
        when(jdaClient.sendEmbedWithImages(any())).thenReturn(CompletableFuture.completedFuture("1"));
        when(discordOutboxRepository.markSent("10000000-0000-0000-0000-000000000000", 1, "1"))
                .thenReturn(true);

        discordOutboxWorker.sendDiscordOutboxMessages();
        verify(discordOutboxRepository).markSent("10000000-0000-0000-0000-000000000000", 1, "1");
    }

    @Test
    public void testSendDiscordOutboxMessagesRetry() {
        var club = newClub();
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .attempts(1)
                .clubId(Optional.of("club-id"))
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message), List.of());
        when(discordClubRepository.getDiscordClubById("club-id")).thenReturn(Optional.of(club));
        when(jdaClient.sendEmbedWithImages(any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Failed to send message")));

        discordOutboxWorker.sendDiscordOutboxMessages();
        verify(discordOutboxRepository)
                .markForRetry(
                        eq("10000000-0000-0000-0000-000000000000"), eq(1), contains("Failed to send message"), any());
        verify(discordOutboxRepository, never()).markSent(any(), anyInt(), any());
        verify(discordOutboxRepository, never()).markFailed(any(), anyInt(), any());
    }

    @Test
    public void testSendDiscordOutboxMessagesFailed() {
        var club = newClub();
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .clubId(Optional.of("club-id"))
                .attempts(3)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message), List.of());
        when(discordClubRepository.getDiscordClubById("club-id")).thenReturn(Optional.of(club));
        when(jdaClient.sendEmbedWithImages(any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Failed to send message")));

        discordOutboxWorker.sendDiscordOutboxMessages();
        verify(discordOutboxRepository)
                .markFailed(eq("10000000-0000-0000-0000-000000000000"), eq(3), contains("Failed to send message"));
        verify(discordOutboxRepository, never()).markSent(any(), anyInt(), any());
        verify(discordOutboxRepository, never()).markForRetry(any(), anyInt(), any(), any());
    }

    @Test
    public void testDiscordOutboxMessagesFailedClubLookup() {
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .clubId(Optional.of("club-id"))
                .attempts(1)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message), List.of());
        when(discordClubRepository.getDiscordClubById("club-id")).thenReturn(Optional.empty());

        discordOutboxWorker.sendDiscordOutboxMessages();
        verify(discordOutboxRepository)
                .markForRetry(
                        eq("10000000-0000-0000-0000-000000000000"),
                        eq(1),
                        contains("Active club or its metadata is missing"),
                        any());
        verify(discordOutboxRepository, never()).markSent(any(), anyInt(), any());
        verify(discordOutboxRepository, never()).markFailed(any(), anyInt(), any());
        verify(jdaClient, never()).sendEmbedWithImages(any());
    }

    @Test
    public void testDiscordOutboxMessagesUserLookup() {
        var user = User.builder().id("user-id").discordId("discord-id").build();
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .userId(Optional.of("user-id"))
                .attempts(1)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message), List.of());
        when(userRepository.getUserById("user-id")).thenReturn(Optional.of(user));
        when(jdaClient.sendDirectMessageEmbed(any(), any())).thenReturn(CompletableFuture.completedFuture("1"));

        discordOutboxWorker.sendDiscordOutboxMessages();

        verify(jdaClient).sendDirectMessageEmbed(eq("discord-id"), any());
        verify(discordOutboxRepository).markSent(eq("10000000-0000-0000-0000-000000000000"), eq(1), eq("1"));
    }

    @Test
    public void testDiscordOutboxMessagesOneFailedOneSuccess() {
        var message1 = DiscordOutbox.builder()
                .id("20000000-0000-0000-0000-000000000000")
                .userId(Optional.of("user-id-1"))
                .attempts(1)
                .build();
        var message2 = DiscordOutbox.builder()
                .id("30000000-0000-0000-0000-000000000000")
                .userId(Optional.of("user-id-2"))
                .attempts(1)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message1), List.of(message2), List.of());
        when(userRepository.getUserById("user-id-1"))
                .thenReturn(Optional.of(
                        User.builder().id("user-id-1").discordId("discord-id-1").build()));
        when(userRepository.getUserById("user-id-2"))
                .thenReturn(Optional.of(
                        User.builder().id("user-id-2").discordId("discord-id-2").build()));
        when(jdaClient.sendDirectMessageEmbed(eq("discord-id-1"), any()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Failed to send message")));
        when(jdaClient.sendDirectMessageEmbed(eq("discord-id-2"), any()))
                .thenReturn(CompletableFuture.completedFuture("2"));

        discordOutboxWorker.sendDiscordOutboxMessages();

        verify(discordOutboxRepository)
                .markForRetry(
                        eq("20000000-0000-0000-0000-000000000000"), eq(1), contains("Failed to send message"), any());
        verify(discordOutboxRepository).markSent("30000000-0000-0000-0000-000000000000", 1, "2");
    }

    @Test
    public void testDiscordOutboxMessagesEmptyBatch() {
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of());

        discordOutboxWorker.sendDiscordOutboxMessages();

        verify(discordOutboxRepository).recoverStale(any(), anyInt());
        verify(discordOutboxRepository, never()).markSent(any(), anyInt(), any());
        verify(discordOutboxRepository, never()).markForRetry(any(), anyInt(), any(), any());
        verify(discordOutboxRepository, never()).markFailed(any(), anyInt(), any());
        verifyNoInteractions(jdaClient);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testInterruptedSendDoesNotClaimMore() throws Exception {
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .userId(Optional.of("user-id"))
                .attempts(1)
                .build();
        CompletableFuture<String> future = mock(CompletableFuture.class);
        when(future.get(anyLong(), any(TimeUnit.class))).thenThrow(new InterruptedException());
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message));
        when(userRepository.getUserById("user-id"))
                .thenReturn(Optional.of(
                        User.builder().id("user-id").discordId("discord-id").build()));
        when(jdaClient.sendDirectMessageEmbed(any(), any())).thenReturn(future);

        try {
            discordOutboxWorker.sendDiscordOutboxMessages();
        } finally {
            // Clear the interrupt flag so it does not leak into other tests.
            Thread.interrupted();
        }

        verify(discordOutboxRepository, times(1)).claimBatch(1);
        verify(discordOutboxRepository, never()).markSent(any(), anyInt(), any());
        verify(discordOutboxRepository, never()).markForRetry(any(), anyInt(), any(), any());
        verify(discordOutboxRepository, never()).markFailed(any(), anyInt(), any());
    }

    @Test
    public void testMarkSentExceptionDoesNotClaimMore() {
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .userId(Optional.of("user-id"))
                .attempts(1)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message));
        when(userRepository.getUserById("user-id"))
                .thenReturn(Optional.of(
                        User.builder().id("user-id").discordId("discord-id").build()));
        when(jdaClient.sendDirectMessageEmbed(any(), any())).thenReturn(CompletableFuture.completedFuture("1"));
        when(discordOutboxRepository.markSent("10000000-0000-0000-0000-000000000000", 1, "1"))
                .thenThrow(new RuntimeException("DB down"));

        discordOutboxWorker.sendDiscordOutboxMessages();

        verify(discordOutboxRepository, times(1)).claimBatch(1);
    }

    @Test
    public void testNonceIsStableAndFitsDiscordLimit() {
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .build();
        var same = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .build();
        var other = DiscordOutbox.builder()
                .id("40000000-0000-0000-0000-000000000000")
                .build();

        var nonce = DiscordOutboxWorker.nonce(message);

        assertEquals(nonce, DiscordOutboxWorker.nonce(same));
        assertNotEquals(nonce, DiscordOutboxWorker.nonce(other));
        assertTrue(nonce.length() <= 25);
    }

    @Test
    public void testSendPassesNonce() {
        var message = DiscordOutbox.builder()
                .id("10000000-0000-0000-0000-000000000000")
                .clubId(Optional.of("club-id"))
                .attempts(1)
                .build();
        when(discordOutboxRepository.claimBatch(1)).thenReturn(List.of(message), List.of());
        when(discordClubRepository.getDiscordClubById("club-id")).thenReturn(Optional.of(newClub()));
        when(jdaClient.sendEmbedWithImages(any())).thenReturn(CompletableFuture.completedFuture("1"));

        discordOutboxWorker.sendDiscordOutboxMessages();

        verify(jdaClient).sendEmbedWithImages(argThat(options -> Optional.of(DiscordOutboxWorker.nonce(message))
                .equals(options.getNonce())));
    }
}
