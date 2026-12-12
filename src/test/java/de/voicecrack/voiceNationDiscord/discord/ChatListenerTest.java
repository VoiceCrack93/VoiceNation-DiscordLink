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
}
