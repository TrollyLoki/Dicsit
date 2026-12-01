package net.trollyloki.dicsit.data;

import org.jspecify.annotations.NullMarked;

@NullMarked
public record SftpInfo(int port, String username, String password, String blueprintsPath) {
}
