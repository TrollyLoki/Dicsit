package net.trollyloki.dicsit.interactions;

import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.container.ContainerChildComponent;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.entities.emoji.Emoji;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.interactions.components.ComponentInteraction;
import net.trollyloki.dicsit.InteractionUtils;
import net.trollyloki.dicsit.Server;
import net.trollyloki.jicsit.save.Session;
import net.trollyloki.jicsit.server.https.*;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static net.trollyloki.dicsit.FormattingUtils.*;
import static net.trollyloki.dicsit.InteractionListener.buildId;
import static net.trollyloki.dicsit.InteractionUtils.*;
import static net.trollyloki.dicsit.LoggingUtils.serverNameForLog;
import static net.trollyloki.dicsit.LoggingUtils.withMDC;

@NullMarked
public final class ServerOptionsInteractions {
    private ServerOptionsInteractions() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(ServerOptionsInteractions.class);

    public static final String
            SERVER_OPTIONS_BUTTON_ID = "server-options",
            SET_SERVER_OPTION_COMPONENT_ID = "set-server-option",
            AUTOLOAD_SESSION_NAME_SELECT_ID = "autoload-session-name";

    private static final Emoji INFO_EMOJI = Emoji.fromUnicode("ℹ️");
    private static final Emoji RELOAD_EMOJI = Emoji.fromUnicode("🔄");

    private static StringSelectMenu autoloadSessionNameSelectMenu(String serverIdString, @Nullable ServerSessions sessions, ServerGameState gameState, boolean enabled) {
        String customId = buildId(AUTOLOAD_SESSION_NAME_SELECT_ID, serverIdString);
        StringSelectMenu.Builder selectMenu = StringSelectMenu.create(customId);

        List<String> sessionNames = new ArrayList<>();

        if (sessions != null) {
            for (Session session : sessions.sessions()) {
                sessionNames.add(session.sessionName());
            }
        }

        String current = gameState.autoLoadSessionName();
        if (!current.isEmpty() && !sessionNames.contains(current)) {
            sessionNames.addFirst(current);
        }

        if (sessionNames.isEmpty()) {
            selectMenu.addOption("null", "null").setDisabled(true);
            selectMenu.setPlaceholder("Server has no sessions");
        } else {
            int count = 0;
            for (String sessionName : sessionNames) {
                if (count == StringSelectMenu.OPTIONS_MAX_AMOUNT) {
                    LOGGER.warn("Truncated session name select options from {} to {}", sessionNames.size(), count);
                    break;
                }
                selectMenu.addOption(sessionName, sessionName);
                count++;
            }
            selectMenu.setPlaceholder("Select a session").setDefaultValues(current);
        }

        selectMenu.setDisabled(!enabled);
        return selectMenu.build();
    }

    private static final String AUTOLOAD_SESSION_NAME = "Auto-Load Session Name";

    private static String getOptionName(String key) {
        return switch (key) {
            case ServerOptions.AUTO_PAUSE -> "Auto Pause";
            case ServerOptions.AUTO_SAVE_ON_DISCONNECT -> "Auto-Save on Player Disconnect";
            case ServerOptions.AUTOSAVE_INTERVAL -> "Autosave Interval";
            case ServerOptions.SERVER_RESTART_SCHEDULE -> "Server Restart Schedule";
            case ServerOptions.SEND_CRASH_REPORTS -> "Send Crash Reports";
            case ServerOptions.SEND_GAMEPLAY_DATA -> "Send Gameplay Data";
            case ServerOptions.NETWORK_QUALITY -> "Network Quality";
            case ServerOptions.ENABLE_SEASONAL_EVENTS -> "Seasonal Events";
            case ServerOptions.WEATHER_PRESET -> "Weather Preset";
            default -> "Unknown";
        };
    }

    private static final String[] NETWORK_QUALITIES = {"Low", "Medium", "High", "Ultra"};
    private static final String[] WEATHER_PRESETS = {"Default", "Dry", "Wet", "The Great MASSAGE-2 (AB)b", "Clear", "Raining Kittens and Puppies", "Extreme"};

    private static boolean isPending(ServerOptions options, String key) {
        boolean pending = options.pending().containsKey(key);

        if (!pending && key.equalsIgnoreCase(ServerOptions.ENABLE_SEASONAL_EVENTS)) {
            //noinspection deprecation: support servers that are still using the old seasonal events option
            return options.pending().containsKey(ServerOptions.DISABLE_SEASONAL_EVENTS);
        }

        return pending;
    }

