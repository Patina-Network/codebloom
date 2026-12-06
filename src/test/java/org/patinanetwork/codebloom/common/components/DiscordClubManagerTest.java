package org.patinanetwork.codebloom.common.components;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.awt.Color;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClub;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClubMetadata;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;
import org.patinanetwork.codebloom.common.db.models.leaderboard.Leaderboard;
import org.patinanetwork.codebloom.common.db.models.user.User;
import org.patinanetwork.codebloom.common.db.models.user.UserWithScore;
import org.patinanetwork.codebloom.common.db.models.usertag.Tag;
import org.patinanetwork.codebloom.common.db.repos.discord.club.DiscordClubRepository;
import org.patinanetwork.codebloom.common.db.repos.discord.outbox.DiscordOutboxRepository;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.LeaderboardRepository;
import org.patinanetwork.codebloom.common.db.repos.leaderboard.options.LeaderboardFilterOptions;
import org.patinanetwork.codebloom.common.db.repos.user.UserRepository;
import org.patinanetwork.codebloom.common.db.repos.user.options.UserFilterOptions;
import org.patinanetwork.codebloom.common.dto.refresh.RefreshResultDto;
import org.patinanetwork.codebloom.common.page.Indexed;
import org.patinanetwork.codebloom.common.url.ServerUrlUtils;
import org.patinanetwork.codebloom.jda.client.JDAClient;
import org.patinanetwork.codebloom.jda.client.options.EmbeddedImagesMessageOptions;
import org.patinanetwork.codebloom.jda.properties.FeatureFlagConfiguration;
import org.slf4j.LoggerFactory;

public class DiscordClubManagerTest {

    private JDAClient jdaClient = mock(JDAClient.class);
    private LeaderboardRepository leaderboardRepository = mock(LeaderboardRepository.class);
    private DiscordClubRepository discordClubRepository = mock(DiscordClubRepository.class);
    private ServerUrlUtils serverUrlUtils = mock(ServerUrlUtils.class);
    private UserRepository userRepository = mock(UserRepository.class);
    private LeaderboardManager leaderboardManager = mock(LeaderboardManager.class);
    private FeatureFlagConfiguration featureFlagConfiguration = mock(FeatureFlagConfiguration.class);
    private DiscordClubManager discordClubManager;
    private DiscordOutboxRepository discordOutboxRepository = mock(DiscordOutboxRepository.class);

    private ListAppender<ILoggingEvent> logWatcher;

    @BeforeEach
    void setUp() {
        discordClubManager = new DiscordClubManager(
                serverUrlUtils,
                jdaClient,
                leaderboardRepository,
                discordClubRepository,
                userRepository,
                leaderboardManager,
                featureFlagConfiguration,
                discordOutboxRepository);

        logWatcher = new ListAppender<>();
        logWatcher.start();
        ((Logger) LoggerFactory.getLogger(discordClubManager.getClass())).addAppender(logWatcher);
    }

