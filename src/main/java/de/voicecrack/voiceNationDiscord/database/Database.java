package de.voicecrack.voiceNationDiscord.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class Database implements AutoCloseable {
    private final HikariDataSource dataSource;
    private final ExecutorService executor;
    private final CompletableFuture<Void> schemaReady;

    public Database(Path databaseFile) {
        executor = Executors.newFixedThreadPool(4, runnable -> {
            Thread thread = new Thread(runnable, "voicenation-discord-database");
            thread.setDaemon(true);
            return thread;
        });

        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("SQLite JDBC driver not found", exception);
        }

        HikariConfig config = new HikariConfig();
        config.setDriverClassName("org.sqlite.JDBC");
        config.setJdbcUrl("jdbc:sqlite:" + databaseFile.toAbsolutePath());
        config.setPoolName("VoiceNationDiscordSQLite");
        config.setMaximumPoolSize(4);
        config.setConnectionTimeout(10_000);
        config.setInitializationFailTimeout(10_000);
        config.setConnectionInitSql("PRAGMA busy_timeout=5000");
        dataSource = new HikariDataSource(config);
        schemaReady = CompletableFuture.runAsync(this::createSchema, executor);
    }

    private void createSchema() {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS linked_accounts (
                        minecraft_uuid VARCHAR(36) PRIMARY KEY,
                        minecraft_name VARCHAR(16) NOT NULL,
                        discord_id VARCHAR(20) NOT NULL UNIQUE,
                        linked_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                    )
                    """);
        } catch (SQLException exception) {
            throw new CompletionException(exception);
        }
    }

    public CompletableFuture<Optional<LinkedAccount>> findByUuid(UUID uuid) {
        return schemaReady.thenApplyAsync(ignored -> queryOne(
                "SELECT minecraft_uuid, minecraft_name, discord_id, linked_at FROM linked_accounts WHERE minecraft_uuid = ?",
                uuid.toString()), executor);
    }

    public CompletableFuture<Optional<LinkedAccount>> findByDiscordId(String discordId) {
        return schemaReady.thenApplyAsync(ignored -> queryOne(
                "SELECT minecraft_uuid, minecraft_name, discord_id, linked_at FROM linked_accounts WHERE discord_id = ?",
                discordId), executor);
    }

    private Optional<LinkedAccount> queryOne(String sql, String key) {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, key);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new LinkedAccount(
                        UUID.fromString(result.getString("minecraft_uuid")),
                        result.getString("minecraft_name"),
                        result.getString("discord_id"),
                        Instant.parse(result.getString("linked_at").replace(' ', 'T') + "Z")
                ));
            }
        } catch (SQLException exception) {
            throw new CompletionException(exception);
        }
    }

    public CompletableFuture<Boolean> linkAccount(UUID minecraftUuid, String minecraftName, String discordId) {
        return schemaReady.thenApplyAsync(ignored -> {
            String sql = "INSERT INTO linked_accounts (minecraft_uuid, minecraft_name, discord_id) VALUES (?, ?, ?)";
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, minecraftUuid.toString());
                statement.setString(2, minecraftName);
                statement.setString(3, discordId);
                statement.executeUpdate();
                return true;
            } catch (SQLException exception) {
                if (exception.getErrorCode() == 19
                        || (exception.getMessage() != null && exception.getMessage().contains("constraint failed"))) {
                    return false;
                }
                throw new CompletionException(exception);
            }
        }, executor);
    }

    public CompletableFuture<Optional<LinkedAccount>> unlinkAccount(UUID minecraftUuid) {
        return schemaReady.thenApplyAsync(ignored -> {
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                Optional<LinkedAccount> account = queryOneOnConnection(connection,
                        "SELECT minecraft_uuid, minecraft_name, discord_id, linked_at FROM linked_accounts WHERE minecraft_uuid = ?",
                        minecraftUuid.toString());
                if (account.isPresent()) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "DELETE FROM linked_accounts WHERE minecraft_uuid = ?")) {
                        statement.setString(1, minecraftUuid.toString());
                        statement.executeUpdate();
                    }
                }
                connection.commit();
                return account;
            } catch (SQLException exception) {
                throw new CompletionException(exception);
            }
        }, executor);
    }

    private Optional<LinkedAccount> queryOneOnConnection(Connection connection, String sql, String key)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, key);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return Optional.empty();
                }
                return Optional.of(new LinkedAccount(
                        UUID.fromString(result.getString("minecraft_uuid")),
                        result.getString("minecraft_name"),
                        result.getString("discord_id"),
                        Instant.parse(result.getString("linked_at").replace(' ', 'T') + "Z")
                ));
            }
        }
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        dataSource.close();
    }
}
