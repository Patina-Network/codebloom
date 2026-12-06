package org.patinanetwork.codebloom.scheduled.discord;

import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.extern.slf4j.Slf4j;
import org.patinanetwork.codebloom.common.components.DiscordClubManager;
import org.patinanetwork.codebloom.common.db.repos.weekly.WeeklyMessageRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@Profile("!ci | thread")
public class WeeklyLeaderboard {

    private final DiscordClubManager discordClubManager;
    private final WeeklyMessageRepository weeklyMessageRepository;

    WeeklyLeaderboard(
            final DiscordClubManager discordClubManager, final WeeklyMessageRepository weeklyMessageRepository) {
        this.discordClubManager = discordClubManager;
        this.weeklyMessageRepository = weeklyMessageRepository;
    }

    @Scheduled(initialDelay = 0, fixedDelay = 1000 * 60 * 60)
    public void sendWeeklyLeaderboard() {
        var weeklyMessage = weeklyMessageRepository.getLatestWeeklyMessage().filter(message -> !message.getCreatedAt()
                .isBefore(LocalDateTime.now(ZoneId.systemDefault()).minusDays(7L)));

        if (weeklyMessage.isPresent()) {
            log.info("WeeklyLeaderboard skipped.");
            return;
        }

        log.info("WeeklyLeaderboard triggered.");
        try {
            var failedClubs = discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();
            if (!failedClubs.isEmpty()) {
                log.error("WeeklyLeaderboard failed for clubs {}, retrying on next run", failedClubs);
                return;
            }
            weeklyMessageRepository.createLatestWeeklyMessage();
        } catch (Exception e) {
            log.error("WeeklyLeaderboard failed", e);
        }
    }
}
