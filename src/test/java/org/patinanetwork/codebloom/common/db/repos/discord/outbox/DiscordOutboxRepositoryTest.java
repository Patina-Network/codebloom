package org.patinanetwork.codebloom.common.db.repos.discord.outbox;

import static org.junit.jupiter.api.Assertions.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestMethodOrder;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordClub;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutboxStatus;
import org.patinanetwork.codebloom.common.db.models.usertag.Tag;
import org.patinanetwork.codebloom.common.db.repos.BaseRepositoryTest;
import org.patinanetwork.codebloom.common.db.repos.discord.club.DiscordClubRepository;
import org.patinanetwork.codebloom.common.time.StandardizedOffsetDateTime;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "codebloom.scheduling.enabled=false")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@TestMethodOrder(OrderAnnotation.class)
public class DiscordOutboxRepositoryTest extends BaseRepositoryTest {

    private final DiscordOutboxRepository outboxRepo;
    private final DiscordClubRepository clubRepo;
    private DiscordClub club;

    @Autowired
    public DiscordOutboxRepositoryTest(final DiscordOutboxRepository outboxRepo, final DiscordClubRepository clubRepo) {
        this.outboxRepo = outboxRepo;
        this.clubRepo = clubRepo;
    }

    @BeforeAll
    public void createDiscordClub() {
        long timestamp = System.currentTimeMillis();

        club = DiscordClub.builder()
                .name("Test Discord Outbox")
                .description(Optional.of("Integration test Discord Outbox at " + timestamp))
                .tag(Tag.Nyu)
                .build();
        clubRepo.createDiscordClub(club);
    }

    @AfterAll
    public void deleteDiscordClub() {
        assertTrue(clubRepo.deleteDiscordClubById(club.getId()), "Failed to delete test discord Outbox.");
    }

    private DiscordOutbox newMessage() {
        return DiscordOutbox.builder()
                .idempotencyKey(UUID.randomUUID().toString())
                .clubId(Optional.of(club.getId()))
                .title("Title")
                .description("Description")
                .color(1)
                .build();
    }

    private DiscordOutbox createAndClaimMessage() {
        DiscordOutbox message = newMessage();
        message.setNextAttemptAt(StandardizedOffsetDateTime.now().minusWeeks(1));
        assertTrue(outboxRepo.createDiscordOutbox(message));
        assertNotNull(message.getId());

        DiscordOutbox claimed = outboxRepo.claimBatch(1).get(0);
        assertEquals(message.getId(), claimed.getId());
        return claimed;
    }

    @Test
    @Order(1)
    void testCreate() {
        DiscordOutbox message = newMessage();
        assertTrue(outboxRepo.createDiscordOutbox(message));
        assertTrue(outboxRepo.findDiscordOutboxById(message.getId()).isPresent());
        assertEquals(message, outboxRepo.findDiscordOutboxById(message.getId()).get());
    }

    @Test
    @Order(2)
    void testDuplicateKeyIsIgnored() {
        DiscordOutbox first = newMessage();
        DiscordOutbox second = newMessage();
        second.setIdempotencyKey(first.getIdempotencyKey());

        assertTrue(outboxRepo.createDiscordOutbox(first));
        assertFalse(outboxRepo.createDiscordOutbox(second));
        assertNull(second.getId());
    }

    @Test
    @Order(3)
    void testNoTarget() {
        DiscordOutbox message = newMessage();
        message.setClubId(Optional.empty());

        var thrown = assertThrows(DataIntegrityViolationException.class, () -> outboxRepo.createDiscordOutbox(message));
        assertTrue(thrown.getMessage().contains("DiscordOutbox_one_target"));
    }

    @Test
    @Order(4)
    void testClubAndUser() {
        DiscordOutbox message = newMessage();
        message.setUserId(Optional.of(UUID.randomUUID().toString()));
        var thrown = assertThrows(DataIntegrityViolationException.class, () -> outboxRepo.createDiscordOutbox(message));
        assertTrue(thrown.getMessage().contains("DiscordOutbox_one_target"));
    }

    @Test
    @Order(5)
    void testUnknownId() {
        assertTrue(
                outboxRepo.findDiscordOutboxById(UUID.randomUUID().toString()).isEmpty());
    }

    @Test
    @Order(6)
    void testDelete() {
        DiscordOutbox message = newMessage();
        assertTrue(outboxRepo.createDiscordOutbox(message));
        assertNotNull(message.getId());

        assertTrue(outboxRepo.deleteDiscordOutboxById(message.getId()));
        assertFalse(outboxRepo.deleteDiscordOutboxById(message.getId()));
    }

    @Test
    @Order(7)
    @Transactional
    void testBatchClaim() {
        DiscordOutbox claimed = createAndClaimMessage();

        assertEquals(DiscordOutboxStatus.SENDING, claimed.getStatus());
        assertEquals(1, claimed.getAttempts());
        assertTrue(claimed.getClaimedAt().isPresent());
        assertTrue(outboxRepo.claimBatch(1).stream()
                .noneMatch(other -> other.getId().equals(claimed.getId())));
    }

