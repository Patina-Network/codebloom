package org.patinanetwork.codebloom.scheduled.discord;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.patinanetwork.codebloom.common.components.DiscordClubManager;
import org.patinanetwork.codebloom.common.db.models.weekly.WeeklyMessage;
import org.patinanetwork.codebloom.common.db.repos.weekly.WeeklyMessageRepository;

public class WeeklyLeaderboardTest {
    private final DiscordClubManager discordClubManager = mock(DiscordClubManager.class);
    private final WeeklyMessageRepository weeklyMessageRepository = mock(WeeklyMessageRepository.class);
    private final WeeklyLeaderboard weeklyLeaderboard =
            new WeeklyLeaderboard(discordClubManager, weeklyMessageRepository);

    private void setLatestMessageAge(final long days) {
        var message = WeeklyMessage.builder()
                .createdAt(LocalDateTime.now(ZoneId.systemDefault()).minusDays(days))
                .build();
        when(weeklyMessageRepository.getLatestWeeklyMessage()).thenReturn(Optional.of(message));
    }

    @Test
    void testRecentMessageIsSkipped() {
        setLatestMessageAge(6);

        weeklyLeaderboard.sendWeeklyLeaderboard();

        verifyNoInteractions(discordClubManager);
        verify(weeklyMessageRepository, never()).createLatestWeeklyMessage();
    }

    @Test
    void testNoPreviousMessageQueuesAndMarksWeek() {
        when(weeklyMessageRepository.getLatestWeeklyMessage()).thenReturn(Optional.empty());
        when(discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs())
                .thenReturn(List.of());

        weeklyLeaderboard.sendWeeklyLeaderboard();

        verify(discordClubManager).sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();
        verify(weeklyMessageRepository).createLatestWeeklyMessage();
    }

    @Test
    void testOldMessageQueuesAndMarksWeek() {
        setLatestMessageAge(8);
        when(discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs())
                .thenReturn(List.of());

        weeklyLeaderboard.sendWeeklyLeaderboard();

        verify(discordClubManager).sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();
        verify(weeklyMessageRepository).createLatestWeeklyMessage();
    }

    @Test
    void testFailedClubsDoNotMarkWeek() {
        when(weeklyMessageRepository.getLatestWeeklyMessage()).thenReturn(Optional.empty());
        when(discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs())
                .thenReturn(List.of("Bad Club"));

        weeklyLeaderboard.sendWeeklyLeaderboard();

        verify(weeklyMessageRepository, never()).createLatestWeeklyMessage();
    }

    @Test
    void testExceptionDoesNotMarkWeek() {
        when(weeklyMessageRepository.getLatestWeeklyMessage()).thenReturn(Optional.empty());
        when(discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs())
                .thenThrow(new RuntimeException());

        assertDoesNotThrow(weeklyLeaderboard::sendWeeklyLeaderboard);

        verify(weeklyMessageRepository, never()).createLatestWeeklyMessage();
    }
}
