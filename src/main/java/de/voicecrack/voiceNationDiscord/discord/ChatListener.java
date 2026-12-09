package de.voicecrack.voiceNationDiscord.discord;

import de.voicecrack.voiceNationDiscord.config.PluginConfig;
import de.voicecrack.voiceNationDiscord.database.Database;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.Webhook;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import com.velocitypowered.api.event.player.PlayerChatEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.proxy.ProxyServer;
import org.slf4j.Logger;

import java.awt.Color;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

public final class ChatListener extends ListenerAdapter {
    private static final String WEBHOOK_NAME = "VoiceNation Chat";

    private final PluginConfig config;
    private final Database database;
    private final ProxyServer server;
    private final Supplier<JDA> jdaSupplier;
    private final Logger logger;
    private final AtomicBoolean webhookLookupStarted = new AtomicBoolean();
    private volatile Webhook chatWebhook;

    public ChatListener(PluginConfig config, Database database, ProxyServer server,
                        Supplier<JDA> jdaSupplier, Logger logger) {
        this.config = config;
        this.database = database;
        this.server = server;
        this.jdaSupplier = jdaSupplier;
        this.logger = logger;
    }

    public void initializeWebhook() {
        if (!webhookLookupStarted.compareAndSet(false, true)) {
            return;
        }
        TextChannel channel = resolveChatChannel();
        if (channel == null) {
            logger.warn("Cannot configure the Minecraft chat webhook because the chat channel is unavailable.");
            return;
        }
        if (!channel.getGuild().getSelfMember().hasPermission(channel, Permission.MANAGE_WEBHOOKS)) {
            logger.warn("Missing MANAGE_WEBHOOKS permission in channel {}; Minecraft chat will use bot messages.",
                    channel.getId());
            return;
        }

        channel.retrieveWebhooks().queue(webhooks -> {
            String botId = channel.getJDA().getSelfUser().getId();
            Webhook existing = webhooks.stream()
                    .filter(webhook -> WEBHOOK_NAME.equals(webhook.getName()))
                    .filter(webhook -> {
                        User owner = webhook.getOwnerAsUser();
                        return owner != null && owner.getId().equals(botId);
                    })
                    .findFirst()
                    .orElse(null);
            if (existing != null) {
                if (existing.getToken() == null || existing.getToken().isBlank()) {
                    logger.warn("The existing VoiceNation Chat webhook has no usable token; using bot messages.");
                    return;
                }
                chatWebhook = existing;
                logger.info("Using existing Minecraft chat webhook in channel {}.", channel.getId());
                return;
            }

            channel.createWebhook(WEBHOOK_NAME).queue(webhook -> {
                chatWebhook = webhook;
                logger.info("Created Minecraft chat webhook in channel {}.", channel.getId());
            }, error -> logger.warn("Could not create a chat webhook in channel {}; using bot messages.",
                    channel.getId(), error));
        }, error -> logger.warn("Could not retrieve webhooks in channel {}; using bot messages.",
                channel.getId(), error));
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (event.getAuthor().isBot() || event.isWebhookMessage()
                || !event.getChannel().getId().equals(config.chatChannelId())) {
            return;
        }

        String discordId = event.getAuthor().getId();
        database.findByDiscordId(discordId).whenComplete((account, error) -> {
            if (error != null) {
                logger.error("Could not check Discord chat sender {} against linked accounts.", discordId, error);
                return;
            }
            if (account.isEmpty()) {
                event.getMessage().delete().queue(
                        ignored -> { },
                        failure -> logger.warn("Could not delete message from unlinked Discord user {}.", discordId, failure));
                event.getAuthor().openPrivateChannel().flatMap(channel ->
                        channel.sendMessage(config.plainMessage("link-required"))).queue(
                        ignored -> { },
                        failure -> logger.warn("Could not DM unlinked Discord user {}.", discordId, failure));
                return;
            }

            String content = event.getMessage().getContentDisplay()
                    .replace("@everyone", "everyone")
                    .replace("@here", "here");
            if (content.length() > 2000) {
                content = content.substring(0, 2000);
            }
            Component message = Component.text("[Discord] ", NamedTextColor.BLUE)
                    .append(Component.text(account.get().minecraftName() + ": ", NamedTextColor.GRAY))
                    .append(Component.text(content, NamedTextColor.WHITE));
            server.getAllPlayers().forEach(player -> {
                player.sendMessage(Component.empty());
                player.sendMessage(message);
                player.sendMessage(Component.empty());
            });
        });
    }

    @Subscribe
    public void onPlayerChat(PlayerChatEvent event) {
        if (!event.getResult().isAllowed()) {
            return;
        }
        String content = event.getMessage();
        if (content.isBlank()) {
            return;
        }
        TextChannel channel = resolveChatChannel();
        if (channel == null) {
            return;
        }

        String sanitizedContent = content.replace("@everyone", "everyone").replace("@here", "here");
        String messageContent = sanitizedContent.length() > 4000
                ? sanitizedContent.substring(0, 4000) : sanitizedContent;
        Webhook webhook = chatWebhook;
        if (webhook != null) {
            webhook.sendMessage(messageContent)
                    .setUsername(event.getPlayer().getUsername())
                    .setAvatarUrl(avatarUrl(event))
                    .setAllowedMentions(List.of())
                    .queue(
                            ignored -> { },
                            failure -> {
                                logger.warn("Could not send Minecraft chat through the webhook; falling back to bot message.",
                                        failure);
                                chatWebhook = null;
                                sendFallbackMessage(channel, event, messageContent);
                            });
            return;
        }
        sendFallbackMessage(channel, event, messageContent);
    }

    private void sendFallbackMessage(TextChannel channel, PlayerChatEvent event, String content) {
        EmbedBuilder embed = new EmbedBuilder()
                .setAuthor(event.getPlayer().getUsername(), null,
                        avatarUrl(event))
                .setDescription(content)
                .setColor(new Color(75, 135, 220));
        channel.sendMessageEmbeds(embed.build()).setAllowedMentions(List.of()).queue(
                ignored -> { },
                failure -> logger.warn("Could not forward Minecraft chat from {} to Discord.",
                        event.getPlayer().getUsername(), failure));
    }

    private String avatarUrl(PlayerChatEvent event) {
        return "https://mc-heads.net/avatar/" + event.getPlayer().getUniqueId() + "/128";
    }

    private TextChannel resolveChatChannel() {
        if (!config.guildId().matches("\\d+") || !config.chatChannelId().matches("\\d+")) {
            return null;
        }
        JDA jda = jdaSupplier.get();
        if (jda == null || jda.getStatus() == JDA.Status.SHUTDOWN) {
            return null;
        }
        var guild = jda.getGuildById(config.guildId());
        return guild == null ? null : guild.getTextChannelById(config.chatChannelId());
    }
}
