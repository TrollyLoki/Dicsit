package net.trollyloki.dicsit.interactions;

import net.dv8tion.jda.api.components.MessageTopLevelComponent;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.selections.EntitySelectMenu;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.separator.Separator;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.IMentionable;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.EntitySelectInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.interactions.Interaction;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.trollyloki.dicsit.*;
import net.trollyloki.dicsit.data.SftpInfo;
import net.trollyloki.jicsit.save.ServerSettingsFileReader;
import net.trollyloki.jicsit.save.serversettings.ServerSettingsData;
import net.trollyloki.jicsit.server.https.CertificateUtils;
import net.trollyloki.jicsit.server.https.PrivilegeLevel;
import org.jspecify.annotations.NullMarked;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

import static net.trollyloki.dicsit.FormattingUtils.*;
import static net.trollyloki.dicsit.InteractionListener.buildId;
import static net.trollyloki.dicsit.InteractionUtils.*;
import static net.trollyloki.dicsit.LoggingUtils.serverNameForLog;
import static net.trollyloki.dicsit.LoggingUtils.withMDC;
import static net.trollyloki.dicsit.interactions.DeployInteractions.DEPLOY_COMMAND_NAME;
import static net.trollyloki.dicsit.interactions.SettingsInteractions.SETTINGS_COMMAND_NAME;

@NullMarked
public final class ListInteractions {
    private ListInteractions() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(ListInteractions.class);

    private static final int DEFAULT_SFTP_PORT = 22;
    private static final String DEFAULT_BLUEPRINTS_PATH = "/.config/Epic/FactoryGame/Saved/SaveGames/blueprints";

    public static final String
            LIST_COMMAND_NAME = "list",
            LIST_SELECT_ID = "list-select",
            AUTHENTICATE_BUTTON_ID = "authenticate",
            LIST_AUTHENTICATE_BUTTON_ID = "list-authenticate",
            AUTHENTICATE_MODAL_ID = "authenticate",
            LIST_DEAUTHENTICATE_BUTTON_ID = "list-deauthenticate",
            UPDATE_FINGERPRINT_BUTTON_ID = "update-fingerprint",
            CANCEL_FINGERPRINT_UPDATE_BUTTON_ID = "cancel-fingerprint",
            CONFIRM_FINGERPRINT_BUTTON_ID = "fingerprint",
            CONFIGURE_SFTP_BUTTON_ID = "configure-sftp",
            CONFIGURE_SFTP_MODAL_ID = "configure-sftp",
            DELETE_SFTP_CONFIGURATION_BUTTON_ID = "delete-sftp-configuration",
            LIST_REMOVE_BUTTON_ID = "list-remove",
            OFFLINE_ALERT_DELAY_SELECT_ID = "server-offline-alert-delay",
            DISABLE_SAVING_BUTTON_ID = "disable-saving",
            SERVER_CHANNEL_SELECT_ID = "server-channel",
            UNSET_SERVER_CHANNEL_BUTTON_ID = "unset-server-channel",
            ALLOW_RELOADING_BUTTON_ID = "allow-reloading",
            EVENT_SERVER_BUTTON_ID = "event-server";

