package com.taczaudit.client.net;

import java.util.concurrent.atomic.AtomicBoolean;

/** 服务端审计状态（仅服务端使用）。 */
public final class AuditServerState {
    public static final AtomicBoolean pendingRequest = new AtomicBoolean(false);
    public static volatile boolean enabled = true;
    public static volatile boolean broadcast = false;
    public static volatile int pushIntervalTicks = 20;

    private AuditServerState() {
    }
}
