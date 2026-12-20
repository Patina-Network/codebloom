package org.patinanetwork.codebloom.scheduled.metrics;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTask;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTaskEnum;
import org.patinanetwork.codebloom.common.db.repos.task.BackgroundTaskRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserMetricsRepository;
import org.patinanetwork.codebloom.common.db.repos.user.options.UserMetricsFilterOptions;
import org.patinanetwork.codebloom.common.time.StandardizedOffsetDateTime;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("!ci")
public class AddUserMetricsService {

    private final BackgroundTaskRepository backgroundTaskRepository;
    private final UserMetricsRepository userMetricsRepository;

    public AddUserMetricsService(
            final BackgroundTaskRepository backgroundTaskRepository,
            final UserMetricsRepository userMetricsRepository) {
        this.backgroundTaskRepository = backgroundTaskRepository;
        this.userMetricsRepository = userMetricsRepository;
    }

    @Scheduled(initialDelay = 0, fixedDelay = 30, timeUnit = TimeUnit.MINUTES)
    public void congregateUserMetrics() {
        try {
            userMetricsRepository.upsertDailyPoints(UserMetricsFilterOptions.builder()
                    .from(StandardizedOffsetDateTime.now()
                            .toLocalDate()
                            .atStartOfDay()
                            .minusDays(6)
                            .atOffset(ZoneOffset.UTC))
                    .to(StandardizedOffsetDateTime.now()
                            .toLocalDate()
                            .atStartOfDay()
                            .plusDays(1)
                            .atOffset(ZoneOffset.UTC))
                    .build());
            backgroundTaskRepository.createBackgroundTask(BackgroundTask.builder()
                    .task(BackgroundTaskEnum.USER_METRICS)
                    .completedAt(StandardizedOffsetDateTime.now())
                    .build());
        } catch (Exception e) {
            log.error("Could not perform user metrics check", e);
        }
    }

    @Async
    @Scheduled(initialDelay = 0, fixedDelay = 60 * 24 * 7, timeUnit = TimeUnit.MINUTES)
    public void addMissingUserMetrics() {
        try {
            userMetricsRepository.upsertDailyPoints(UserMetricsFilterOptions.builder()
                    .from(LocalDate.of(2023, 1, 1).atStartOfDay().atOffset(ZoneOffset.UTC))
                    .to(StandardizedOffsetDateTime.now()
                            .toLocalDate()
                            .atStartOfDay()
                            .atOffset(ZoneOffset.UTC))
                    .build());
        } catch (Exception e) {
            log.error("Could not backfill user metrics", e);
        }
    }
}
