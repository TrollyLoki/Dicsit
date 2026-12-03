package net.trollyloki.dicsit.interactions;

import net.dv8tion.jda.api.components.ModalTopLevelComponent;
import net.dv8tion.jda.api.components.attachmentupload.AttachmentUpload;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.label.LabelChildComponent;
import net.dv8tion.jda.api.components.selections.SelectMenu;
import net.dv8tion.jda.api.components.selections.SelectOption;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.textdisplay.TextDisplay;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.MessageContextInteractionEvent;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.interactions.callbacks.IModalCallback;
import net.dv8tion.jda.api.interactions.callbacks.IReplyCallback;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.NamedAttachmentProxy;
import net.trollyloki.dicsit.AttachmentInfo;
import net.trollyloki.dicsit.InteractionUtils;
import net.trollyloki.dicsit.Server;
import net.trollyloki.dicsit.data.SftpInfo;
import net.trollyloki.dicsit.interactions.cache.ModalOptionCache;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.config.hosts.HostConfigEntryResolver;
import org.apache.sshd.client.keyverifier.AcceptAllServerKeyVerifier;
import org.apache.sshd.client.session.ClientSession;
import org.apache.sshd.common.keyprovider.KeyIdentityProvider;
import org.apache.sshd.sftp.client.SftpClient;
import org.apache.sshd.sftp.client.SftpClientFactory;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.util.*;
import java.util.function.Function;

import static net.trollyloki.dicsit.FormattingUtils.inlineServerDisplayName;
import static net.trollyloki.dicsit.FormattingUtils.safeMonospace;
import static net.trollyloki.dicsit.InteractionListener.buildId;
import static net.trollyloki.dicsit.InteractionUtils.*;
import static net.trollyloki.dicsit.LoggingUtils.serverNameForLog;
import static net.trollyloki.dicsit.LoggingUtils.withMDC;

@NullMarked
public final class UploadBlueprintsInteractions {
    private UploadBlueprintsInteractions() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(UploadBlueprintsInteractions.class);

    public static final String
            UPLOAD_BLUEPRINTS_CONTEXT_COMMAND_NAME = "Upload blueprints",
            UPLOAD_BLUEPRINTS_COMMAND_NAME = "uploadblueprints",
            UPLOAD_BLUEPRINTS_BUTTON_ID = "upload-blueprints",
            UPLOAD_BLUEPRINTS_MODAL_ID = "upload-blueprints";

    private static final ModalOptionCache<AttachmentInfo> ATTACHMENT_CACHE = new ModalOptionCache<>();

    public static void onUploadBlueprintsFromMessage(MessageContextInteractionEvent event) {
        List<Message.Attachment> attachments = findBlueprintAttachments(event);
        if (attachments.isEmpty()) {
            event.reply("Could not find any blueprint files attached to that message").setEphemeral(true).queue();
            return;
        }

        ATTACHMENT_CACHE.put(event.getUser(), attachments.stream().map(AttachmentInfo::new).toList());

        onUploadBlueprintsHelper(event, event, customId -> {
            StringSelectMenu.Builder builder = StringSelectMenu.create(customId);
            for (int i = 0; i < attachments.size(); i++) {
                builder.addOption(attachments.get(i).getFileName(), Integer.toString(i));
            }
            builder.setMaxValues(SelectMenu.OPTIONS_MAX_AMOUNT);
            builder.setDefaultValues(builder.getOptions().stream().map(SelectOption::getValue).toList());
            return builder.build();
        });
    }

    private static AttachmentUpload attachmentUpload(String customId) {
        return AttachmentUpload.create(customId).setMaxValues(AttachmentUpload.MAX_UPLOADS).build();
    }

    public static void onUploadBlueprintsCommand(SlashCommandInteractionEvent event) {
        onUploadBlueprintsHelper(event, event, UploadBlueprintsInteractions::attachmentUpload);
    }

    // There's no common interface combining just IReplyCallback and IModalCallback
    private static void onUploadBlueprintsHelper(IReplyCallback replyCallback, IModalCallback modalCallback, Function<String, LabelChildComponent> blueprintFilesComponentCreator) {
        Map<UUID, Server> servers = getAllServersIfAdmin(replyCallback, false, ActionType.BLUEPRINT_UPLOAD);
        if (servers == null)
            return;

        modalCallback.replyModal(createUploadBlueprintsModal(servers, blueprintFilesComponentCreator)).queue();
    }

    public static void onUploadBlueprintsButton(ButtonInteractionEvent event, String serverIdString) {
        Server server = getServerIfAdmin(event, serverIdString, ActionType.BLUEPRINT_UPLOAD);
        if (server == null)
            return;

        event.replyModal(createUploadBlueprintsModal(Collections.singletonMap(serverIdString, server), UploadBlueprintsInteractions::attachmentUpload)).queue();
    }

