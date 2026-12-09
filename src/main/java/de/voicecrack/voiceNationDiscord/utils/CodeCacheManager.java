package de.voicecrack.voiceNationDiscord.utils;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

public final class CodeCacheManager {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final long VALIDITY_NANOS = Duration.ofMinutes(5).toNanos();

    private final SecureRandom random = new SecureRandom();
    private final LongSupplier nanoTime;
    private final ConcurrentHashMap<String, LinkCode> codes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, String> codeByPlayer = new ConcurrentHashMap<>();

    public CodeCacheManager() {
        this(System::nanoTime);
    }

    CodeCacheManager(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    public synchronized LinkCode getOrCreate(UUID playerId, String playerName) {
        String currentCode = codeByPlayer.get(playerId);
        if (currentCode != null) {
            LinkCode current = codes.get(currentCode);
            if (current != null && nanoTime.getAsLong() - current.expiresAtNanos() < 0) {
                return current;
            }
            codeByPlayer.remove(playerId, currentCode);
            if (current != null) {
                codes.remove(currentCode, current);
            }
        }

        while (true) {
            String code = generateCode();
            LinkCode linkCode = new LinkCode(code, playerId, playerName,
                    nanoTime.getAsLong() + VALIDITY_NANOS);
            if (codes.putIfAbsent(code, linkCode) == null) {
                codeByPlayer.put(playerId, code);
                return linkCode;
            }
        }
    }

    private String generateCode() {
        StringBuilder code = new StringBuilder(6);
        for (int index = 0; index < 6; index++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    public synchronized Optional<LinkCode> consume(String code) {
        String normalizedCode = code.toUpperCase();
        LinkCode linkCode = codes.remove(normalizedCode);
        if (linkCode == null) {
            return Optional.empty();
        }
        codeByPlayer.remove(linkCode.playerId(), normalizedCode);
        if (nanoTime.getAsLong() - linkCode.expiresAtNanos() >= 0) {
            return Optional.empty();
        }
        return Optional.of(linkCode);
    }

    public synchronized void removeForPlayer(UUID playerId) {
        String code = codeByPlayer.remove(playerId);
        if (code != null) {
            codes.remove(code);
        }
    }

    public synchronized void cleanExpired() {
        long now = nanoTime.getAsLong();
        codes.forEach((code, linkCode) -> {
            if (now - linkCode.expiresAtNanos() >= 0 && codes.remove(code, linkCode)) {
                codeByPlayer.remove(linkCode.playerId(), code);
            }
        });
    }

    public long remainingNanos(LinkCode linkCode) {
        return Math.max(0, linkCode.expiresAtNanos() - nanoTime.getAsLong());
    }

    public record LinkCode(String code, UUID playerId, String playerName, long expiresAtNanos) {
    }
}
