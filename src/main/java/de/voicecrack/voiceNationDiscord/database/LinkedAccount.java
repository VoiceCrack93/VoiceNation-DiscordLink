package de.voicecrack.voiceNationDiscord.database;

import java.time.Instant;
import java.util.UUID;

public record LinkedAccount(UUID minecraftUuid, String minecraftName, String discordId, Instant linkedAt) {
}
