package org.patinanetwork.codebloom.common.components;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClub;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClubMetadata;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;
import org.patinanetwork.codebloom.common.db.models.leaderboard.Leaderboard;
import org.patinanetwork.codebloom.common.db.models.user.User;
import org.patinanetwork.codebloom.common.db.models.user.UserWithScore;
import org.patinanetwork.codebloom.common.db.repos.discord.club.DiscordClubRepository;
import org.patinanetwork.codebloom.common.db.repos.discord.outbox.DiscordOutboxRepository;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.LeaderboardRepository;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.options.LeaderboardFilterGenerator;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.options.LeaderboardFilterOptions;
import org.patinanetwork.codebloom.common.db.repos.user.UserRepository;
import org.patinanetwork.codebloom.common.db.repos.user.options.UserFilterOptions;
import org.patinanetwork.codebloom.common.dto.refresh.RefreshResultDto;
import org.patinanetwork.codebloom.common.page.Indexed;
import org.patinanetwork.codebloom.common.time.StandardizedLocalDateTime;
import org.patinanetwork.codebloom.common.url.ServerUrlUtils;
import org.patinanetwork.codebloom.common.utils.leaderboard.LeaderboardUtils;
import org.patinanetwork.codebloom.jda.client.JDAClient;
import org.patinanetwork.codebloom.jda.client.options.EmbeddedImagesMessageOptions;
import org.patinanetwork.codebloom.jda.properties.FeatureFlagConfiguration;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;

@Component
@Slf4j
public class DiscordClubManager {

    private final JDAClient jdaClient;
    private final LeaderboardRepository leaderboardRepository;
    private final DiscordClubRepository discordClubRepository;
    private final UserRepository userRepository;
    private final ServerUrlUtils serverUrlUtils;
    private final LeaderboardManager leaderboardManager;
    private final FeatureFlagConfiguration featureFlagConfiguration;
    private final DiscordOutboxRepository discordOutboxRepository;

    public DiscordClubManager(
            final ServerUrlUtils serverUrlUtils,
            final JDAClient jdaClient,
            final LeaderboardRepository leaderboardRepository,
            final DiscordClubRepository discordClubRepository,
            final UserRepository userRepository,
            final LeaderboardManager leaderboardManager,
            final FeatureFlagConfiguration featureFlagConfiguration,
            final DiscordOutboxRepository discordOutboxRepository) {
        this.serverUrlUtils = serverUrlUtils;
        this.jdaClient = jdaClient;
        this.leaderboardRepository = leaderboardRepository;
        this.discordClubRepository = discordClubRepository;
        this.userRepository = userRepository;
        this.leaderboardManager = leaderboardManager;
        this.featureFlagConfiguration = featureFlagConfiguration;
        this.discordOutboxRepository = discordOutboxRepository;
    }

    private static final String[] MEDAL_EMOJIS = {"🥇", "🥈", "🥉"};

    private String buildTopUsersSection(final List<UserWithScore> users, final boolean isFinal) {
        if (users.isEmpty()) {
            if (isFinal) {
                return "Keep solving problems and climb your way to the top of the next one!";
            }
            return "There are no scores yet, but the leaderboard is still open. Get in there and start solving!";
        }

        var sb = new StringBuilder();
        for (int i = 0; i < Math.min(users.size(), 3); i++) {
            if (i > 0) {
                sb.append("\n");
            }
            sb.append("%s- <@%s> - %s pts"
                    .formatted(
                            MEDAL_EMOJIS[i],
                            users.get(i).getDiscordId(),
                            users.get(i).getTotalScore()));
        }
        return sb.toString();
    }

    private DiscordOutbox.DiscordOutboxBuilder outboxMessage(
            final DiscordClub club, final String idempotencyKey, final String title, final String description) {
        return DiscordOutbox.builder()
                .idempotencyKey(idempotencyKey)
                .title(title)
                .description(description)
                .footerText(Optional.of("Codebloom - LeetCode Leaderboard for %s".formatted(club.getName())))
                .footerIcon(Optional.of("%s/favicon.ico".formatted(serverUrlUtils.getUrl())))
                .color(new Color(69, 129, 103).getRGB());
    }

