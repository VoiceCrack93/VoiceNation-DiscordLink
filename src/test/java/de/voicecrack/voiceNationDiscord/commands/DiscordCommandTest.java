package de.voicecrack.voiceNationDiscord.commands;

import com.velocitypowered.api.command.CommandSource;
import com.velocitypowered.api.command.SimpleCommand;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class DiscordCommandTest {
    private static final List<String> ADMIN_SUGGESTIONS =
            List.of("link", "unlink", "panel");

    @Test
    void suggestsAllSubcommandsBeforeAnyArgumentIsTyped() {
        DiscordCommand command = new DiscordCommand(null, null, null, null, null);

        assertEquals(ADMIN_SUGGESTIONS, command.suggest(invocation(true)));
        assertEquals(ADMIN_SUGGESTIONS, command.suggest(invocation(true, "")));
        assertEquals(List.of(), command.suggest(invocation(true, "setuppanel")));
        assertDoesNotThrow(() -> command.execute(invocation(true, "setuppanel")));
        assertEquals(List.of("link", "unlink"), command.suggest(invocation(false)));
    }

    private SimpleCommand.Invocation invocation(boolean admin, String... arguments) {
        CommandSource source = (CommandSource) Proxy.newProxyInstance(
                CommandSource.class.getClassLoader(),
                new Class<?>[]{CommandSource.class},
                (proxy, method, values) -> {
                    if (method.getName().equals("hasPermission")) {
                        return admin;
                    }
                    return null;
                });
        return (SimpleCommand.Invocation) Proxy.newProxyInstance(
                SimpleCommand.Invocation.class.getClassLoader(),
                new Class<?>[]{SimpleCommand.Invocation.class},
                (proxy, method, values) -> switch (method.getName()) {
                    case "source" -> source;
                    case "arguments" -> arguments;
                    case "alias" -> "discord";
                    default -> null;
                });
    }
}