    private static @Nullable String getPendingOrCurrentValue(ServerOptions options, String key) {
        String current = options.pending().get(key);
        if (current == null) {
            current = options.current().get(key);
        }

        if (current == null && key.equals(ServerOptions.ENABLE_SEASONAL_EVENTS)) {
            //noinspection deprecation: support servers that are still using the old seasonal events option
            String invertedValue = getPendingOrCurrentValue(options, ServerOptions.DISABLE_SEASONAL_EVENTS);
            return "true".equalsIgnoreCase(invertedValue) ? "False" : "True";
        }

        return current;
    }

    private static @Nullable Integer getPendingOrCurrentInteger(ServerOptions options, String key) {
        String value = getPendingOrCurrentValue(options, key);
        if (value == null) return null;
        return (int) Float.parseFloat(value);
    }

    private static StringSelectMenu valueSelectMenu(String serverIdString, ServerOptions options, String key, String[] values, boolean enabled) {
        String current = getPendingOrCurrentValue(options, key);

        String customId = buildId(SET_SERVER_OPTION_COMPONENT_ID, serverIdString, key);
        StringSelectMenu.Builder selectMenu = StringSelectMenu.create(customId);
        for (int i = 0; i < values.length; i++) {
            selectMenu.addOption(values[i], Integer.toString(i));
        }

        if (current != null) {
            selectMenu.setDefaultValues(current);
        }

        selectMenu.setDisabled(!enabled);
        return selectMenu.build();
    }

    private static String formatInterval(int totalSeconds) {
        if (totalSeconds <= 0) return "Off";
        else return formatDuration(totalSeconds);
    }

    private static final int[] AUTOSAVE_INTERVAL_OPTIONS;

    static {
        ArrayList<Integer> options = new ArrayList<>(StringSelectMenu.OPTIONS_MAX_AMOUNT - 1);
        int seconds = 0;

        // 5-minute intervals up to an hour
        for (; seconds < 60 * 60; seconds += 5 * 60) options.add(seconds);

        // 15-minute intervals up to 2 hours
        for (; seconds < 2 * 60 * 60; seconds += 15 * 60) options.add(seconds);

        // 30-minute intervals up to 4 hours
        for (; seconds < 4 * 60 * 60; seconds += 30 * 60) options.add(seconds);
        options.add(seconds);

        // finally whole hour intervals
        options.add(5 * 60 * 60);
        options.add(6 * 60 * 60);
        options.add(8 * 60 * 60);

        AUTOSAVE_INTERVAL_OPTIONS = new int[options.size()];
        for (int i = 0; i < options.size(); i++) {
            AUTOSAVE_INTERVAL_OPTIONS[i] = options.get(i);
        }
    }

    private static StringSelectMenu autosaveIntervalSelectMenu(String serverIdString, ServerOptions options, boolean enabled) {
        Integer current = getPendingOrCurrentInteger(options, ServerOptions.AUTOSAVE_INTERVAL);

        String customId = buildId(SET_SERVER_OPTION_COMPONENT_ID, serverIdString, ServerOptions.AUTOSAVE_INTERVAL);
        return createIntSelectMenu(customId, ServerOptionsInteractions::formatInterval, current, AUTOSAVE_INTERVAL_OPTIONS).withDisabled(!enabled);
    }

    private static String formatRestartTime(int minutes) {
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }

    private static final int[] RESTART_SCHEDULE_OPTIONS;

    static {
        // An option for each hour (01:00 to 24:00)
        RESTART_SCHEDULE_OPTIONS = new int[24];
        for (int i = 0; i < RESTART_SCHEDULE_OPTIONS.length; i++) {
            RESTART_SCHEDULE_OPTIONS[i] = (i + 1) * 60;
        }
    }

    private static StringSelectMenu restartScheduleSelectMenu(String serverIdString, ServerOptions options, boolean enabled) {
        Integer current = getPendingOrCurrentInteger(options, ServerOptions.SERVER_RESTART_SCHEDULE);

        String customId = buildId(SET_SERVER_OPTION_COMPONENT_ID, serverIdString, ServerOptions.SERVER_RESTART_SCHEDULE);
        return createIntSelectMenu(customId, ServerOptionsInteractions::formatRestartTime, current, RESTART_SCHEDULE_OPTIONS).withDisabled(!enabled);
    }