    private static Modal createUploadBlueprintsModal(Map<?, Server> servers, Function<String, LabelChildComponent> blueprintFilesComponentCreator) {
        String customId;
        ModalTopLevelComponent serverComponent;
        if (servers.size() == 1) {
            Map.Entry<?, Server> entry = servers.entrySet().iterator().next();
            customId = buildId(UPLOAD_BLUEPRINTS_MODAL_ID, entry.getKey());
            serverComponent = TextDisplay.of("Uploading blueprints to " + inlineServerDisplayName(entry.getValue().getName()));
        } else {
            customId = UPLOAD_BLUEPRINTS_MODAL_ID;
            serverComponent = Label.of("Server", "The server that the blueprint(s) should be uploaded to", serverSelectMenu("server", servers, false)
                    .setPlaceholder("Select a server")
                    .build());
        }

        return Modal.create(customId, "Upload Blueprints").addComponents(
                serverComponent,
                Label.of("Blueprint Files", blueprintFilesComponentCreator.apply("files"))
        ).build();
    }

    public static void onUploadBlueprintsModal(ModalInteractionEvent event, @Nullable String serverIdString) {
        if (serverIdString == null) {
            ModalMapping serverIds = event.getValue("server");
            if (serverIds == null) {
                event.reply("Please select a server").setEphemeral(true).queue();
                return;
            }
            serverIdString = serverIds.getAsStringList().getFirst();
        }

        Server server = getServerIfAdmin(event, serverIdString, ActionType.BLUEPRINT_UPLOAD);
        if (server == null)
            return;

        ModalMapping files = event.getValue("files");
        if (files == null) {
            event.reply("Please select blueprint files").setEphemeral(true).queue();
            return;
        }

        List<AttachmentInfo> attachmentInfos;
        switch (files.getType()) {
            case FILE_UPLOAD -> {
                for (Message.Attachment attachment : files.getAsAttachmentList()) {
                    if (InteractionUtils.isNotBlueprintFile(attachment)) {
                        event.reply(attachment.getUrl() + " is not a blueprint file").setEphemeral(true).queue();
                        return;
                    }
                }
                attachmentInfos = files.getAsAttachmentList().stream().map(AttachmentInfo::new).toList();
            }
            case STRING_SELECT -> {
                List<AttachmentInfo> allOptions = ATTACHMENT_CACHE.popAll(event.getUser());
                if (allOptions == null) {
                    event.reply("Attachment context expired, please try again").setEphemeral(true).queue();
                    return;
                }
                List<String> selectedOptions = files.getAsStringList();
                attachmentInfos = new ArrayList<>(selectedOptions.size());
                for (String selected : selectedOptions) {
                    attachmentInfos.add(allOptions.get(Integer.parseInt(selected)));
                }
            }
            default -> {
                LOGGER.error("Unexpected save file component type: {}", files.getType());
                return;
            }
        }

        SftpInfo sftpInfo = server.getSftpInfo();
        if (sftpInfo == null) {
            event.reply("Cannot upload blueprints to " + inlineServerDisplayName(server.getName()) + ": SFTP is not configured").queue();
            return;
        }

        event.deferReply(isDashboard(event)).queue();

        uploadBlueprintFilesAsync(event, attachmentInfos, serverIdString, server, sftpInfo);
    }

