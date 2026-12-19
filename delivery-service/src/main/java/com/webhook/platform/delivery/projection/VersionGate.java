package com.webhook.platform.delivery.projection;

public final class VersionGate {

    private VersionGate() {
    }

    public static boolean shouldApply(long incomingVersion, Long storedVersion) {
        return storedVersion == null || incomingVersion > storedVersion;
    }
}