    private static Container serverDetailsContainer(Interaction interaction, String serverIdString, Server server) {

        List<Button> buttons = new ArrayList<>(4);
        buttons.add(Button.primary(buildId(LIST_AUTHENTICATE_BUTTON_ID, serverIdString), server.hasToken() ? "Reauthenticate" : "Authenticate"));
        if (server.hasToken()) {
            buttons.add(Button.secondary(buildId(LIST_DEAUTHENTICATE_BUTTON_ID, serverIdString), "Deauthenticate"));
        }
        buttons.add(Button.secondary(buildId(UPDATE_FINGERPRINT_BUTTON_ID, serverIdString), "Update Fingerprint"));
        buttons.add(Button.danger(buildId(LIST_REMOVE_BUTTON_ID, serverIdString), "Remove"));

        List<Button> sftpButtons = new ArrayList<>(2);
        sftpButtons.add(Button.secondary(buildId(CONFIGURE_SFTP_BUTTON_ID, serverIdString), server.getSftpInfo() != null ? "Reconfigure SFTP" : "Configure SFTP"));
        if (server.getSftpInfo() != null) {
            sftpButtons.add(Button.secondary(buildId(DELETE_SFTP_CONFIGURATION_BUTTON_ID, serverIdString), "Delete SFTP Configuration"));
        }

        GuildManager guildManager = getGuildManager(interaction);
        UUID serverId = UUID.fromString(serverIdString);

        StringSelectMenu offlineAlertDelaySelect = createAlertDelaySelectMenu(buildId(OFFLINE_ALERT_DELAY_SELECT_ID, serverIdString), guildManager.getOfflineAlertDelay(serverId));

        GuildMessageChannel currentServerChannel = guildManager.getServerChannel(serverId);
        EntitySelectMenu.Builder serverChannelSelect = messageChannelSelect(buildId(SERVER_CHANNEL_SELECT_ID, serverIdString), currentServerChannel);

        IMentionable logChannel = guildManager.getLogChannel();
        String logChannelString = logChannel == null ? "unset" : logChannel.getAsMention();
        return Container.of(
                TextDisplay.of("## " + escapedServerName(server.getName())),
                TextDisplay.of("### Host\n||```" + server.getHost() + "```||"),
                TextDisplay.of("### Port\n```" + server.getPort() + "```"),
                TextDisplay.of("### Fingerprint\n```" + server.getFingerprint() + "```"),
                ActionRow.of(buttons),
                ActionRow.of(sftpButtons),
                Separator.createDivider(Separator.Spacing.LARGE),
                TextDisplay.of("### Offline Alert Delay" +
                        "\nIf this server goes and stays offline for this amount of time, an alert will be sent to the log channel set in " + Dicsit.get().getCommand(SETTINGS_COMMAND_NAME).getAsMention() + " (currently " + logChannelString + ")"),
                ActionRow.of(offlineAlertDelaySelect),
                Separator.createInvisible(Separator.Spacing.SMALL),
                TextDisplay.of("### Disable Saving" +
                        "\nIf checked, saves will not be created on this server"),
                ActionRow.of(Button.secondary(
                        buildId(DISABLE_SAVING_BUTTON_ID, serverIdString, !server.isDisableSaving()),
                        "Disable Saving"
                ).withEmoji(server.isDisableSaving() ? CHECKBOX_CHECKED_EMOJI : CHECKBOX_EMPTY_EMOJI)),
                Separator.createInvisible(Separator.Spacing.SMALL),
                TextDisplay.of("### Server Channel" +
                        "\nSlash commands sent in this channel will select this server automatically"),
                ActionRow.of(serverChannelSelect.setPlaceholder("Select a channel").build()),
                ActionRow.of(Button.secondary(buildId(UNSET_SERVER_CHANNEL_BUTTON_ID, serverIdString), "Unset Server Channel")
                        .withDisabled(currentServerChannel == null)),
                Separator.createInvisible(Separator.Spacing.SMALL),
                TextDisplay.of("### Allow Reloading" +
                        "\nIf enabled, anyone can reload this server from its server channel"),
                ActionRow.of(Button.secondary(
                        buildId(ALLOW_RELOADING_BUTTON_ID, serverIdString, !server.isAllowReloading()),
                        "Allow Reloading"
                ).withEmoji(server.isAllowReloading() ? CHECKBOX_CHECKED_EMOJI : CHECKBOX_EMPTY_EMOJI)),
                Separator.createInvisible(Separator.Spacing.SMALL),
                TextDisplay.of("### Event Server"),
                TextDisplay.of("If checked, " + Dicsit.get().getCommand(DEPLOY_COMMAND_NAME).getAsMention() + " must be used for this server instead of the normal slash commands"),
                ActionRow.of(Button.secondary(
                        buildId(EVENT_SERVER_BUTTON_ID, serverIdString, !server.isEventServer()),
                        "Event Server"
                ).withEmoji(server.isEventServer() ? CHECKBOX_CHECKED_EMOJI : CHECKBOX_EMPTY_EMOJI))
        );
    }