    private static Button booleanButton(String serverIdString, ServerOptions options, String key, boolean enabled) {
        String value;
        Emoji emoji;
        if ("true".equalsIgnoreCase(getPendingOrCurrentValue(options, key))) {
            value = "false";
            emoji = CHECKBOX_CHECKED_EMOJI;
        } else {
            value = "true";
            emoji = CHECKBOX_EMPTY_EMOJI;
        }

        if (isPending(options, key)) {
            emoji = RELOAD_EMOJI;
        }

        return Button.secondary(buildId(SET_SERVER_OPTION_COMPONENT_ID, serverIdString, key, value), getOptionName(key))
                .withEmoji(emoji).withDisabled(!enabled);
    }

    private static TextDisplay labelText(ServerOptions options, String key) {
        String string = getOptionName(key);
        if (isPending(options, key)) {
            string = RELOAD_EMOJI.getFormatted() + " " + string;
        }
        return TextDisplay.of(string);
    }

    private record OptionsInfo(ServerOptions options, @Nullable ServerSessions sessions, ServerGameState gameState) {
        static OptionsInfo get(HttpsApi httpsApi) {
            ServerOptions options = httpsApi.getServerOptions();
            ServerSessions sessions = httpsApi.getPrivilegeLevel() != PrivilegeLevel.CLIENT ? httpsApi.enumerateSessions() : null;
            ServerGameState gameState = httpsApi.queryServerState();
            return new OptionsInfo(options, sessions, gameState);
        }
    }

    private static Container optionsContainer(String serverIdString, Server server, OptionsInfo optionsInfo) {
        List<ContainerChildComponent> components = new ArrayList<>(21);

        String header = "# Server Options\n## " + escapedServerName(server.getName());
        if (!server.hasToken()) {
            header += "\n" + INFO_EMOJI.getFormatted() + " Authenticate to change server options.";
        }
        components.add(TextDisplay.of(header));
        components.add(Separator.createDivider(Separator.Spacing.SMALL));

        components.add(TextDisplay.of("### Dedicated Server"));
        components.add(TextDisplay.of(AUTOLOAD_SESSION_NAME));
        components.add(ActionRow.of(autoloadSessionNameSelectMenu(serverIdString, optionsInfo.sessions, optionsInfo.gameState, server.hasToken())));
        components.add(ActionRow.of(
                booleanButton(serverIdString, optionsInfo.options, ServerOptions.AUTO_PAUSE, server.hasToken()),
                booleanButton(serverIdString, optionsInfo.options, ServerOptions.AUTO_SAVE_ON_DISCONNECT, server.hasToken())
        ));

        components.add(TextDisplay.of("### Gameplay"));
        components.add(labelText(optionsInfo.options, ServerOptions.AUTOSAVE_INTERVAL));
        components.add(ActionRow.of(autosaveIntervalSelectMenu(serverIdString, optionsInfo.options, server.hasToken())));
        components.add(labelText(optionsInfo.options, ServerOptions.SERVER_RESTART_SCHEDULE));
        components.add(ActionRow.of(restartScheduleSelectMenu(serverIdString, optionsInfo.options, server.hasToken())));
        components.add(ActionRow.of(
                booleanButton(serverIdString, optionsInfo.options, ServerOptions.SEND_CRASH_REPORTS, server.hasToken()),
                booleanButton(serverIdString, optionsInfo.options, ServerOptions.SEND_GAMEPLAY_DATA, server.hasToken())
        ));
        components.add(labelText(optionsInfo.options, ServerOptions.NETWORK_QUALITY));
        components.add(ActionRow.of(valueSelectMenu(serverIdString, optionsInfo.options, ServerOptions.NETWORK_QUALITY, NETWORK_QUALITIES, server.hasToken())));
        components.add(ActionRow.of(
                booleanButton(serverIdString, optionsInfo.options, ServerOptions.ENABLE_SEASONAL_EVENTS, server.hasToken())
        ));
        components.add(TextDisplay.of("### World"));
        components.add(labelText(optionsInfo.options, ServerOptions.WEATHER_PRESET));
        components.add(ActionRow.of(valueSelectMenu(serverIdString, optionsInfo.options, ServerOptions.WEATHER_PRESET, WEATHER_PRESETS, server.hasToken())));

        if (!optionsInfo.options.pending().isEmpty()) {
            components.add(Separator.createDivider(Separator.Spacing.SMALL));
            components.add(TextDisplay.of(RELOAD_EMOJI.getFormatted() + " Some changes require a reload or restart to be applied"));
            if (server.hasToken()) {
                components.add(ActionRow.of(
                        Button.primary(buildId(ReloadInteractions.RELOAD_BUTTON_ID, serverIdString), "Reload Session"),
                        Button.secondary(buildId(ReloadInteractions.RESTART_BUTTON_ID, serverIdString), "Restart Server")
                ));
            }
        }

        return Container.of(components);
    }

