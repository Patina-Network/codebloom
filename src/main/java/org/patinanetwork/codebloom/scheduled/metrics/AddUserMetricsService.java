package org.patinanetwork.codebloom.scheduled.metrics;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.patinanetwork.codebloom.common.components.LeaderboardException;
import org.patinanetwork.codebloom.common.db.models.leaderboard.Leaderboard;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTask;
import org.patinanetwork.codebloom.common.db.models.task.BackgroundTaskEnum;
import org.patinanetwork.codebloom.common.db.models.user.User;
import org.patinanetwork.codebloom.common.db.models.user.UserWithScore;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.LeaderboardRepository;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.options.LeaderboardFilterOptions;
import org.patinanetwork.codebloom.common.db.repos.task.BackgroundTaskRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserMetricsRepository;
import org.patinanetwork.codebloom.common.db.repos.user.UserRepository;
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
    private final LeaderboardRepository leaderboardRepository;
    private final UserMetricsRepository userMetricsRepository;
    private final UserRepository userRepository;

    public AddUserMetricsService(
            final UserRepository userRepository,
            final BackgroundTaskRepository backgroundTaskRepository,
            final LeaderboardRepository leaderboardRepository,
            final UserMetricsRepository userMetricsRepository) {
        this.userRepository = userRepository;
        this.backgroundTaskRepository = backgroundTaskRepository;
        this.leaderboardRepository = leaderboardRepository;
        this.userMetricsRepository = userMetricsRepository;
    }

    @Scheduled(initialDelay = 0, fixedDelay = 30, timeUnit = TimeUnit.MINUTES)
    public void congregateUserMetrics() {
        try {
            Leaderboard currentLeaderboard = leaderboardRepository
                    .getRecentLeaderboardMetadata()
                    .orElseThrow(() -> new LeaderboardException("No leaderboard", "No recent leaderboard was found"));

            int leaderboardUserCount = leaderboardRepository.getLeaderboardUserCountById(
                    currentLeaderboard.getId(), LeaderboardFilterOptions.DEFAULT);
            List<UserWithScore> leaderboardUsers = leaderboardUserCount == 0
                    ? List.of()
                    : leaderboardRepository.getLeaderboardUsersById(
                            currentLeaderboard.getId(),
                            LeaderboardFilterOptions.builder()
                                    .pageSize(leaderboardUserCount)
                                    .build());
            for (var leaderboardUser : leaderboardUsers) {
                userMetricsRepository.upsertDailyPoints(
                        leaderboardUser.getId(),
                        UserMetricsFilterOptions.builder()
                                .from(StandardizedOffsetDateTime.now()
                                        .toLocalDate()
                                        .atStartOfDay()
                                        .minusDays(1)
                                        .atOffset(ZoneOffset.UTC))
                                .to(StandardizedOffsetDateTime.now()
                                        .toLocalDate()
                                        .atStartOfDay()
                                        .plusDays(1)
                                        .atOffset(ZoneOffset.UTC))
                                .build());
            }

            backgroundTaskRepository.createBackgroundTask(BackgroundTask.builder()
                    .task(BackgroundTaskEnum.USER_METRICS)
                    .completedAt(StandardizedOffsetDateTime.now())
                    .build());
        } catch (LeaderboardException e) {
            log.warn("Skipping user metric sync {}", e.getMessage());
        } catch (Exception e) {
            log.error("Could not perform user metrics check", e);
        }
    }

    @Async
    @Scheduled(initialDelay = 0, fixedDelay = 60 * 24 * 7, timeUnit = TimeUnit.MINUTES)
    public void addMissingUserMetrics() {
        List<User> users;
        int page = 1;
        while (true) {
            users = userRepository.getAllUsers(page, 100, "");
            if (users.isEmpty()) {
                break;
            }

            for (User user : users) {
                try {
                    userMetricsRepository.upsertDailyPoints(
                            user.getId(),
                            UserMetricsFilterOptions.builder()
                                    .from(LocalDate.of(2023, 1, 1)
                                            .atStartOfDay()
                                            .atOffset(ZoneOffset.UTC))
                                    .to(StandardizedOffsetDateTime.now()
                                            .toLocalDate()
                                            .atStartOfDay()
                                            .atOffset(ZoneOffset.UTC))
                                    .build());
                } catch (Exception e) {
                    log.error("Could not backfill user metrics for user {}", user.getId(), e);
                }
            }
            page++;
        }
    }
}