    private static List<ActionRow> serverSelectsForDetails(Interaction interaction) {
        Map<UUID, Server> servers = getGuildManager(interaction).getServers();

        if (servers.isEmpty()) {
            return Collections.singletonList(ActionRow.of(StringSelectMenu.create("null")
                    .addOption("null", "null")
                    .setDisabled(true)
                    .setPlaceholder("No servers added")
                    .build()
            ));
        }

        // Create as many selects as necessary to include all servers
        List<StringSelectMenu.Builder> builders = new ArrayList<>();
        for (Map.Entry<?, Server> entry : servers.entrySet()) {
            if (builders.isEmpty() || builders.getLast().getOptions().size() >= StringSelectMenu.OPTIONS_MAX_AMOUNT) {
                builders.addLast(StringSelectMenu.create(buildId(LIST_SELECT_ID, builders.size()))
                        .setPlaceholder("Select a server to view details"));
            }

            builders.getLast().addOption(serverDisplayName(entry.getValue().getName()), entry.getKey().toString());
        }

        // If there are multiple selects add numbers so they don't look duplicated
        if (builders.size() > 1) {
            for (int i = 0; i < builders.size(); i++) {
                StringSelectMenu.Builder builder = builders.get(i);

                int first = 1 + i * StringSelectMenu.OPTIONS_MAX_AMOUNT;
                int last = Math.min((i + 1) * StringSelectMenu.OPTIONS_MAX_AMOUNT, servers.size());
                builder.setPlaceholder(builder.getPlaceholder() + " (%d-%d)".formatted(first, last));

            }
        }

        return builders.stream().map(builder -> ActionRow.of(builder.build())).toList();
    }

    private static List<MessageTopLevelComponent> addServerSelects(MessageTopLevelComponent component, Interaction interaction) {
        List<ActionRow> serverSelectRows = serverSelectsForDetails(interaction);

        List<MessageTopLevelComponent> components = new ArrayList<>(1 + serverSelectRows.size());
        components.add(component);
        components.addAll(serverSelectRows);

        return components;
    }

    private static List<MessageTopLevelComponent> detailsComponents(Interaction interaction, String serverIdString, Server server) {
        return addServerSelects(serverDetailsContainer(interaction, serverIdString, server), interaction);
    }

    public static void onListCommand(SlashCommandInteractionEvent event) {
        if (isNotAdmin(event))
            return;

        GuildManager guildManager = getGuildManager(event);
        MessageTopLevelComponent mainComponent;

        Map.Entry<UUID, Server> channelServer = guildManager.getChannelServer(event.getChannelId());
        if (channelServer != null) {
            mainComponent = serverDetailsContainer(event, channelServer.getKey().toString(), channelServer.getValue());
        } else {
            int serverCount = guildManager.getServers().size();

            Guild guild = event.getGuild();
            String message = guild != null ? guild.getName() + " has " : "You have ";
            if (serverCount > 1) message += serverCount + " servers";
            else if (serverCount == 1) message += "1 server";
            else message += "no servers";

            mainComponent = TextDisplay.of(message);
        }

        event.replyComponents(addServerSelects(mainComponent, event)).useComponentsV2().setEphemeral(true).queue();
    }

    public static void onListSelect(StringSelectInteractionEvent event) {
        String serverIdString = event.getValues().getFirst();
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();
    }

    public static void onListRemoveButton(ButtonInteractionEvent event, String serverIdString) {
        if (isNotAdmin(event))
            return;

        Server server = getGuildManager(event).removeServer(UUID.fromString(serverIdString));
        if (server == null) {
            event.reply("Server already removed").setEphemeral(true).queue();
            return;
        }

        event.editComponents(addServerSelects(
                TextDisplay.of("Removed " + inlineServerDisplayName(server.getName())), event
        )).useComponentsV2().queue();
        logActionWithServer(event, "removed", server.getName());
    }