    @Test
    @Order(8)
    @Transactional
    void testMarkSent() {
        DiscordOutbox claimed = createAndClaimMessage();
        assertFalse(outboxRepo.markSent(claimed.getId(), claimed.getAttempts() + 1, "1"));
        assertTrue(outboxRepo.markSent(claimed.getId(), claimed.getAttempts(), "1"));
        assertFalse(outboxRepo.markFailed(claimed.getId(), claimed.getAttempts(), "late"));

        DiscordOutbox saved = outboxRepo.findDiscordOutboxById(claimed.getId()).orElseThrow();
        assertEquals(DiscordOutboxStatus.SENT, saved.getStatus());
        assertEquals(Optional.of("1"), saved.getDiscordMessageId());
        assertTrue(saved.getSentAt().isPresent());
    }

    @Test
    @Order(9)
    @Transactional
    void testMarkForRetry() {
        OffsetDateTime next = StandardizedOffsetDateTime.now().plusMinutes(1);
        DiscordOutbox claimed = createAndClaimMessage();
        assertFalse(outboxRepo.markForRetry(claimed.getId(), claimed.getAttempts() + 1, "test error", next));
        assertTrue(outboxRepo.markForRetry(claimed.getId(), claimed.getAttempts(), "test error", next));
        assertFalse(outboxRepo.markFailed(claimed.getId(), claimed.getAttempts(), "late"));

        DiscordOutbox saved = outboxRepo.findDiscordOutboxById(claimed.getId()).orElseThrow();
        assertEquals(DiscordOutboxStatus.PENDING, saved.getStatus());
        assertEquals(Optional.of("test error"), saved.getLastError());
        assertEquals(next, saved.getNextAttemptAt());
        assertTrue(saved.getClaimedAt().isEmpty());
    }

    @Test
    @Order(10)
    @Transactional
    void testMarkFailed() {
        DiscordOutbox claimed = createAndClaimMessage();
        assertFalse(outboxRepo.markFailed(claimed.getId(), claimed.getAttempts() + 1, "Test error"));
        assertTrue(outboxRepo.markFailed(claimed.getId(), claimed.getAttempts(), "Test error"));
        assertFalse(outboxRepo.markSent(claimed.getId(), claimed.getAttempts(), "late"));

        DiscordOutbox saved = outboxRepo.findDiscordOutboxById(claimed.getId()).orElseThrow();
        assertEquals(DiscordOutboxStatus.FAILED, saved.getStatus());
        assertTrue(saved.getDiscordMessageId().isEmpty());
        assertEquals(Optional.of("Test error"), saved.getLastError());
        assertTrue(saved.getSentAt().isEmpty());
        assertTrue(saved.getClaimedAt().isEmpty());
    }

    @Test
    @Order(11)
    @Transactional
    void testRecoverStale() {
        DiscordOutbox claimed = createAndClaimMessage();
        outboxRepo.recoverStale(StandardizedOffsetDateTime.now().plusMinutes(1), 2);

        DiscordOutbox saved = outboxRepo.findDiscordOutboxById(claimed.getId()).orElseThrow();
        assertEquals(DiscordOutboxStatus.PENDING, saved.getStatus());
        assertEquals(Optional.of("Stale message recovery"), saved.getLastError());
        assertEquals(1, saved.getAttempts());
        assertTrue(saved.getClaimedAt().isEmpty());
    }

    @Test
    @Order(12)
    @Transactional
    void testRecoverStaleMaxAttempts() {
        DiscordOutbox claimed = createAndClaimMessage();
        outboxRepo.recoverStale(StandardizedOffsetDateTime.now().plusMinutes(1), 1);

        DiscordOutbox saved = outboxRepo.findDiscordOutboxById(claimed.getId()).orElseThrow();
        assertEquals(DiscordOutboxStatus.FAILED, saved.getStatus());
        assertEquals(1, saved.getAttempts());
    }

    @Test
    @Order(13)
    @Transactional
    void testRecoverStaleNoStale() {
        DiscordOutbox claimed = createAndClaimMessage();
        outboxRepo.recoverStale(StandardizedOffsetDateTime.now().minusMinutes(1), 2);

        DiscordOutbox saved = outboxRepo.findDiscordOutboxById(claimed.getId()).orElseThrow();
        assertEquals(DiscordOutboxStatus.SENDING, saved.getStatus());
        assertEquals(1, saved.getAttempts());
    }

    @Test
    @Order(14)
    @Transactional
    void testCreateAll() {
        List<DiscordOutbox> messages = List.of(newMessage(), newMessage(), newMessage());
        assertEquals(messages.size(), outboxRepo.createAll(messages));

        for (DiscordOutbox message : messages) {
            assertNotNull(message.getId());
            assertTrue(outboxRepo.findDiscordOutboxById(message.getId()).isPresent());
        }
    }

    @Test
    @Order(15)
    void testCreateAllRollsBack() {
        DiscordOutbox valid = newMessage();
        DiscordOutbox invalid = newMessage();
        invalid.setClubId(Optional.empty());

        assertThrows(DataIntegrityViolationException.class, () -> outboxRepo.createAll(List.of(valid, invalid)));
        assertTrue(outboxRepo.findDiscordOutboxById(valid.getId()).isEmpty());
    }

    @Test
    @Order(16)
    @Transactional
    void testFutureMessageIsNotClaimed() {
        DiscordOutbox message = newMessage();
        message.setNextAttemptAt(StandardizedOffsetDateTime.now().plusDays(1));
        assertTrue(outboxRepo.createDiscordOutbox(message));

        assertTrue(outboxRepo.claimBatch(100).stream()
                .noneMatch(other -> other.getId().equals(message.getId())));
    }
}