    private List<DiscordOutbox> buildWinnerDiscordMessages(
            final DiscordClub club, final Leaderboard leaderboard, final List<UserWithScore> winners) {
        var messages = new ArrayList<DiscordOutbox>();
        for (int i = 0; i < Math.min(winners.size(), 3); i++) {
            final UserWithScore winner = winners.get(i);
            String description = """
                    Dear %s,

                    Congratulations! You finished #%d on the %s leaderboard for %s users!

                    Your final score is: %d points.

                    Keep up the great work and continue solving problems to maintain your position or climb even higher!

                    View the full leaderboard at %s/leaderboard/%s?%s=true

                    Best regards,
                    The Codebloom Team
                    """.formatted(
                            winner.getDiscordName(),
                            i + 1,
                            leaderboard.getName(),
                            club.getName(),
                            winner.getTotalScore(),
                            serverUrlUtils.getUrl(),
                            leaderboard.getId(),
                            club.getTag().name().toLowerCase());
            messages.add(outboxMessage(
                            club,
                            "winner:%s:%s:%s".formatted(leaderboard.getId(), club.getId(), winner.getId()),
                            "%s You placed #%d on %s!".formatted(MEDAL_EMOJIS[i], i + 1, leaderboard.getName()),
                            description)
                    .userId(Optional.of(winner.getId()))
                    .build());
        }
        return messages;
    }

    /**
     * Loads the page for each discord club's tag, takes a screenshot, and sends a final Discord message with the
     * winners of the leaderboard.
     *
     * <p>CANNOT BE ASYNC, WILL BREAK THE FLOW.
     *
     * <p>TODO:
     * https://codebloom.notion.site/Refactor-create-new-leaderboard-to-load-new-leaderboard-first-then-take-screenshots-of-the-old-page-2a87c85563aa809a9ca6dc23a31b0ab2?pvs=74
     */
    private void sendLeaderboardCompletedDiscordMessage(final DiscordClub club) {
        try {
            Optional<Leaderboard> currentLeaderboard = leaderboardRepository.getRecentLeaderboardMetadata();

            if (currentLeaderboard.isEmpty()) {
                return;
            }

            LeaderboardFilterOptions options = LeaderboardFilterGenerator.builderWithTag(club.getTag())
                    .page(1)
                    .pageSize(5)
                    .build();

            List<UserWithScore> users =
                    LeaderboardUtils.filterUsersWithPoints(leaderboardRepository.getLeaderboardUsersById(
                            currentLeaderboard.get().getId(), options));

            String topUsersSection = buildTopUsersSection(users, true);
            String headerText = users.isEmpty()
                    ? "No one claimed a spot on this leaderboard. "
                    : "CONGRATS TO THE WINNERS FROM THIS LEADERBOARD!";

            String description = String.format(
                    """
                Dear %s users,

                %s

                %s

                The new leaderboard just started, so best of luck to everyone!

                View the full leaderboard for %s users at %s/leaderboard/%s?%s=true

                Happy LeetCoding,
                Codebloom
                <%s>
                """,
                    club.getName(),
                    headerText,
                    topUsersSection,
                    club.getName(),
                    serverUrlUtils.getUrl(),
                    currentLeaderboard.get().getId(),
                    club.getTag().name().toLowerCase(),
                    serverUrlUtils.getUrl());

            var guildId = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getGuildId);
            var channelId = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getLeaderboardChannelId);

            if (guildId.isEmpty() || channelId.isEmpty()) {
                log.error("club {} is skipped because of missing metadata", club.getName());
                return;
            }