    public static void onAuthenticateButton(ButtonInteractionEvent event, String serverIdString, boolean isOnList) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        event.replyModal(Modal.create(buildId(AUTHENTICATE_MODAL_ID, serverIdString, isOnList), "Authenticate").addComponents(
                TextDisplay.of("Provide authentication for " + inlineServerDisplayName(server.getName())),
                Label.of("Method", "The method of authentication you wish to use", StringSelectMenu.create("type")
                        .addOption("API Token", "token", "Use an API Token generated by the `server.GenerateAPIToken` console command")
                        .addOption("Admin Password", "password", "Generate an API Token automatically by logging in with the server's admin password")
                        .addOption("SFTP", "sftp", "Generate an API Token automatically using the current SFTP configuration")
                        .setDefaultValues("token")
                        .build()),
                Label.of("Authentication", "The token or password (not required when SFTP is selected)", TextInput.create("authentication", TextInputStyle.SHORT)
                        .setRequired(false).build()),
                TextDisplay.of("When **Admin Password** is selected the provided password is only used to generate an API token. It will not be stored afterwards.")
        ).build()).queue();
    }

    public static void onAuthenticateModal(ModalInteractionEvent event, String serverIdString, boolean isOnList) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        ModalMapping type = event.getValue("type");
        if (type == null) {
            event.reply("Please select an authentication type").setEphemeral(true).queue();
            return;
        }
        String typeString = type.getAsStringList().getFirst();

        ModalMapping authentication = event.getValue("authentication");
        if (authentication == null) {
            event.reply("Please provide authentication").setEphemeral(true).queue();
            return;
        }

        event.deferEdit().queue();

        CompletableFuture<String> tokenFuture;
        if (typeString.equals("password")) {
            LOGGER.info("Generating API token for {}", serverNameForLog(server.getName()));

            tokenFuture = requestAsyncWithMDC(server, "generate token for", httpsApi -> {
                // Convert password into token
                httpsApi.setToken(null);
                httpsApi.passwordLogin(PrivilegeLevel.ADMIN, authentication.getAsString());
                return generateToken(httpsApi);
            });
            tokenFuture.exceptionallyAsync(withMDC(throwable -> {
                event.getHook().sendMessage(InteractionUtils.exceptionMessage(throwable)).setEphemeral(true).queue();
                //noinspection DataFlowIssue: not actually returned to anything
                return null;
            }));
        } else if (typeString.equals("sftp")) {
            LOGGER.info("Attempting to generate API token for {} via SFTP access", serverNameForLog(server.getName()));

            tokenFuture = CompletableFuture.supplyAsync(withMDC(() -> {
                String generatedToken = SftpUtils.runWithSftp(error -> event.getHook().sendMessage(error).setEphemeral(true).queue(), server, (sftpClient, sftpInfo) -> {

                    String blueprintsPath = sftpInfo.blueprintsPath();
                    String serverSettingsPath = blueprintsPath.substring(0, blueprintsPath.lastIndexOf('/') + 1)
                            + ServerSettingsFileReader.serverSettingsFileName(server.getPort());

                    ServerSettingsData serverSettingsData;
                    try {
                        serverSettingsData = ServerSettingsFileReader.readSettingsData(sftpClient.read(serverSettingsPath));
                    } catch (IOException e) {
                        event.getHook().sendMessage("Failed to read server data").setEphemeral(true).queue();
                        LOGGER.warn("Failed to read server data file \"{}\" via SFTP", serverSettingsPath, e);
                        throw new RuntimeException(e);
                    }

                    try {
                        return serverSettingsData.generateApiToken();
                    } catch (NoSuchAlgorithmException e) {
                        event.getHook().sendMessage("Unable to generate token").setEphemeral(true).queue();
                        LOGGER.error("Missing algorithm required to generate API token", e);
                        throw new RuntimeException(e);
                    }

                });
                if (generatedToken == null) {
                    throw new RuntimeException("No token generated");
                }
                return generatedToken;
            }));
        } else {
            tokenFuture = CompletableFuture.completedFuture(authentication.getAsString());
        }

        tokenFuture.thenAcceptAsync(withMDC(token -> {
            if (!verifyAndSetToken(event, serverIdString, token, null))
                return;

            if (isOnList) {
                event.getHook().editOriginalComponents(detailsComponents(event, serverIdString, server))
                        .useComponentsV2().queue();
            }
        }));
    }

    public static void onDeauthenticateButtonOnList(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        getGuildManager(event).setServerToken(UUID.fromString(serverIdString), null);

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        event.getHook().sendMessage("Authentication removed").setEphemeral(true).queue();
        logActionWithServer(event, "removed the authentication token for", server.getName());
    }

    public static void onUpdateFingerprintButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        event.deferEdit().queue();

        CompletableFuture.runAsync(withMDC(() -> {
            Button cancelButton = Button.secondary(buildId(CANCEL_FINGERPRINT_UPDATE_BUTTON_ID, serverIdString), "Cancel");
            try {

                String fingerprint = CertificateUtils.getServerFingerprint(server.getHost(), server.getPort());

                if (fingerprint.equals(server.getFingerprint())) {
                    event.getHook().editOriginalComponents(
                            TextDisplay.of("Fingerprint of " + inlineServerDisplayName(server.getName()) + " is unchanged"),
                            ActionRow.of(cancelButton)
                    ).useComponentsV2().queue();
                    return;
                }

                event.getHook().editOriginalComponents(
                        TextDisplay.of("Fingerprint of " + inlineServerDisplayName(server.getName()) + " has changed"),
                        TextDisplay.of("### New Fingerprint\n```" + fingerprint + "```"),
                        ActionRow.of(
                                Button.success(buildId(CONFIRM_FINGERPRINT_BUTTON_ID, serverIdString, fingerprint), "Confirm"),
                                cancelButton
                        )
                ).useComponentsV2().queue();

            } catch (Exception e) {
                event.getHook().editOriginalComponents(
                        TextDisplay.of("Could not connect to " + inlineServerDisplayName(server.getName())),
                        ActionRow.of(
                                Button.primary(buildId(UPDATE_FINGERPRINT_BUTTON_ID, serverIdString), "Retry"),
                                cancelButton
                        )
                ).useComponentsV2().queue();
            }
        }));
    }

    public static void onCancelFingerprintUpdateButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();
    }

    public static void onConfirmFingerprintButton(ButtonInteractionEvent event, String serverIdString, String newFingerprint) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        if (!getGuildManager(event).updateServerFingerprint(UUID.fromString(serverIdString), newFingerprint)) {
            event.reply("Failed to update fingerprint").setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        event.getHook().sendMessage("Fingerprint updated").setEphemeral(true).queue();
        logActionWithServer(event, "updated the fingerprint of", server.getName());
    }

    public static void onConfigureSftpButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        SftpInfo currentSftpInfo = server.getSftpInfo();
        int currentPort = currentSftpInfo != null ? currentSftpInfo.port() : DEFAULT_SFTP_PORT;
        String currentBlueprintsPath = currentSftpInfo != null ? currentSftpInfo.blueprintsPath() : DEFAULT_BLUEPRINTS_PATH;

        event.replyModal(Modal.create(buildId(CONFIGURE_SFTP_MODAL_ID, serverIdString), "Configure SFTP").addComponents(
                TextDisplay.of("Provide SFTP information for " + inlineServerDisplayName(server.getName())),
                Label.of("SFTP Port", "The port that the SFTP server is running on",
                        TextInput.create("port", TextInputStyle.SHORT)
                                .setMaxLength(5)
                                .setPlaceholder(Integer.toString(DEFAULT_SFTP_PORT))
                                .setValue(Integer.toString(currentPort))
                                .build()
                ),
                Label.of("Username", "The username to use to log in", TextInput.of("username", TextInputStyle.SHORT)),
                Label.of("Password", "The password to use to log in", TextInput.of("password", TextInputStyle.SHORT)),
                Label.of("Blueprints Path", "The path to the \"blueprints\" folder",
                        TextInput.create("blueprints", TextInputStyle.SHORT)
                                .setPlaceholder(DEFAULT_BLUEPRINTS_PATH)
                                .setValue(currentBlueprintsPath)
                                .build()
                )
        ).build()).queue();
    }

    public static void onConfigureSftpModal(ModalInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        ModalMapping portString = event.getValue("port");
        if (portString == null) {
            event.reply("Please provide a port").setEphemeral(true).queue();
            return;
        }

        ModalMapping username = event.getValue("username");
        if (username == null) {
            event.reply("Please provide a username").setEphemeral(true).queue();
            return;
        }

        ModalMapping password = event.getValue("password");
        if (password == null) {
            event.reply("Please provide a password").setEphemeral(true).queue();
            return;
        }

        ModalMapping blueprintsPath = event.getValue("blueprints");
        if (blueprintsPath == null) {
            event.reply("Please provide a blueprints path").setEphemeral(true).queue();
            return;
        }

        try {
            int port = Integer.parseInt(portString.getAsString());
            SftpInfo sftpInfo = new SftpInfo(port, username.getAsString(), password.getAsString(), blueprintsPath.getAsString());

            if (!getGuildManager(event).setServerSftpInfo(UUID.fromString(serverIdString), sftpInfo)) {
                event.reply("Failed to save SFTP configuration").setEphemeral(true).queue();
                return;
            }

            event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

            event.getHook().sendMessage("SFTP configured").setEphemeral(true).queue();
            logActionWithServer(event, "configured SFTP for", server.getName());

            return;
        } catch (NumberFormatException e) {
            // flow out
        }
        event.deferEdit().queue();
        event.getHook().sendMessage("Invalid port").setEphemeral(true).queue();
    }

    public static void onDeleteSftpConfigurationButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        if (!getGuildManager(event).setServerSftpInfo(UUID.fromString(serverIdString), null)) {
            event.reply("Failed to delete SFTP configuration").setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        event.getHook().sendMessage("SFTP configuration deleted").setEphemeral(true).queue();
        logActionWithServer(event, "deleted the SFTP configuration for", server.getName());
    }

    public static void onOfflineAlertDelaySelect(StringSelectInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        Duration duration = parseAlertDelay(event.getValues().getFirst());

        getGuildManager(event).setOfflineAlertDelay(UUID.fromString(serverIdString), duration);

        if (duration != null) {
            String formatted = formatDuration(duration.toSeconds());
            event.reply("Offline alert delay set to " + formatted).setEphemeral(true).queue();
            logAction(event, "set the offline alert delay for " + inlineServerDisplayName(server.getName()) + " to " + formatted);
        } else {
            event.reply("Offline alerts disabled").setEphemeral(true).queue();
            logActionWithServer(event, "disabled offline alerts for", server.getName());
        }
    }

    public static void onDisableSavingButton(ButtonInteractionEvent event, String serverIdString, boolean value) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        if (!getGuildManager(event).setDisableSaving(UUID.fromString(serverIdString), value)) {
            event.reply("Failed to set disable saving value").setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        logActionWithServer(event, (value ? "disabled" : "enabled") + " saving", server.getName());
    }

    public static void onServerChannelSelect(EntitySelectInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        IMentionable selection = event.getValues().getFirst();

        Server channelServer = getGuildManager(event).setServerChannel(UUID.fromString(serverIdString), selection.getId());
        if (channelServer == null) {
            event.reply("Failed to set server channel").setEphemeral(true).queue();
            return;
        }

        if (channelServer != server) {
            event.reply(selection.getAsMention() + " is already associated with " + inlineServerDisplayName(channelServer.getName()))
                    .setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        event.getHook().sendMessage("Server channel set to " + selection.getAsMention()).setEphemeral(true).queue();
        logAction(event, "set the server channel for " + inlineServerDisplayName(server.getName()) + " to " + selection.getAsMention());
    }

    public static void onUnsetServerChannelButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        Server channelServer = getGuildManager(event).setServerChannel(UUID.fromString(serverIdString), null);
        if (channelServer != null) {
            event.reply("Failed to unset server channel").setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        event.getHook().sendMessage("Server channel unset").setEphemeral(true).queue();
        logActionWithServer(event, "unset the server channel for", server.getName());
    }

    public static void onAllowReloadingButton(ButtonInteractionEvent event, String serverIdString, boolean value) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        if (!getGuildManager(event).setAllowReloading(UUID.fromString(serverIdString), value)) {
            event.reply("Failed to set allow reloading value").setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        logActionWithServer(event, (value ? "allowed" : "disallowed") + " reloading", server.getName());
    }

    public static void onEventServerButton(ButtonInteractionEvent event, String serverIdString, boolean value) {
        Server server = getServerIfAdmin(event, serverIdString);
        if (server == null)
            return;

        if (!getGuildManager(event).setEventServer(UUID.fromString(serverIdString), value)) {
            event.reply("Failed to set event server value").setEphemeral(true).queue();
            return;
        }

        event.editComponents(detailsComponents(event, serverIdString, server)).useComponentsV2().queue();

        logAction(event, "made " + inlineServerDisplayName(server.getName()) + (value ? "" : " no longer") + " an event server");
    }

}
