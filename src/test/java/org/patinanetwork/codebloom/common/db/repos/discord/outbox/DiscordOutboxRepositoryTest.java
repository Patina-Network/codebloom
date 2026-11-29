package org.patinanetwork.codebloom.common.db.repos.discord.outbox;

import static org.junit.jupiter.api.Assertions.*;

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
import org.patinanetwork.codebloom.common.db.models.usertag.Tag;
import org.patinanetwork.codebloom.common.db.repos.BaseRepositoryTest;
import org.patinanetwork.codebloom.common.db.repos.discord.club.DiscordClubRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

@SpringBootTest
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
}
