package com.taczaudit.client.net;

/** 客户端收到的服务端审计状态（仅客户端使用）。 */
public final class AuditClientState {
    public static volatile AuditSnapshotPacket lastSnapshot = null;
    public static volatile long lastSnapshotMs = 0L;
    public static volatile long requestCount = 0L;
    public static volatile boolean debugLog = false;

    private AuditClientState() {
    }

    /** 把快照格式化为一行可读日志，供客户端 DEBUG 输出验证发包是否成功。 */
    public static String format(AuditSnapshotPacket p) {
        if (p == null) return "<null>";
        return String.format(
                "player=%s srvNow=%d base=%d shootTs=%d lastShootTs=%d shootCount=%d "
                        + "cool=%d meleeCool=%d aim=%.2f isAiming=%s reload=%s bolting=%s "
                        + "draw=%d melee=%d bolt=%d heat=%d crawl=%s sprint=%.2f isSprinting=%s "
                        + "yaw=%.1f pitch=%.1f hp=%.1f",
                p.playerName, p.serverNow, p.baseTimestamp, p.shootTimestamp, p.lastShootTimestamp,
                p.shootCount, p.shootCooldown, p.meleeCooldown, p.aimingProgress, p.isAiming,
                p.reloadState, p.isBolting, p.drawTimestamp, p.meleeTimestamp, p.boltTimestamp,
                p.heatTimestamp, p.isCrawling, p.sprintTimeS, p.isSprinting, p.yaw, p.pitch, p.health);
    }
}