    private static void uploadBlueprintFilesAsync(IReplyCallback callback, List<AttachmentInfo> attachmentInfos, String serverIdString, Server server, SftpInfo sftpInfo) {
        getActiveSessionNameAsyncWithMDC(server).whenCompleteAsync(withMDC((sessionName, throwable) -> {
            if (throwable != null) {
                callback.getHook().editOriginal(InteractionUtils.exceptionMessage(throwable)).queue();
                return;
            }

            try (SshClient sshClient = SshClient.setUpDefaultClient()) {
                sshClient.setKeyIdentityProvider(KeyIdentityProvider.EMPTY_KEYS_PROVIDER);
                sshClient.setHostConfigEntryResolver(HostConfigEntryResolver.EMPTY);
                sshClient.setServerKeyVerifier(AcceptAllServerKeyVerifier.INSTANCE);

                sshClient.start();

                LOGGER.info("Connecting to {}@{}:{} via SFTP", sftpInfo.username(), server.getHost(), sftpInfo.port());

                try (ClientSession session = sshClient.connect(sftpInfo.username(), server.getHost(), sftpInfo.port())
                        .verify(5000).getSession()) {
                    session.addPasswordIdentity(sftpInfo.password());

                    try {
                        session.auth().verify(5000);
                    } catch (Exception e) {
                        callback.getHook().editOriginal("Failed to authenticate to SFTP server").queue();
                        LOGGER.warn("SFTP authentication for {}@{}:{} failed", sftpInfo.username(), server.getHost(), sftpInfo.port(), e);
                        return;
                    }

                    try (SftpClient sftpClient = SftpClientFactory.instance().createSftpClient(session)) {

                        try {
                            sftpClient.mkdir(sftpInfo.blueprintsPath());
                        } catch (Exception e) {
                            // This will throw an exception if the directory already exists so just ignore it
                        }

                        String sessionPath = sftpInfo.blueprintsPath() + '/' + sessionName;
                        try {
                            sftpClient.mkdir(sessionPath);
                        } catch (Exception e) {
                            // This will throw an exception if the directory already exists so just ignore it
                        }

                        int successCount = 0;
                        List<String> messageLines = new ArrayList<>(attachmentInfos.stream()
                                .map(info -> safeMonospace(info.fileName()))
                                .map(name -> "Uploading " + name + " to " + inlineServerDisplayName(server.getName()) + "...")
                                .toList());
                        Runnable updateMessage = () -> callback.getHook().editOriginal(String.join("\n", messageLines)).queue();
                        updateMessage.run();

                        for (int i = 0; i < attachmentInfos.size(); i++) {
                            AttachmentInfo attachmentInfo = attachmentInfos.get(i);
                            NamedAttachmentProxy attachment = attachmentInfo.getProxy();
                            String monospaceFilename = safeMonospace(attachment.getFileName());

                            String filePath = sessionPath + '/' + attachment.getFileName();
                            LOGGER.info("Uploading file \"{}\" to {} via SFTP", filePath, serverNameForLog(server.getName()));

                            InputStream downloadStream;
                            try {
                                downloadStream = attachment.download().get();
                            } catch (Exception e) {
                                messageLines.set(i, "Failed to retrieve " + monospaceFilename);
                                updateMessage.run();
                                LOGGER.warn("Failed to retrieve attachment", e);
                                continue;
                            }

                            try {
                                sftpClient.put(downloadStream, filePath);
                            } catch (Exception e) {
                                messageLines.set(i, "Failed to upload " + monospaceFilename + " to " + inlineServerDisplayName(server.getName()));
                                updateMessage.run();
                                LOGGER.warn("Failed to upload file \"{}\" via SFTP", filePath, e);
                                continue;
                            }

                            successCount++;
                            messageLines.set(i, "Successfully uploaded " + monospaceFilename + " to " + inlineServerDisplayName(server.getName()));
                            updateMessage.run();
                        }

                        if (successCount > 0) {
                            logActionWithServer(callback, "uploaded " + successCount + " blueprint file" + (successCount == 1 ? "" : "s") + " to", server.getName());

                            if (server.hasToken()) {
                                reloadOrDeferReloadAsync(callback, serverIdString, server, String.join("\n", messageLines) + "\n\n");
                            }
                        }

                    } catch (Exception e) {
                        callback.getHook().editOriginal("Failed to initialize SFTP client").queue();
                        LOGGER.error("Failed to initialize SFTP client", e);
                    }

                } catch (Exception e) {
                    callback.getHook().editOriginal("Failed to connect to SFTP server").queue();
                    LOGGER.warn("SFTP connection {}@{}:{} failed", sftpInfo.username(), server.getHost(), sftpInfo.port(), e);
                }

            } catch (Exception e) {
                callback.getHook().editOriginal("Failed to initialize SSH client")
                        .setComponents(Collections.emptySet()).queue();
                LOGGER.error("Failed to initialize SSH client", e);
            }
        }));
    }

    private static void reloadOrDeferReloadAsync(IReplyCallback callback, String serverIdString, Server server, String messagePrefix) {
        checkForPlayersAsyncWithMDC(Collections.singletonList(server)).thenAcceptAsync(withMDC(message -> {
            if (message == null) {

                ReloadInteractions.reload(callback, false, Collections.singletonList(serverIdString), Collections.singletonList(server), messagePrefix,
                        "Those blueprints are now available on "
                );

            } else {

                getGuildManager(callback).deferReload(UUID.fromString(serverIdString));
                logActionWithServer(callback, "deferred reloading", server.getName());

                callback.getHook().editOriginal(messagePrefix +
                        "Those blueprints will be made available on " + inlineServerDisplayName(server.getName()) + " once all players disconnect"
                ).queue();

            }
        }));
    }

}
