package com.taczaudit.client.net;

import net.minecraft.network.FriendlyByteBuf;

/**
 * S→C：服务端审计快照。把服务端权威的 shooter 状态回传给客户端，
 * 让客户端能直接对比"发了多少包"与"服务端接受了多少"，而不是只靠弹药回推。
 */
public class AuditSnapshotPacket {
    public String playerName;
    public long serverNow;
    public long baseTimestamp;
    public long lastShootTimestamp;
    public long shootTimestamp;
    public long shootCount;
    public long meleeTimestamp;
    public long drawTimestamp;
    public long boltTimestamp;
    public boolean isBolting;
    public float aimingProgress;
    public long aimingTimestamp;
    public boolean isAiming;
    public long reloadTimestamp;
    public String reloadState;
    public long heatTimestamp;
    public boolean isCrawling;
    public long shootCooldown;
    public long meleeCooldown;
    public float yaw;
    public float pitch;
    public float health;
    public float sprintTimeS;
    public boolean isSprinting;

    public AuditSnapshotPacket() {
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeUtf(safe(playerName));
        buf.writeLong(serverNow);
        buf.writeLong(baseTimestamp);
        buf.writeLong(lastShootTimestamp);
        buf.writeLong(shootTimestamp);
        buf.writeLong(shootCount);
        buf.writeLong(meleeTimestamp);
        buf.writeLong(drawTimestamp);
        buf.writeLong(boltTimestamp);
        buf.writeBoolean(isBolting);
        buf.writeFloat(aimingProgress);
        buf.writeLong(aimingTimestamp);
        buf.writeBoolean(isAiming);
        buf.writeLong(reloadTimestamp);
        buf.writeUtf(safe(reloadState));
        buf.writeLong(heatTimestamp);
        buf.writeBoolean(isCrawling);
        buf.writeLong(shootCooldown);
        buf.writeLong(meleeCooldown);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeFloat(health);
        buf.writeFloat(sprintTimeS);
        buf.writeBoolean(isSprinting);
    }

    public static AuditSnapshotPacket decode(FriendlyByteBuf buf) {
        AuditSnapshotPacket p = new AuditSnapshotPacket();
        p.playerName = buf.readUtf(64);
        p.serverNow = buf.readLong();
        p.baseTimestamp = buf.readLong();
        p.lastShootTimestamp = buf.readLong();
        p.shootTimestamp = buf.readLong();
        p.shootCount = buf.readLong();
        p.meleeTimestamp = buf.readLong();
        p.drawTimestamp = buf.readLong();
        p.boltTimestamp = buf.readLong();
        p.isBolting = buf.readBoolean();
        p.aimingProgress = buf.readFloat();
        p.aimingTimestamp = buf.readLong();
        p.isAiming = buf.readBoolean();
        p.reloadTimestamp = buf.readLong();
        p.reloadState = buf.readUtf(64);
        p.heatTimestamp = buf.readLong();
        p.isCrawling = buf.readBoolean();
        p.shootCooldown = buf.readLong();
        p.meleeCooldown = buf.readLong();
        p.yaw = buf.readFloat();
        p.pitch = buf.readFloat();
        p.health = buf.readFloat();
        p.sprintTimeS = buf.readFloat();
        p.isSprinting = buf.readBoolean();
        return p;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