    @AfterEach
    void teardown() {
        ((Logger) LoggerFactory.getLogger(discordClubManager.getClass())).detachAndStopAllAppenders();
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageToAllClubsSuccess() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));

        setupMockLeaderboardData();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        DiscordOutbox message = captureCompletedMessages().getFirst();
        assertEquals("completed:leaderboard-id:" + mockClub.getId(), message.getIdempotencyKey());
        assertEquals(Optional.of(mockClub.getId()), message.getClubId());
        assertEquals(Optional.empty(), message.getUserId());
        assertTrue(message.getTitle().contains("Final Leaderboard Score for Test Club"));
        assertEquals(Optional.of("Codebloom - LeetCode Leaderboard for Test Club"), message.getFooterText());
        assertEquals(Optional.of("http://localhost:3000/favicon.ico"), message.getFooterIcon());
        assertEquals(new Color(69, 129, 103).getRGB(), message.getColor());
        verifyNoInteractions(jdaClient);
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageToAllClubsEmptyClubList() {
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Collections.emptyList());

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        verifyNoInteractions(discordOutboxRepository);
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageToAllClubsMultipleClubs() {
        DiscordClub club1 = createMockDiscordClub("Club 1", Tag.Rpi);
        DiscordClub club2 = createMockDiscordClub("Club 2", Tag.Baruch);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(club1, club2));

        setupMockLeaderboardData();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        verify(discordOutboxRepository, times(2)).createAll(anyList());
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageMissingGuildId() {
        DiscordClub mockClub = createMockDiscordClubWithoutMetadata("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));

        setupMockLeaderboardData();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        verifyNoInteractions(discordOutboxRepository);
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageToAllClubsSuccess() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(mockClub));

        setupMockLeaderboardDataWithExpiration();

        List<String> failed = discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        assertTrue(failed.isEmpty());
        DiscordOutbox message = captureMessage();
        assertTrue(message.getIdempotencyKey().matches("weekly:" + mockClub.getId() + ":\\d{4}-W\\d{2}"));
        assertEquals(Optional.of(mockClub.getId()), message.getClubId());
        assertEquals(Optional.empty(), message.getUserId());
        assertTrue(message.getTitle().contains("Weekly Leaderboard Update for Test Club"));
        assertTrue(message.getDescription().contains("Here is a weekly update"));
        verifyNoInteractions(jdaClient);
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageToAllClubsEmptyClubList() {
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Collections.emptyList());

        discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        verifyNoInteractions(discordOutboxRepository);
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageMissingChannelId() {
        DiscordClub mockClub = createMockDiscordClubWithPartialMetadata("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));

        setupMockLeaderboardDataWithExpiration();

        List<String> failed = discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        assertTrue(failed.isEmpty());
        verifyNoInteractions(discordOutboxRepository);
    }

    @Test
    void testSendWeeklyLeaderboardUpdateWithoutExpiration() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(mockClub));

        setupMockLeaderboardDataWithoutExpiration();

        discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        verify(discordOutboxRepository).createDiscordOutbox(any(DiscordOutbox.class));
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageFiltersZeroPointUsers() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));

        setupMockLeaderboardDataWithMixedScoreUsers();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        String description = captureCompletedMessages().getFirst().getDescription();
        assertTrue(description.contains("<@discord1>"));
        assertTrue(description.contains("<@discord3>"));
        assertFalse(description.contains("<@discord2>"));
        assertFalse(description.contains("<@discord4>"));
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageAllUsersHaveZeroPoints() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(featureFlagConfiguration.isMessageWinners()).thenReturn(true);

        setupMockLeaderboardDataWithAllZeroScoreUsers();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        List<DiscordOutbox> messages = captureCompletedMessages();
        assertEquals(1, messages.size());

        String description = messages.getFirst().getDescription();
        assertTrue(description.contains("No one claimed a spot on this leaderboard"));
        assertFalse(description.contains("CONGRATS TO THE WINNERS"));
        assertFalse(description.contains("🥇"));
        assertFalse(description.contains("🥈"));
        assertFalse(description.contains("🥉"));
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageFiltersZeroPointUsers() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(mockClub));

        setupMockLeaderboardDataWithExpirationAndMixedScoreUsers();

        discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        verify(discordClubRepository).getAllActiveDiscordClubs();
        String description = captureMessage().getDescription();
        assertTrue(description.contains("<@discord1>"));
        assertTrue(description.contains("<@discord3>"));
        assertFalse(description.contains("<@discord2>"));
        assertFalse(description.contains("<@discord4>"));
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageAllUsersHaveZeroPoints() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(mockClub));

        setupMockLeaderboardDataWithExpirationAndAllZeroScoreUsers();

        discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        String description = captureMessage().getDescription();
        assertTrue(description.contains("no scores yet"));
        assertFalse(description.contains("🥇"));
        assertFalse(description.contains("🥈"));
        assertFalse(description.contains("🥉"));
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageOnlyOneUserWithPoints() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(featureFlagConfiguration.isMessageWinners()).thenReturn(true);

        setupMockLeaderboardDataWithOneUser();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        List<DiscordOutbox> messages = captureCompletedMessages();
        assertEquals(2, messages.size());

        String leaderboardDescription = messages.getFirst().getDescription();
        assertTrue(leaderboardDescription.contains("🥇"));
        assertFalse(leaderboardDescription.contains("🥈"));
        assertFalse(leaderboardDescription.contains("🥉"));

        assertWinnerMessage(messages.get(1), mockClub, "user1", "🥇");
        verifyNoInteractions(jdaClient);
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageMessageWinnersFlagOffSkipsDirectMessages() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(featureFlagConfiguration.isMessageWinners()).thenReturn(false);

        setupMockLeaderboardDataWithOneUser();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        List<DiscordOutbox> messages = captureCompletedMessages();
        assertEquals(1, messages.size());
        assertEquals(Optional.empty(), messages.getFirst().getUserId());
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageOnlyTwoUsersWithPoints() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(featureFlagConfiguration.isMessageWinners()).thenReturn(true);

        setupMockLeaderboardDataWithTwoUsers();

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        List<DiscordOutbox> messages = captureCompletedMessages();
        assertEquals(3, messages.size());

        String leaderboardDescription = messages.getFirst().getDescription();
        assertTrue(leaderboardDescription.contains("🥇"));
        assertTrue(leaderboardDescription.contains("🥈"));
        assertFalse(leaderboardDescription.contains("🥉"));

        assertWinnerMessage(messages.get(1), mockClub, "user1", "🥇");
        assertWinnerMessage(messages.get(2), mockClub, "user2", "🥈");
        verifyNoInteractions(jdaClient);
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageOnlyOneUserWithPoints() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(mockClub));

        setupMockLeaderboardDataWithExpirationAndOneUser();

        discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        String description = captureMessage().getDescription();
        assertTrue(description.contains("🥇"));
        assertFalse(description.contains("🥈"));
        assertFalse(description.contains("🥉"));
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageOnlyTwoUsersWithPoints() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(mockClub));

        setupMockLeaderboardDataWithExpirationAndTwoUsers();

        discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        String description = captureMessage().getDescription();
        assertTrue(description.contains("🥇"));
        assertTrue(description.contains("🥈"));
        assertFalse(description.contains("🥉"));
    }

    @Test
    void testBuildWeeklyLeaderboardMessageForClub() {
        DiscordClub club = createMockDiscordClub("Mock Club", Tag.Rpi);

        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(club));

        setupMockLeaderboardData();

        MessageCreateData message = discordClubManager.buildLeaderboardMessageForClub(club.getId(), true);

        List<MessageEmbed> embeds = message.getEmbeds();
        assertEquals(1, embeds.size());

        String description = embeds.get(0).getDescription();
        assertNotNull(description);

        assertTrue(description.contains("Here is a weekly update"));
    }

    @Test
    void testSendTestEmbedMessageToClubNoGuildOrClub() {
        DiscordClub mockClub = mock(DiscordClub.class);

        when(mockClub.getId()).thenReturn("club-id-1");
        when(mockClub.getDiscordClubMetadata()).thenReturn(Optional.empty());

        boolean result = discordClubManager.sendTestEmbedMessageToClub(mockClub);

        assertFalse(result);
        verify(jdaClient, never()).sendEmbedWithImages(any());

        assertTrue(logWatcher.list.stream()
                .anyMatch(e -> e.getFormattedMessage().contains("Missing guildId or leaderboardChannelId")));
    }

    @Test
    void testSendTestEmbedMessageToClubFailure() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);

        doThrow(new RuntimeException()).when(jdaClient).sendEmbedWithImages(any(EmbeddedImagesMessageOptions.class));

        boolean result = discordClubManager.sendTestEmbedMessageToClub(mockClub);

        assertFalse(result);

        verify(jdaClient).sendEmbedWithImages(any(EmbeddedImagesMessageOptions.class));

        assertTrue(logWatcher.list.stream().anyMatch(e -> e.getFormattedMessage()
                .contains("Error in DiscordClubManager when sending test message")));
    }

    @Test
    void testSendTestEmbedMessageToClubSuccess() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);

        when(jdaClient.sendEmbedWithImages(any())).thenReturn(CompletableFuture.completedFuture("message-id"));

        boolean result = discordClubManager.sendTestEmbedMessageToClub(mockClub);
        assertTrue(result);

        ArgumentCaptor<EmbeddedImagesMessageOptions> captor =
                ArgumentCaptor.forClass(EmbeddedImagesMessageOptions.class);
        verify(jdaClient).sendEmbedWithImages(captor.capture());

        verifyNoInteractions(discordOutboxRepository);
        String description = captor.getValue().getDescription();
        assertTrue(description.contains("test message"));
    }

    @Test
    void testRefreshSubmissionsSuccess() throws LeaderboardException {
        DiscordClub club = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getDiscordClubByGuildId("guild-123")).thenReturn(Optional.of(club));

        User mockUser = mock(User.class);
        when(mockUser.getId()).thenReturn("user-id-1");
        when(leaderboardManager.refreshUserSubmissions("discord-456")).thenReturn(mockUser);

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Week 10");
        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        UserWithScore scoredUser = mock(UserWithScore.class);
        when(scoredUser.getTotalScore()).thenReturn(42);
        when(userRepository.getUserWithScoreByIdAndLeaderboardId(
                        eq("user-id-1"), eq("leaderboard-id"), eq(UserFilterOptions.DEFAULT)))
                .thenReturn(Optional.of(scoredUser));

        Indexed<UserWithScore> globalIndex = Indexed.of(scoredUser, 5);
        Indexed<UserWithScore> clubIndex = Indexed.of(scoredUser, 2);
        when(leaderboardRepository.getGlobalRankedUserById("leaderboard-id", "user-id-1"))
                .thenReturn(Optional.of(globalIndex));
        when(leaderboardRepository.getFilteredRankedUserById(
                        eq("leaderboard-id"), eq("user-id-1"), any(LeaderboardFilterOptions.class)))
                .thenReturn(Optional.of(clubIndex));

        RefreshResultDto result = discordClubManager.refreshSubmissions("guild-123", "discord-456");

        assertEquals(42, result.getScore());
        assertEquals(5, result.getGlobalRank());
        assertEquals(2, result.getClubRank());
        assertEquals("Week 10", result.getLeaderboardName());
        assertEquals("Test Club", result.getClubName());

        verify(leaderboardManager).refreshUserSubmissions("discord-456");
        verify(discordClubRepository).getDiscordClubByGuildId("guild-123");
    }

    @Test
    void testRefreshSubmissionsClubNotFound() {
        when(discordClubRepository.getDiscordClubByGuildId("unknown-guild")).thenReturn(Optional.empty());

        LeaderboardException exception = assertThrows(
                LeaderboardException.class,
                () -> discordClubManager.refreshSubmissions("unknown-guild", "discord-456"));

        assertEquals("Club does not exist", exception.getTitle());
        assertEquals("This club does not exist!", exception.getDescription());

        verifyNoInteractions(leaderboardManager);
        verifyNoInteractions(userRepository);
    }

    @Test
    void testRefreshSubmissionsUserRefreshThrowsLeaderboardException() throws LeaderboardException {
        DiscordClub club = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getDiscordClubByGuildId("guild-123")).thenReturn(Optional.of(club));

        when(leaderboardManager.refreshUserSubmissions("discord-456"))
                .thenThrow(new LeaderboardException(
                        "Cannot refresh submissions", "Your Discord Account is not linked to a LeetCode username."));

        LeaderboardException exception = assertThrows(
                LeaderboardException.class, () -> discordClubManager.refreshSubmissions("guild-123", "discord-456"));

        assertEquals("Cannot refresh submissions", exception.getTitle());
        assertEquals("Your Discord Account is not linked to a LeetCode username.", exception.getDescription());

        verify(leaderboardManager).refreshUserSubmissions("discord-456");
        verifyNoInteractions(userRepository);
    }

    @Test
    void testRefreshSubmissionsReturnsCorrectClubRankWithDifferentTags() throws LeaderboardException {
        DiscordClub club = createMockDiscordClub("Baruch Club", Tag.Baruch);
        when(discordClubRepository.getDiscordClubByGuildId("guild-789")).thenReturn(Optional.of(club));

        User mockUser = mock(User.class);
        when(mockUser.getId()).thenReturn("user-id-2");
        when(leaderboardManager.refreshUserSubmissions("discord-111")).thenReturn(mockUser);

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("lb-id");
        when(mockLeaderboard.getName()).thenReturn("Week 5");
        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        UserWithScore scoredUser = mock(UserWithScore.class);
        when(scoredUser.getTotalScore()).thenReturn(100);
        when(userRepository.getUserWithScoreByIdAndLeaderboardId(
                        eq("user-id-2"), eq("lb-id"), eq(UserFilterOptions.DEFAULT)))
                .thenReturn(Optional.of(scoredUser));

        Indexed<UserWithScore> globalIndex = Indexed.of(scoredUser, 10);
        Indexed<UserWithScore> clubIndex = Indexed.of(scoredUser, 1);
        when(leaderboardRepository.getGlobalRankedUserById("lb-id", "user-id-2"))
                .thenReturn(Optional.of(globalIndex));
        when(leaderboardRepository.getFilteredRankedUserById(
                        eq("lb-id"), eq("user-id-2"), any(LeaderboardFilterOptions.class)))
                .thenReturn(Optional.of(clubIndex));

        RefreshResultDto result = discordClubManager.refreshSubmissions("guild-789", "discord-111");

        assertEquals(100, result.getScore());
        assertEquals(10, result.getGlobalRank());
        assertEquals(1, result.getClubRank());
        assertEquals("Week 5", result.getLeaderboardName());
        assertEquals("Baruch Club", result.getClubName());
    }

    @Test
    void testRefreshSubmissionsWithZeroScore() throws LeaderboardException {
        DiscordClub club = createMockDiscordClub("Test Club", Tag.Rpi);
        when(discordClubRepository.getDiscordClubByGuildId("guild-123")).thenReturn(Optional.of(club));

        User mockUser = mock(User.class);
        when(mockUser.getId()).thenReturn("user-id-1");
        when(leaderboardManager.refreshUserSubmissions("discord-456")).thenReturn(mockUser);

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Week 1");
        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        UserWithScore scoredUser = mock(UserWithScore.class);
        when(scoredUser.getTotalScore()).thenReturn(0);
        when(userRepository.getUserWithScoreByIdAndLeaderboardId(
                        eq("user-id-1"), eq("leaderboard-id"), eq(UserFilterOptions.DEFAULT)))
                .thenReturn(Optional.of(scoredUser));

        Indexed<UserWithScore> globalIndex = Indexed.of(scoredUser, 50);
        Indexed<UserWithScore> clubIndex = Indexed.of(scoredUser, 20);
        when(leaderboardRepository.getGlobalRankedUserById("leaderboard-id", "user-id-1"))
                .thenReturn(Optional.of(globalIndex));
        when(leaderboardRepository.getFilteredRankedUserById(
                        eq("leaderboard-id"), eq("user-id-1"), any(LeaderboardFilterOptions.class)))
                .thenReturn(Optional.of(clubIndex));

        RefreshResultDto result = discordClubManager.refreshSubmissions("guild-123", "discord-456");

        assertEquals(0, result.getScore());
        assertEquals(50, result.getGlobalRank());
        assertEquals(20, result.getClubRank());
    }

    @Test
    void testSendAnnouncementDiscordMessageToAllClubsEmptyClubList() {
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Collections.emptyList());

        List<String> failed = discordClubManager.sendAnnouncementDiscordMessageToAllClubs("hello");

        assertTrue(failed.isEmpty());
        verifyNoInteractions(discordOutboxRepository);
    }

    @Test
    void testSendAnnouncementDiscordMessageToAllClubsSuccess() {
        DiscordClub mockClub = createMockDiscordClub("Club 1", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));

        List<String> failed = discordClubManager.sendAnnouncementDiscordMessageToAllClubs("big news");

        assertTrue(failed.isEmpty());

        DiscordOutbox message = captureMessage();
        assertEquals(Optional.of(mockClub.getId()), message.getClubId());
        assertEquals(Optional.empty(), message.getUserId());

        assertEquals("big news", message.getDescription());
        assertEquals("Announcement for Club 1", message.getTitle());
        verifyNoInteractions(jdaClient);
    }

    @Test
    void testSendAnnouncementDiscordMessageToAllClubsQueueFailureReturnsClubName() {
        DiscordClub mockClub = createMockDiscordClub("Broken Club", Tag.Rpi);
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(mockClub));

        doThrow(new RuntimeException()).when(discordOutboxRepository).createDiscordOutbox(any(DiscordOutbox.class));

        List<String> failed = discordClubManager.sendAnnouncementDiscordMessageToAllClubs("hello");

        assertEquals(List.of("Broken Club"), failed);
        assertTrue(logWatcher.list.stream().anyMatch(e -> e.getFormattedMessage()
                .contains("Error in DiscordClubManager when sending announcement to club Broken Club")));
    }

    @Test
    void testSendAnnouncementDiscordMessageToAllClubsMixedOnlyReturnsFailures() {
        DiscordClub goodClub = createMockDiscordClub("Good Club", Tag.Rpi);
        DiscordClub badClub = createMockDiscordClubWithoutMetadata("Bad Club", Tag.Baruch);
        when(badClub.getId()).thenReturn("club-id-3");
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(Arrays.asList(goodClub, badClub));

        List<String> failed = discordClubManager.sendAnnouncementDiscordMessageToAllClubs("hello");

        assertEquals(List.of("Bad Club"), failed);
        verify(discordOutboxRepository).createDiscordOutbox(any(DiscordOutbox.class));
    }

    @Test
    void testSendLeaderboardCompletedDiscordMessageQueueFailureDoesNotStopOtherClubs() {
        DiscordClub club1 = createMockDiscordClub("Club 1", Tag.Rpi);
        DiscordClub club2 = createMockDiscordClub("Club 2", Tag.Baruch);
        when(club2.getId()).thenReturn("club-id-2");
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(List.of(club1, club2));
        setupMockLeaderboardData();
        when(discordOutboxRepository.createAll(anyList()))
                .thenThrow(new RuntimeException())
                .thenReturn(1);

        discordClubManager.sendLeaderboardCompletedDiscordMessageToAllClubs();

        verify(discordOutboxRepository)
                .createAll(argThat(messages -> messages.getFirst().getClubId().equals(Optional.of("club-id-2"))));
        verify(discordOutboxRepository, times(2)).createAll(anyList());
    }

    @Test
    void testSendWeeklyLeaderboardUpdateDiscordMessageQueueFailureReturnsClubName() {
        DiscordClub badClub = createMockDiscordClub("Bad Club", Tag.Rpi);
        DiscordClub goodClub = createMockDiscordClub("Good Club", Tag.Baruch);
        when(goodClub.getId()).thenReturn("club-id-2");
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(List.of(badClub, goodClub));
        when(discordClubRepository.getDiscordClubByGuildId(anyString())).thenReturn(Optional.of(goodClub));
        setupMockLeaderboardDataWithExpiration();
        when(discordOutboxRepository.createDiscordOutbox(any(DiscordOutbox.class)))
                .thenThrow(new RuntimeException())
                .thenReturn(true);

        List<String> failed = discordClubManager.sendWeeklyLeaderboardUpdateDiscordMessageToAllClubs();

        assertEquals(List.of("Bad Club"), failed);
        verify(discordOutboxRepository)
                .createDiscordOutbox(argThat(message -> message.getClubId().equals(Optional.of("club-id-2"))));
    }

    @Test
    void testSendTestEmbedMessageToClubFailedFuture() {
        DiscordClub mockClub = createMockDiscordClub("Test Club", Tag.Rpi);
        when(jdaClient.sendEmbedWithImages(any()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Guild does not exist")));

        assertFalse(discordClubManager.sendTestEmbedMessageToClub(mockClub));
    }

    @Test
    void testSendAnnouncementDiscordMessageToAllClubsUsesOneIdPerRequest() {
        DiscordClub club1 = createMockDiscordClub("Club 1", Tag.Rpi);
        DiscordClub club2 = createMockDiscordClub("Club 2", Tag.Baruch);
        when(club1.getId()).thenReturn("club-id-1");
        when(club2.getId()).thenReturn("club-id-2");
        when(discordClubRepository.getAllActiveDiscordClubs()).thenReturn(List.of(club1, club2));

        discordClubManager.sendAnnouncementDiscordMessageToAllClubs("hello");
        discordClubManager.sendAnnouncementDiscordMessageToAllClubs("hello");

        ArgumentCaptor<DiscordOutbox> captor = ArgumentCaptor.forClass(DiscordOutbox.class);
        verify(discordOutboxRepository, times(4)).createDiscordOutbox(captor.capture());
        List<String> keys = captor.getAllValues().stream()
                .map(DiscordOutbox::getIdempotencyKey)
                .toList();
        assertTrue(keys.get(0).startsWith("announcement:"));
        assertTrue(keys.get(0).endsWith(":club-id-1"));
        assertTrue(keys.get(1).endsWith(":club-id-2"));
        // same text on the same day yields the same key, so the outbox dedupes it
        assertEquals(keys.get(0), keys.get(2));
        assertEquals(keys.get(1), keys.get(3));
    }

    private DiscordOutbox captureMessage() {
        ArgumentCaptor<DiscordOutbox> captor = ArgumentCaptor.forClass(DiscordOutbox.class);
        verify(discordOutboxRepository).createDiscordOutbox(captor.capture());
        return captor.getValue();
    }

    private List<DiscordOutbox> captureCompletedMessages() {
        ArgumentCaptor<List<DiscordOutbox>> captor = ArgumentCaptor.captor();
        verify(discordOutboxRepository).createAll(captor.capture());
        return captor.getValue();
    }

    private void assertWinnerMessage(
            final DiscordOutbox message, final DiscordClub club, final String userId, final String medal) {
        assertEquals("winner:leaderboard-id:%s:%s".formatted(club.getId(), userId), message.getIdempotencyKey());
        assertEquals(Optional.of(userId), message.getUserId());
        assertEquals(Optional.empty(), message.getClubId());
        assertTrue(message.getTitle().contains(medal));
    }

    private DiscordClub createMockDiscordClub(final String name, final Tag tag) {
        DiscordClubMetadata metadata = mock(DiscordClubMetadata.class);
        when(metadata.getGuildId()).thenReturn(Optional.of("123456789"));
        when(metadata.getLeaderboardChannelId()).thenReturn(Optional.of("987654321"));

        DiscordClub club = mock(DiscordClub.class);
        when(club.getId()).thenReturn("707b035a-078a-11f1-b78e-03f62df4519f");
        when(club.getName()).thenReturn(name);
        when(club.getTag()).thenReturn(tag);
        when(club.getDiscordClubMetadata()).thenReturn(Optional.of(metadata));

        return club;
    }

    private DiscordClub createMockDiscordClubWithoutMetadata(final String name, final Tag tag) {
        DiscordClub club = mock(DiscordClub.class);
        when(club.getName()).thenReturn(name);
        when(club.getTag()).thenReturn(tag);
        when(club.getDiscordClubMetadata()).thenReturn(Optional.empty());

        return club;
    }

    private DiscordClub createMockDiscordClubWithPartialMetadata(final String name, final Tag tag) {
        DiscordClubMetadata metadata = mock(DiscordClubMetadata.class);
        when(metadata.getGuildId()).thenReturn(Optional.of("123456789"));
        when(metadata.getLeaderboardChannelId()).thenReturn(Optional.empty());

        DiscordClub club = mock(DiscordClub.class);
        when(club.getName()).thenReturn(name);
        when(club.getTag()).thenReturn(tag);
        when(club.getDiscordClubMetadata()).thenReturn(Optional.of(metadata));

        return club;
    }

    private void setupMockLeaderboardData() {
        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy())
                .thenReturn(Optional.of(LocalDateTime.now().plusDays(7)));

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
        when(leaderboardRepository.getLeaderboardUserCountById(eq("leaderboard-id"), any()))
                .thenReturn(25);

        List<UserWithScore> mockUsers = createMockUsers();
        when(leaderboardRepository.getLeaderboardUsersById(eq("leaderboard-id"), any(LeaderboardFilterOptions.class)))
                .thenReturn(mockUsers);

        when(serverUrlUtils.getUrl()).thenReturn("http://localhost:3000");
    }

    private void setupMockLeaderboardDataWithExpiration() {
        setupMockLeaderboardData();

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy())
                .thenReturn(Optional.of(LocalDateTime.now().plusDays(7)));

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
    }

    private void setupMockLeaderboardDataWithoutExpiration() {
        setupMockLeaderboardData();

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy()).thenReturn(Optional.empty());

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
    }

    private List<UserWithScore> createMockUsers() {
        UserWithScore user1 = mock(UserWithScore.class);
        when(user1.getId()).thenReturn("user1");
        when(user1.getDiscordId()).thenReturn("discord1");
        when(user1.getTotalScore()).thenReturn(100);

        UserWithScore user2 = mock(UserWithScore.class);
        when(user2.getId()).thenReturn("user2");
        when(user2.getDiscordId()).thenReturn("discord2");
        when(user2.getTotalScore()).thenReturn(80);

        UserWithScore user3 = mock(UserWithScore.class);
        when(user3.getId()).thenReturn("user3");
        when(user3.getDiscordId()).thenReturn("discord3");
        when(user3.getTotalScore()).thenReturn(60);

        return Arrays.asList(user1, user2, user3);
    }

    private List<UserWithScore> createMockUsersWithMixedScores() {
        UserWithScore user1 = mock(UserWithScore.class);
        when(user1.getId()).thenReturn("user1");
        when(user1.getDiscordId()).thenReturn("discord1");
        when(user1.getTotalScore()).thenReturn(100);

        UserWithScore user2 = mock(UserWithScore.class);
        when(user2.getId()).thenReturn("user2");
        when(user2.getDiscordId()).thenReturn("discord2");
        when(user2.getTotalScore()).thenReturn(0);

        UserWithScore user3 = mock(UserWithScore.class);
        when(user3.getId()).thenReturn("user3");
        when(user3.getDiscordId()).thenReturn("discord3");
        when(user3.getTotalScore()).thenReturn(50);

        UserWithScore user4 = mock(UserWithScore.class);
        when(user4.getId()).thenReturn("user4");
        when(user4.getDiscordId()).thenReturn("discord4");
        when(user4.getTotalScore()).thenReturn(0);

        return Arrays.asList(user1, user2, user3, user4);
    }

    private List<UserWithScore> createMockUsersAllZeroScores() {
        UserWithScore user1 = mock(UserWithScore.class);
        when(user1.getId()).thenReturn("user1");
        when(user1.getDiscordId()).thenReturn("discord1");
        when(user1.getTotalScore()).thenReturn(0);

        UserWithScore user2 = mock(UserWithScore.class);
        when(user2.getId()).thenReturn("user2");
        when(user2.getDiscordId()).thenReturn("discord2");
        when(user2.getTotalScore()).thenReturn(0);

        UserWithScore user3 = mock(UserWithScore.class);
        when(user3.getId()).thenReturn("user3");
        when(user3.getDiscordId()).thenReturn("discord3");
        when(user3.getTotalScore()).thenReturn(0);

        return Arrays.asList(user1, user2, user3);
    }

    private void setupMockLeaderboardDataWithMixedScoreUsers() {
        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        List<UserWithScore> mockUsers = createMockUsersWithMixedScores();
        when(leaderboardRepository.getLeaderboardUsersById(eq("leaderboard-id"), any(LeaderboardFilterOptions.class)))
                .thenReturn(mockUsers);

        when(serverUrlUtils.getUrl()).thenReturn("http://localhost:3000");
    }

    private void setupMockLeaderboardDataWithAllZeroScoreUsers() {
        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        List<UserWithScore> mockUsers = createMockUsersAllZeroScores();
        when(leaderboardRepository.getLeaderboardUsersById(eq("leaderboard-id"), any(LeaderboardFilterOptions.class)))
                .thenReturn(mockUsers);

        when(serverUrlUtils.getUrl()).thenReturn("http://localhost:3000");
    }

    private void setupMockLeaderboardDataWithExpirationAndMixedScoreUsers() {
        setupMockLeaderboardDataWithMixedScoreUsers();

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy())
                .thenReturn(Optional.of(LocalDateTime.now().plusDays(7)));

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
    }

    private void setupMockLeaderboardDataWithExpirationAndAllZeroScoreUsers() {
        setupMockLeaderboardDataWithAllZeroScoreUsers();

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy())
                .thenReturn(Optional.of(LocalDateTime.now().plusDays(7)));

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
    }

    private List<UserWithScore> createMockUsersOneUser() {
        UserWithScore user1 = mock(UserWithScore.class);
        when(user1.getId()).thenReturn("user1");
        when(user1.getDiscordId()).thenReturn("discord1");
        when(user1.getTotalScore()).thenReturn(100);

        return Arrays.asList(user1);
    }

    private List<UserWithScore> createMockUsersTwoUsers() {
        UserWithScore user1 = mock(UserWithScore.class);
        when(user1.getId()).thenReturn("user1");
        when(user1.getDiscordId()).thenReturn("discord1");
        when(user1.getTotalScore()).thenReturn(100);

        UserWithScore user2 = mock(UserWithScore.class);
        when(user2.getId()).thenReturn("user2");
        when(user2.getDiscordId()).thenReturn("discord2");
        when(user2.getTotalScore()).thenReturn(80);

        return Arrays.asList(user1, user2);
    }

    private void setupMockLeaderboardDataWithOneUser() {
        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        List<UserWithScore> mockUsers = createMockUsersOneUser();
        when(leaderboardRepository.getLeaderboardUsersById(eq("leaderboard-id"), any(LeaderboardFilterOptions.class)))
                .thenReturn(mockUsers);

        when(serverUrlUtils.getUrl()).thenReturn("http://localhost:3000");
    }

    private void setupMockLeaderboardDataWithTwoUsers() {
        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));

        List<UserWithScore> mockUsers = createMockUsersTwoUsers();
        when(leaderboardRepository.getLeaderboardUsersById(eq("leaderboard-id"), any(LeaderboardFilterOptions.class)))
                .thenReturn(mockUsers);

        when(serverUrlUtils.getUrl()).thenReturn("http://localhost:3000");
    }

    private void setupMockLeaderboardDataWithExpirationAndOneUser() {
        setupMockLeaderboardDataWithOneUser();

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy())
                .thenReturn(Optional.of(LocalDateTime.now().plusDays(7)));

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
    }

    private void setupMockLeaderboardDataWithExpirationAndTwoUsers() {
        setupMockLeaderboardDataWithTwoUsers();

        Leaderboard mockLeaderboard = mock(Leaderboard.class);
        when(mockLeaderboard.getId()).thenReturn("leaderboard-id");
        when(mockLeaderboard.getName()).thenReturn("Test Leaderboard");
        when(mockLeaderboard.getShouldExpireBy())
                .thenReturn(Optional.of(LocalDateTime.now().plusDays(7)));

        when(leaderboardRepository.getRecentLeaderboardMetadata()).thenReturn(Optional.of(mockLeaderboard));
    }
}
