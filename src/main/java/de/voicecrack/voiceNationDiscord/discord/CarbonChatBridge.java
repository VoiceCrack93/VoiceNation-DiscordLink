package de.voicecrack.voiceNationDiscord.discord;

import net.draycia.carbon.api.CarbonChatProvider;
import net.draycia.carbon.api.event.CarbonEventSubscription;
import net.draycia.carbon.api.event.events.CarbonChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class CarbonChatBridge implements AutoCloseable {
    private final CarbonEventSubscription<CarbonChatEvent> subscription;

    public CarbonChatBridge(ChatListener chatListener) {
        subscription = CarbonChatProvider.carbonChat().eventHandler()
                .subscribe(CarbonChatEvent.class, event -> {
                    if (event.chatChannel() == null
                            || !event.chatChannel().key().asString().equals("carbon:global")) {
                        return;
                    }
                    String content = PlainTextComponentSerializer.plainText().serialize(event.message());
                    chatListener.onCarbonChatMessage(
                            event.sender().uuid(),
                            event.sender().username(),
                            content);
                });
    }

    @Override
    public void close() {
        subscription.dispose();
    }
}
