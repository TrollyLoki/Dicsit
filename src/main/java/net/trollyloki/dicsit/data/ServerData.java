package net.trollyloki.dicsit.data;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import net.trollyloki.dicsit.Server;
import net.trollyloki.jicsit.server.https.HttpsApi;
import net.trollyloki.jicsit.server.https.trustmanager.FingerprintBasedTrustManager;
import net.trollyloki.jicsit.server.query.QueryApi;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import javax.net.ssl.TrustManager;
import java.net.SocketException;
import java.security.cert.CertificateException;
import java.time.Duration;

@NullMarked
public class ServerData implements Server {

    private final String host;
    private final int port;

    private @Nullable SftpInfo sftpInfo;

    private final TrustManager trustManager;
    private String fingerprint;

    private @Nullable String name;
    private @Nullable String token;
    private long offlineAlertDelaySeconds = -1;
    private boolean allowReloading = false;
    private boolean disableSaving = false;
    private boolean eventServer = false;

    private @Nullable String deferredLoadSaveName;
    private boolean deferredReload;
    private boolean deferredRestart;

    private @Nullable String dashboardMessageId;
    private @Nullable String lastOfflineAlertMessageId;
    private @Nullable String serverChannelId;

    @JsonCreator
    public ServerData(
            @JsonProperty("host") String host,
            @JsonProperty("port") int port,
            @JsonProperty("fingerprint") String fingerprint
    ) {
        this.host = host;
        this.port = port;
        this.fingerprint = fingerprint;
        this.trustManager = new FingerprintBasedTrustManager() {
            @Override
            protected void checkFingerprintTrusted(String fingerprint) throws CertificateException {
                if (!fingerprint.equals(getFingerprint())) {
                    throw new CertificateException("Incorrect server fingerprint: " + fingerprint);
                }
            }
        };
    }

    @Override
    public String getHost() {
        return host;
    }

    @Override
    public int getPort() {
        return port;
    }

    @Override
    public @Nullable SftpInfo getSftpInfo() {
        return sftpInfo;
    }

    public void setSftpInfo(@Nullable SftpInfo sftpInfo) {
        this.sftpInfo = sftpInfo;
    }

    @Override
    public String getFingerprint() {
        return fingerprint;
    }

    public void setFingerprint(String fingerprint) {
        this.fingerprint = fingerprint;
    }

    @Override
    public @Nullable String getName() {
        return name;
    }

    public void setName(@Nullable String name) {
        this.name = name;
    }

    @Override
    public @Nullable String getToken() {
        return token;
    }

    public void setToken(@Nullable String token) {
        this.token = token;
    }

    public long getOfflineAlertDelaySeconds() {
        return offlineAlertDelaySeconds;
    }

    public void setOfflineAlertDelaySeconds(long offlineAlertDelaySeconds) {
        this.offlineAlertDelaySeconds = offlineAlertDelaySeconds;
    }

    @Override
    public boolean isAllowReloading() {
        return allowReloading;
    }

    public void setAllowReloading(boolean allowReloading) {
        this.allowReloading = allowReloading;
    }

    @Override
    public boolean isDisableSaving() {
        return disableSaving;
    }

    public void setDisableSaving(boolean disableSaving) {
        this.disableSaving = disableSaving;
    }

    @Override
    public boolean isEventServer() {
        return eventServer;
    }

    public void setEventServer(boolean eventServer) {
        this.eventServer = eventServer;
    }

    @Override
    public @Nullable String getDeferredLoadSaveName() {
        return deferredLoadSaveName;
    }

    public void setDeferredLoadSaveName(@Nullable String deferredLoadSaveName) {
        this.deferredLoadSaveName = deferredLoadSaveName;
    }

    @Override
    public boolean isDeferredReload() {
        return deferredReload;
    }

    public void setDeferredReload(boolean deferredReload) {
        this.deferredReload = deferredReload;
    }

    @Override
    public boolean isDeferredRestart() {
        return deferredRestart;
    }

    public void setDeferredRestart(boolean deferredRestart) {
        this.deferredRestart = deferredRestart;
    }

    public @Nullable String getDashboardMessageId() {
        return dashboardMessageId;
    }

    public void setDashboardMessageId(@Nullable String dashboardMessageId) {
        this.dashboardMessageId = dashboardMessageId;
    }

    public @Nullable String getLastOfflineAlertMessageId() {
        return lastOfflineAlertMessageId;
    }

    public void setLastOfflineAlertMessageId(@Nullable String lastOfflineAlertMessageId) {
        this.lastOfflineAlertMessageId = lastOfflineAlertMessageId;
    }

    public @Nullable String getServerChannelId() {
        return serverChannelId;
    }

    public void setServerChannelId(@Nullable String serverChannelId) {
        this.serverChannelId = serverChannelId;
    }

    @Override
    public QueryApi queryApi(@Nullable Duration timeout) throws SocketException {
        return QueryApi.of(host, port, timeout);
    }

    @Override
    public HttpsApi httpsApi(@Nullable Duration timeout) {
        HttpsApi httpsApi = HttpsApi.of(host, port, timeout, trustManager);
        httpsApi.setToken(token);
        return httpsApi;
    }

}