            var messages = new ArrayList<DiscordOutbox>();
            messages.add(outboxMessage(
                            club,
                            "completed:%s:%s".formatted(currentLeaderboard.get().getId(), club.getId()),
                            "🏆🏆🏆 %s - Final Leaderboard Score for %s"
                                    .formatted(currentLeaderboard.get().getName(), club.getName()),
                            description)
                    .clubId(Optional.of(club.getId()))
                    .build());
            if (featureFlagConfiguration.isMessageWinners()) {
                messages.addAll(buildWinnerDiscordMessages(club, currentLeaderboard.get(), users));
            }
            discordOutboxRepository.createAll(messages);
        } catch (Exception e) {
            log.error("Exception thrown in DiscordClubManager", e);
        }
    }

    private boolean sendWeeklyLeaderboardUpdateDiscordMessage(final DiscordClub club) {
        try {
            var guildId = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getGuildId);
            var channelId = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getLeaderboardChannelId);

            // Retrying cannot fix missing metadata, so this is a skip rather than a failure.
            if (guildId.isEmpty() || channelId.isEmpty()) {
                log.error("club {} is skipped because of missing metadata", club.getName());
                return true;
            }
            if (leaderboardRepository.getRecentLeaderboardMetadata().isEmpty()) {
                log.warn("club {} is skipped because there is no recent leaderboard", club.getName());
                return true;
            }
            if (discordClubRepository.getDiscordClubByGuildId(guildId.get()).isEmpty()) {
                log.warn("club {} is skipped because no club matches guildId {}", club.getName(), guildId.get());
                return true;
            }

            MessageEmbed embed = buildLeaderboardMessageForClub(guildId.get(), true)
                    .getEmbeds()
                    .get(0);
            LocalDateTime now = StandardizedLocalDateTime.now();

            discordOutboxRepository.createDiscordOutbox(outboxMessage(
                            club,
                            "weekly:%s:%d-W%02d"
                                    .formatted(
                                            club.getId(),
                                            now.get(IsoFields.WEEK_BASED_YEAR),
                                            now.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)),
                            embed.getTitle(),
                            embed.getDescription())
                    .clubId(Optional.of(club.getId()))
                    .build());
            return true;
        } catch (Exception e) {
            log.error("Error in DiscordClubManager when queueing weekly leaderboard for {}", club.getName(), e);
            return false;
        }
    }

    public void sendLeaderboardCompletedDiscordMessageToAllClubs() {
        var discordClubs = discordClubRepository.getAllActiveDiscordClubs();
        discordClubs.forEach(this::sendLeaderboardCompletedDiscordMessage);
    }

    // return names of clubs whose message could not be queued
    public List<String> sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs() {
        var discordClubs = discordClubRepository.getAllActiveDiscordClubs();
        return discordClubs.stream()
                .filter(club -> !sendWeeklyLeaderboardUpdateDiscordMessage(club))
                .map(DiscordClub::getName)
                .toList();
    }

    public MessageCreateData buildLeaderboardMessageForClub(String guildId, boolean isWeekly) {
        DiscordClub club =
                discordClubRepository.getDiscordClubByGuildId(guildId).orElseThrow();

        Optional<Leaderboard> currentLeaderboard = leaderboardRepository.getRecentLeaderboardMetadata();

        if (currentLeaderboard.isEmpty()) {
            throw new RuntimeException("No recent leaderboard found.");
        }

        LeaderboardFilterOptions options = LeaderboardFilterGenerator.builderWithTag(club.getTag())
                .page(1)
                .pageSize(5)
                .build();

        List<UserWithScore> users =
                LeaderboardUtils.filterUsersWithPoints(leaderboardRepository.getLeaderboardUsersById(
                        currentLeaderboard.get().getId(), options));

        Optional<LocalDateTime> shouldExpireByTime = currentLeaderboard.get().getShouldExpireBy();

        long daysLeft = 0;
        long hoursLeft = 0;
        long minutesLeft = 0;

        if (shouldExpireByTime.isPresent()) {
            Duration remaining = Duration.between(StandardizedLocalDateTime.now(), shouldExpireByTime.get());
            daysLeft = remaining.toDays();
            hoursLeft = remaining.toHours() % 24;
            minutesLeft = remaining.toMinutes() % 60;
        }

        String topUsersSection = buildTopUsersSection(users, false);
        String headerText = "Here is %s on the LeetCode leaderboard for our very own members!"
                .formatted(isWeekly ? "a weekly update" : "an update");

        String description = String.format(
                """
            Dear %s users,

            %s

            %s

            Just as a reminder, there's %d day(s), %d hour(s), and %d minute(s) left until the leaderboard closes, so keep grinding!

            View the full leaderboard for %s users at %s/leaderboard?%s=true

            %s

            Beep boop,
            Codebloom
            <%s>
            """,
                club.getName(),
                headerText,
                topUsersSection,
                daysLeft,
                hoursLeft,
                minutesLeft,
                club.getName(),
                serverUrlUtils.getUrl(),
                club.getTag().name().toLowerCase(),
                isWeekly ? "See you next week!" : "",
                serverUrlUtils.getUrl());

        MessageEmbed embed = new EmbedBuilder()
                .setTitle("%s - %s Leaderboard Update for %s"
                        .formatted(currentLeaderboard.get().getName(), isWeekly ? "Weekly" : "", club.getName()))
                .setDescription(description)
                .setFooter(
                        "Codebloom - LeetCode Leaderboard for %s".formatted(club.getName()),
                        "%s/favicon.ico".formatted(serverUrlUtils.getUrl()))
                .setColor(new Color(69, 129, 103))
                .build();

        return MessageCreateData.fromEmbeds(embed);
    }

    public RefreshResultDto refreshSubmissions(String guildId, String discordId) throws LeaderboardException {
        DiscordClub club = discordClubRepository
                .getDiscordClubByGuildId(guildId)
                .orElseThrow(() -> new LeaderboardException("Club does not exist", "This club does not exist!"));

        User user = leaderboardManager.refreshUserSubmissions(discordId);
        Leaderboard currentLeaderboard = leaderboardRepository
                .getRecentLeaderboardMetadata()
                .orElseThrow(() -> new LeaderboardException(
                        "Could not find Recent Leaderboard", "Recent leaderboard does not exist"));

        LeaderboardFilterOptions options =
                LeaderboardFilterGenerator.builderWithTag(club.getTag()).build();

        String userId = user.getId();

        UserWithScore scoredUser = userRepository
                .getUserWithScoreByIdAndLeaderboardId(userId, currentLeaderboard.getId(), UserFilterOptions.DEFAULT)
                .orElse(null);

        int score = scoredUser.getTotalScore();
        Indexed<UserWithScore> globalIndex = leaderboardRepository
                .getGlobalRankedUserById(currentLeaderboard.getId(), userId)
                .orElseThrow(() ->
                        new LeaderboardException("Could not find global rank", "Error finding global rank by userId."));
        Indexed<UserWithScore> clubIndex = leaderboardRepository
                .getFilteredRankedUserById(currentLeaderboard.getId(), userId, options)
                .orElseThrow(() -> new LeaderboardException(
                        "Could not find filtered rank", "Error finding filtered rank by userId."));

        return RefreshResultDto.builder()
                .score(score)
                .globalRank(globalIndex.getIndex())
                .clubRank(clubIndex.getIndex())
                .leaderboardName(currentLeaderboard.getName())
                .clubName(club.getName())
                .build();
    }

    public boolean sendTestEmbedMessageToClub(DiscordClub club) {
        try {
            String description = """
                    This is a test message ensuring that the integration is working as expected. Please ignore.
                """;
            var guildIdOpt = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getGuildId);
            var channelIdOpt = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getLeaderboardChannelId);
            if (guildIdOpt.isEmpty() || channelIdOpt.isEmpty()) {
                log.warn("Missing guildId or leaderboardChannelId for club {}", club.getId());
                return false;
            }
            jdaClient
                    .sendEmbedWithImages(EmbeddedImagesMessageOptions.builder()
                            .guildId(Long.valueOf(guildIdOpt.get()))
                            .channelId(Long.valueOf(channelIdOpt.get()))
                            .description(description)
                            .title("Message for %s".formatted(club.getName()))
                            .footerText("Codebloom - LeetCode Leaderboard for %s".formatted(club.getName()))
                            .footerIcon("%s/favicon.ico".formatted(serverUrlUtils.getUrl()))
                            .color(new Color(69, 129, 103))
                            .build())
                    .orTimeout(30, TimeUnit.SECONDS)
                    .join();
            return true;
        } catch (Exception e) {
            log.error("Error in DiscordClubManager when sending test message", e);
            return false;
        }
    }

    public boolean deleteMessageById(Long channelId, Long messageId) {
        return jdaClient.deleteMessageById(channelId, messageId);
    }

    private boolean sendAnnouncementDiscordMessage(
            final DiscordClub club, final String announcement, final String announcementId) {
        try {
            var guildId = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getGuildId);
            var channelId = club.getDiscordClubMetadata().flatMap(DiscordClubMetadata::getLeaderboardChannelId);
            if (guildId.isEmpty() || channelId.isEmpty()) {
                log.warn("Missing guildId or leaderboardChannelId for club {}", club.getId());
                return false;
            }
            discordOutboxRepository.createDiscordOutbox(outboxMessage(
                            club,
                            "announcement:%s:%s".formatted(announcementId, club.getId()),
                            "Announcement for %s".formatted(club.getName()),
                            announcement)
                    .clubId(Optional.of(club.getId()))
                    .build());
        } catch (Exception e) {
            log.error("Error in DiscordClubManager when sending announcement to club {}", club.getName(), e);
            return false;
        }
        return true;
    }

    public List<String> sendAnnouncementDiscordMessageToAllClubs(final String announcement) {
        String announcementId = "%s:%s"
                .formatted(
                        StandardizedLocalDateTime.now().toLocalDate(),
                        DigestUtils.md5DigestAsHex(announcement.getBytes(StandardCharsets.UTF_8)));
        var discordClubs = discordClubRepository.getAllActiveDiscordClubs();
        return discordClubs.stream()
                .filter(club -> !sendAnnouncementDiscordMessage(club, announcement, announcementId))
                .map(DiscordClub::getName)
                .toList();
    }
}
