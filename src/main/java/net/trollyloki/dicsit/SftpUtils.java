package net.trollyloki.dicsit;

import net.trollyloki.dicsit.data.SftpInfo;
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

import java.util.function.BiFunction;
import java.util.function.Consumer;

import static net.trollyloki.dicsit.FormattingUtils.inlineServerDisplayName;

@NullMarked
public final class SftpUtils {
    private SftpUtils() {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(SftpUtils.class);

    public static <R> @Nullable R runWithSftp(Consumer<String> errorCallback, Server server, BiFunction<SftpClient, SftpInfo, @Nullable R> action) {
        SftpInfo sftpInfo = server.getSftpInfo();
        if (sftpInfo == null) {
            errorCallback.accept("SFTP access to " + inlineServerDisplayName(server.getName()) + " is not configured");
            return null;
        }

        try (SshClient sshClient = SshClient.setUpDefaultClient()) {
            sshClient.setKeyIdentityProvider(KeyIdentityProvider.EMPTY_KEYS_PROVIDER);
            sshClient.setHostConfigEntryResolver(HostConfigEntryResolver.EMPTY);
            sshClient.setServerKeyVerifier(AcceptAllServerKeyVerifier.INSTANCE);

            sshClient.start();

            LOGGER.info("Connecting to {}@{}:{} via SFTP", sftpInfo.username(), server.getHost(), sftpInfo.port());

            try (ClientSession session = sshClient.connect(sftpInfo.username(), server.getHost(), sftpInfo.port())
                    .verify(3000).getSession()) {
                session.addPasswordIdentity(sftpInfo.password());

                try {
                    session.auth().verify(3000);
                } catch (Exception e) {
                    errorCallback.accept("Failed to authenticate to SFTP server");
                    LOGGER.warn("SFTP authentication for {}@{}:{} failed", sftpInfo.username(), server.getHost(), sftpInfo.port(), e);
                    return null;
                }

                try (SftpClient sftpClient = SftpClientFactory.instance().createSftpClient(session)) {
                    return action.apply(sftpClient, sftpInfo);
                } catch (Exception e) {
                    errorCallback.accept("Failed to initialize SFTP client");
                    LOGGER.error("Failed to initialize SFTP client", e);
                    return null;
                }

            } catch (Exception e) {
                errorCallback.accept("Failed to connect to SFTP server");
                LOGGER.warn("SFTP connection {}@{}:{} failed", sftpInfo.username(), server.getHost(), sftpInfo.port(), e);
                return null;
            }

        } catch (Exception e) {
            errorCallback.accept("Failed to initialize SSH client");
            LOGGER.error("Failed to initialize SSH client", e);
            return null;
        }
    }

}
