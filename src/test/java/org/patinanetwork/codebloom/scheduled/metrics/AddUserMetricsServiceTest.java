package org.patinanetwork.codebloom.scheduled.metrics;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.patinanetwork.codebloom.common.components.LeaderboardException;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTask;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTaskEnum;
import org.patinanetwork.codebloom.common.db.repos.task.BackgroundTaskRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserMetricsRepository;

public class AddUserMetricsServiceTest {

    private BackgroundTaskRepository backgroundTaskRepository;
    private UserMetricsRepository userMetricsRepository;

    private AddUserMetricsService service;

    @BeforeEach
    void setup() {
        backgroundTaskRepository = mock(BackgroundTaskRepository.class);
        userMetricsRepository = mock(UserMetricsRepository.class);
        service = new AddUserMetricsService(backgroundTaskRepository, userMetricsRepository);
    }

    @Test
    void congregateUserMetricsCreatesSnapshotsForCurrentLeaderboard() throws LeaderboardException {
        when(userMetricsRepository.upsertDailyPoints(any())).thenReturn(1);

        service.congregateUserMetrics();

        ArgumentCaptor<BackgroundTask> taskCaptor = ArgumentCaptor.forClass(BackgroundTask.class);
        verify(backgroundTaskRepository).createBackgroundTask(taskCaptor.capture());
        verify(userMetricsRepository).upsertDailyPoints(any());
        assertEquals(BackgroundTaskEnum.USER_METRICS, taskCaptor.getValue().getTask());
    }
}