    public static void onServerOptionsButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        event.deferReply(true).queue();

        requestAsyncWithMDC(server, "get server options for", httpsApi -> {
            autoAuthenticate(httpsApi, server.getName());
            return OptionsInfo.get(httpsApi);
        }).thenAcceptAsync(withMDC(optionsInfo -> {

            event.getHook().editOriginalComponents(optionsContainer(serverIdString, server, optionsInfo))
                    .useComponentsV2().queue();

        })).exceptionallyAsync(withMDC(throwable -> {
            event.getHook().editOriginal(InteractionUtils.exceptionMessage(throwable)).queue();
            return null;
        }));
    }

    public static void onSetAutoloadSessionNameSelect(StringSelectInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        event.deferEdit().queue();

        String autoloadSessionName = event.getValues().getFirst();
        LOGGER.info("Setting auto-load session name for {} to \"{}\"", serverNameForLog(server.getName()), autoloadSessionName);

        requestAsyncWithMDC(server, "set auto-load session name for", httpsApi -> {
            httpsApi.setAutoLoadSessionName(autoloadSessionName);
            return OptionsInfo.get(httpsApi);
        }).thenAcceptAsync(withMDC(optionsInfo -> {
            logActionWithServer(event, "set " + AUTOLOAD_SESSION_NAME + " to " + escapeAll(autoloadSessionName) + " for", server.getName());

            event.getHook().editOriginalComponents(optionsContainer(serverIdString, server, optionsInfo))
                    .useComponentsV2().queue();

        })).exceptionallyAsync(withMDC(throwable -> {
            event.getHook().sendMessage(InteractionUtils.exceptionMessage(throwable)).setEphemeral(true).queue();
            return null;
        }));
    }

    public static void onSetServerOptionButton(ButtonInteractionEvent event, String serverIdString, String key, String value) {
        onSetServerOptionHelper(event, serverIdString, key, value);
    }

    public static void onSetServerOptionSelect(StringSelectInteractionEvent event, String serverIdString, String key) {
        onSetServerOptionHelper(event, serverIdString, key, event.getValues().getFirst());
    }

    private static void onSetServerOptionHelper(ComponentInteraction interaction, String serverIdString, String key, String value) {
        Server server = getServerIfAdmin(interaction, serverIdString);
        if (server == null)
            return;

        interaction.deferEdit().queue();

        Map<String, String> options;
        if (key.equals(ServerOptions.ENABLE_SEASONAL_EVENTS)) {
            //noinspection deprecation: support servers that are still using the old seasonal events option
            options = Map.of(
                    key, value,
                    ServerOptions.DISABLE_SEASONAL_EVENTS, Boolean.toString(value.equalsIgnoreCase("false"))
            );
        } else {
            options = Map.of(key, value);
        }
        LOGGER.info("Applying server options {} to {}", options, serverNameForLog(server.getName()));

        requestAsyncWithMDC(server, "apply server options to", httpsApi -> {
            httpsApi.applyServerOptions(options);
            return OptionsInfo.get(httpsApi);
        }).thenAcceptAsync(withMDC(optionsInfo -> {
            String newValue = getPendingOrCurrentValue(optionsInfo.options, key);

            if (newValue == null) {
                interaction.getHook().sendMessage("The " + getOptionName(key) + " option is not supported by this server").setEphemeral(true).queue();
            } else {
                String formattedValue = switch (key) {
                    case ServerOptions.NETWORK_QUALITY -> NETWORK_QUALITIES[Integer.parseInt(newValue)];
                    case ServerOptions.WEATHER_PRESET -> WEATHER_PRESETS[Integer.parseInt(newValue)];
                    case ServerOptions.AUTOSAVE_INTERVAL -> formatInterval((int) Float.parseFloat(newValue));
                    case ServerOptions.SERVER_RESTART_SCHEDULE -> formatRestartTime((int) Float.parseFloat(newValue));
                    default -> newValue;
                };

                logActionWithServer(interaction, "set " + getOptionName(key) + " to " + formattedValue + " for", server.getName());
            }

            interaction.getHook().editOriginalComponents(optionsContainer(serverIdString, server, optionsInfo))
                    .useComponentsV2().queue();

        })).exceptionallyAsync(withMDC(throwable -> {
            interaction.getHook().sendMessage(InteractionUtils.exceptionMessage(throwable)).setEphemeral(true).queue();
            return null;
        }));
    }

}
