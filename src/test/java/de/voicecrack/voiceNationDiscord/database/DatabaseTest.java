package de.voicecrack.voiceNationDiscord.database;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void enforcesUniqueLinksAndCanUnlinkAnAccount() throws Exception {
        try (Database database = new Database(temporaryDirectory.resolve("links.sqlite"))) {
            UUID firstUuid = UUID.randomUUID();
            UUID secondUuid = UUID.randomUUID();

            assertTrue(database.findByUuid(firstUuid).get(10, TimeUnit.SECONDS).isEmpty());
            assertTrue(database.linkAccount(firstUuid, "FirstPlayer", "123456789012345678")
                    .get(10, TimeUnit.SECONDS));
            assertFalse(database.linkAccount(firstUuid, "FirstPlayer", "234567890123456789")
                    .get(10, TimeUnit.SECONDS));
            assertFalse(database.linkAccount(secondUuid, "SecondPlayer", "123456789012345678")
                    .get(10, TimeUnit.SECONDS));

            LinkedAccount linked = database.findByDiscordId("123456789012345678")
                    .get(10, TimeUnit.SECONDS).orElseThrow();
            assertEquals(firstUuid, linked.minecraftUuid());
            assertEquals("FirstPlayer", linked.minecraftName());

            assertEquals(linked, database.unlinkAccount(firstUuid).get(10, TimeUnit.SECONDS).orElseThrow());
            assertTrue(database.findByUuid(firstUuid).get(10, TimeUnit.SECONDS).isEmpty());
            assertTrue(database.unlinkAccount(firstUuid).get(10, TimeUnit.SECONDS).isEmpty());
        }
    }
}
