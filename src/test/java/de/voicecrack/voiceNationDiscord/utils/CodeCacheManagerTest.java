package de.voicecrack.voiceNationDiscord.utils;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CodeCacheManagerTest {
    private static final Pattern CODE_FORMAT = Pattern.compile("[ABCDEFGHJKLMNPQRSTUVWXYZ23456789]{6}");

    @Test
    void createsSingleUseSixCharacterCodesWithoutAmbiguousCharacters() {
        CodeCacheManager cache = new CodeCacheManager(() -> 0);
        UUID playerId = UUID.randomUUID();

        CodeCacheManager.LinkCode linkCode = cache.getOrCreate(playerId, "VoicePlayer");

        assertTrue(CODE_FORMAT.matcher(linkCode.code()).matches());
        CodeCacheManager.LinkCode link = cache.consume(linkCode.code()).orElseThrow();
        assertEquals(playerId, link.playerId());
        assertEquals("VoicePlayer", link.playerName());
        assertTrue(cache.consume(linkCode.code()).isEmpty());
    }

    @Test
    void reusesAnActiveCodeAndGeneratesAnotherAfterFiveMinutes() {
        AtomicLong clock = new AtomicLong();
        CodeCacheManager cache = new CodeCacheManager(clock::get);
        UUID playerId = UUID.randomUUID();

        CodeCacheManager.LinkCode original = cache.getOrCreate(playerId, "VoicePlayer");
        assertEquals(Duration.ofMinutes(5).toNanos(), cache.remainingNanos(original));

        clock.addAndGet(Duration.ofMinutes(4).plusSeconds(59).toNanos());
        CodeCacheManager.LinkCode reused = cache.getOrCreate(playerId, "VoicePlayer");
        assertEquals(original.code(), reused.code());
        assertEquals(original.expiresAtNanos(), reused.expiresAtNanos());
        assertEquals(Duration.ofSeconds(1).toNanos(), cache.remainingNanos(reused));

        clock.addAndGet(Duration.ofSeconds(1).toNanos());
        CodeCacheManager.LinkCode renewed = cache.getOrCreate(playerId, "VoicePlayer");
        assertNotEquals(original.expiresAtNanos(), renewed.expiresAtNanos());
        assertEquals(clock.get() + Duration.ofMinutes(5).toNanos(), renewed.expiresAtNanos());
    }

    @Test
    void expiredCodesAreRemovedByCleanup() {
        AtomicLong clock = new AtomicLong();
        CodeCacheManager cache = new CodeCacheManager(clock::get);
        CodeCacheManager.LinkCode linkCode = cache.getOrCreate(UUID.randomUUID(), "VoicePlayer");

        clock.addAndGet(Duration.ofMinutes(5).toNanos());
        cache.cleanExpired();

        assertTrue(cache.consume(linkCode.code()).isEmpty());
    }
}
