package net.trollyloki.dicsit;

import net.trollyloki.dicsit.data.SftpInfo;
import net.trollyloki.jicsit.server.https.HttpsApi;
import net.trollyloki.jicsit.server.query.QueryApi;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.net.SocketException;
import java.time.Duration;

@NullMarked
public interface Server {

    String getHost();

    int getPort();

    @Nullable SftpInfo getSftpInfo();

    String getFingerprint();

    @Nullable String getName();

    @Nullable String getToken();

    default boolean hasToken() {
        return getToken() != null;
    }

    boolean isAllowReloading();

    boolean isDisableSaving();

    boolean isEventServer();

    @Nullable String getDeferredLoadSaveName();

    boolean isDeferredReload();

    boolean isDeferredRestart();

    QueryApi queryApi(@Nullable Duration timeout) throws SocketException;

    HttpsApi httpsApi(@Nullable Duration timeout);

}
