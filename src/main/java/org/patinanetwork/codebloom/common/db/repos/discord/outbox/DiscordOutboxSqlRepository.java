package org.patinanetwork.codebloom.common.db.repos.discord.outbox;

import io.micrometer.core.annotation.Timed;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutbox;
import org.patinanetwork.codebloom.common.db.models.discord.DiscordOutboxStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@Timed(value = "repository.execution")
public class DiscordOutboxSqlRepository implements DiscordOutboxRepository {

    private static final RowMapper<DiscordOutbox> ROW_MAPPER = (rs, rowNum) -> DiscordOutbox.builder()
            .id(rs.getString("id"))
            .idempotencyKey(rs.getString("idempotencyKey"))
            .clubId(Optional.ofNullable(rs.getString("clubId")))
            .userId(Optional.ofNullable(rs.getString("userId")))
            .title(rs.getString("title"))
            .description(rs.getString("description"))
            .footerText(Optional.ofNullable(rs.getString("footerText")))
            .footerIcon(Optional.ofNullable(rs.getString("footerIcon")))
            .color(rs.getInt("color"))
            .status(DiscordOutboxStatus.valueOf(rs.getString("status")))
            .attempts(rs.getInt("attempts"))
            .nextAttemptAt(rs.getObject("nextAttemptAt", OffsetDateTime.class))
            .claimedAt(Optional.ofNullable(rs.getObject("claimedAt", OffsetDateTime.class)))
            .sentAt(Optional.ofNullable(rs.getObject("sentAt", OffsetDateTime.class)))
            .discordMessageId(Optional.ofNullable(rs.getString("discordMessageId")))
            .lastError(Optional.ofNullable(rs.getString("lastError")))
            .createdAt(rs.getObject("createdAt", OffsetDateTime.class))
            .build();

    private final JdbcClient jdbcClient;

    public DiscordOutboxSqlRepository(final JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public boolean createDiscordOutbox(final DiscordOutbox message) {
        String sql = """
            INSERT INTO "DiscordOutbox"
                (id, "idempotencyKey", "clubId", "userId", title, description,
                 "footerText", "footerIcon", color, "nextAttemptAt")
            VALUES
                (:id, :idempotencyKey, :clubId, :userId, :title, :description,
                 :footerText, :footerIcon, :color, :nextAttemptAt)
            ON CONFLICT ("idempotencyKey") DO NOTHING
            RETURNING "createdAt"
            """;

        UUID id = UUID.randomUUID();

        Optional<OffsetDateTime> createdAt = jdbcClient
                .sql(sql)
                .param("id", id)
                .param("idempotencyKey", message.getIdempotencyKey())
                .param("clubId", message.getClubId().map(UUID::fromString).orElse(null))
                .param("userId", message.getUserId().map(UUID::fromString).orElse(null))
                .param("title", message.getTitle())
                .param("description", message.getDescription())
                .param("footerText", message.getFooterText().orElse(null))
                .param("footerIcon", message.getFooterIcon().orElse(null))
                .param("color", message.getColor())
                .param("nextAttemptAt", message.getNextAttemptAt())
                .query((rs, rowNum) -> rs.getObject("createdAt", OffsetDateTime.class))
                .optional();

        if (createdAt.isEmpty()) {
            return false;
        }

        message.setId(id.toString());
        message.setCreatedAt(createdAt.get());
        return true;
    }

    @Override
    public Optional<DiscordOutbox> findDiscordOutboxById(final String id) {
        return jdbcClient
                .sql("""
                    SELECT * FROM "DiscordOutbox" WHERE id = :id
                    """)
                .param("id", UUID.fromString(id))
                .query(ROW_MAPPER)
                .optional();
    }

    @Override
    public boolean deleteDiscordOutboxById(final String id) {
        return jdbcClient.sql("""
                    DELETE FROM "DiscordOutbox" WHERE id = :id
                    """).param("id", UUID.fromString(id)).update() == 1;
    }
}
