package de.voicecrack.voiceNationDiscord.discord;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChatListenerTest {
    @Test
    void stripsLegacyColorsAndDiscordMentionsFromMinecraftMessages() {
        String content = "§cRed&lBold &x &aGreen @Everyone @here plain<@123><@!456><@&789>";

        assertEquals("RedBold &x Green everyone here plain",
                ChatListener.sanitizeMinecraftMessage(content));
    }

    @Test
    void formatsWebhookUsernameWithPlainLuckPermsPrefix() {
        assertEquals("Owner | VoiceCrack93",
                ChatListener.formatWebhookUsername("<gold>[Owner |]</gold> §r", "VoiceCrack93"));
    }

    @Test
    void usesPlayerPrefixWhenWebhookRankIsMissing() {
        assertEquals("Player | Spielername",
                ChatListener.formatWebhookUsername("", "Spielername"));
    }
}
