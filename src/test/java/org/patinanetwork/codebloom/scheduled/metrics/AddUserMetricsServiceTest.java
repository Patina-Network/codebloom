package org.patinanetwork.codebloom.scheduled.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyInt;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.patinanetwork.codebloom.common.components.LeaderboardException;
import org.patinanetwork.codebloom.common.db.models.leaderboard.Leaderboard;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTask;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTaskEnum;
import org.patinanetwork.codebloom.common.db.models.user.User;
import org.patinanetwork.codebloom.common.db.models.user.UserWithScore;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.LeaderboardRepository;
import org.patinanetwork.codebloom.common.db.repos.task.BackgroundTaskRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserMetricsRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserRepository;

public class AddUserMetricsServiceTest {

    private BackgroundTaskRepository backgroundTaskRepository;
    private LeaderboardRepository leaderboardRepository;
    private UserMetricsRepository userMetricsRepository;
    private UserRepository userRepository;

    private AddUserMetricsService service;

    @BeforeEach
    void setup() {
        backgroundTaskRepository = mock(BackgroundTaskRepository.class);
        leaderboardRepository = mock(LeaderboardRepository.class);
        userMetricsRepository = mock(UserMetricsRepository.class);
        userRepository = mock(UserRepository.class);
        service = new AddUserMetricsService(
                userRepository, backgroundTaskRepository, leaderboardRepository, userMetricsRepository);
    }

    @Test
    void congregateUserMetricsCreatesSnapshotsForCurrentLeaderboard() throws LeaderboardException {
        when(leaderboardRepository.getRecentLeaderboardMetadata())
                .thenReturn(Optional.of(Leaderboard.builder()
                        .id("leaderboard-1")
                        .name("Current")
                        .build()));
        when(leaderboardRepository.getLeaderboardUserCountById(eq("leaderboard-1"), any()))
                .thenReturn(2);
        when(userMetricsRepository.upsertDailyPoints(any(), any())).thenReturn(1);

        UserWithScore firstUser =
                UserWithScore.builder().id("user-1").totalScore(150).build();
        UserWithScore secondUser =
                UserWithScore.builder().id("user-2").totalScore(90).build();
        when(leaderboardRepository.getLeaderboardUsersById(eq("leaderboard-1"), any()))
                .thenReturn(List.of(firstUser, secondUser));

        service.congregateUserMetrics();

        ArgumentCaptor<BackgroundTask> taskCaptor = ArgumentCaptor.forClass(BackgroundTask.class);
        verify(backgroundTaskRepository).createBackgroundTask(taskCaptor.capture());
        verify(userMetricsRepository).upsertDailyPoints(eq("user-1"), any());
        verify(userMetricsRepository).upsertDailyPoints(eq("user-2"), any());
        assertEquals(BackgroundTaskEnum.USER_METRICS, taskCaptor.getValue().getTask());
    }

    @Test
    void addMissingUserMetricsCreatesSnapshotsForAllUsers() {
        when(userRepository.getAllUsers(anyInt(), anyInt(), anyString()))
                .thenReturn(new ArrayList<User>(List.of(
                        User.builder().id("user-1").build(),
                        User.builder().id("user-2").build())))
                .thenReturn(new ArrayList<>());
        when(userMetricsRepository.upsertDailyPoints(any(), any())).thenReturn(1);

        service.addMissingUserMetrics();

        verify(userRepository).getAllUsers(eq(1), anyInt(), anyString());
        verify(userRepository).getAllUsers(eq(2), anyInt(), anyString());
        verify(userRepository, times(2)).getAllUsers(anyInt(), anyInt(), anyString());
        verify(userMetricsRepository).upsertDailyPoints(eq("user-1"), any());
        verify(userMetricsRepository).upsertDailyPoints(eq("user-2"), any());
    }

    @Test
    void addMissingUserMetricsContinuesWhenOneUserFails() {
        when(userRepository.getAllUsers(anyInt(), anyInt(), anyString()))
                .thenReturn(new ArrayList<User>(List.of(
                        User.builder().id("user-1").build(),
                        User.builder().id("user-2").build())))
                .thenReturn(new ArrayList<>());
        when(userMetricsRepository.upsertDailyPoints(eq("user-1"), any())).thenThrow(new RuntimeException("boom"));
        when(userMetricsRepository.upsertDailyPoints(eq("user-2"), any())).thenReturn(1);

        service.addMissingUserMetrics();

        verify(userMetricsRepository).upsertDailyPoints(eq("user-1"), any());
        verify(userMetricsRepository).upsertDailyPoints(eq("user-2"), any());
    }
}
