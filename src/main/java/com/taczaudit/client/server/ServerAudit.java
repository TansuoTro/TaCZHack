package com.taczaudit.client.server;

import com.tacz.guns.api.entity.IGunOperator;
import com.tacz.guns.entity.shooter.ShooterDataHolder;
import com.taczaudit.client.net.AuditNetwork;
import com.taczaudit.client.net.AuditServerState;
import com.taczaudit.client.net.AuditSnapshotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 服务端侧审计：读取 TACZ 服务端的权威状态（ShooterDataHolder），
 * 打包回传给安装了本 mod 的客户端，用于审计判断"客户端发包是否被服务端接受"。
 *
 * 该类在 @Mod.EventBusSubscriber 中限定 Dist.DEDICATED_SERVER，客户端不会加载其逻辑。
 * 即使客户端没有审计 mod，send 到该玩家也不会造成异常（Forge 通道会静默忽略）。
 */
@Mod.EventBusSubscriber(modid = "taczaudit", bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.DEDICATED_SERVER)
public final class ServerAudit {
    private static int tickCounter = 0;

    private ServerAudit() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!AuditServerState.enabled) return;

        tickCounter++;
        boolean forceOnce = AuditServerState.pendingRequest.getAndSet(false);
        boolean intervalHit = tickCounter >= Math.max(1, AuditServerState.pushIntervalTicks);
        if (!forceOnce && !AuditServerState.broadcast && !intervalHit) return;
        if (intervalHit) tickCounter = 0;

        Iterable<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
        for (ServerPlayer player : players) {
            // 只推给真正连着 mod 通道的客户端，避免对普通客户端发包
            if (!AuditNetwork.CHANNEL.isRemotePresent(player.connection.connection)) {
                continue;
            }
            if (forceOnce || AuditServerState.broadcast || intervalHit) {
                try {
                    AuditSnapshotPacket packet = capture(player);
                    if (packet != null) {
                        AuditNetwork.sendSnapshot(player, packet);
                    }
                } catch (Throwable ignored) {
                    // 审计回传绝不能影响服务端主循环，任何异常都吞掉
                }
            }
        }
    }

    /** 从服务端 TACZ 读取权威状态。任何字段缺失都不抛异常。 */
    private static AuditSnapshotPacket capture(ServerPlayer player) {
        IGunOperator op = IGunOperator.fromLivingEntity(player);
        if (op == null) return null;

        AuditSnapshotPacket p = new AuditSnapshotPacket();
        p.playerName = player.getGameProfile().getName();
        p.serverNow = System.currentTimeMillis();
        p.yaw = player.getYRot();
        p.pitch = player.getXRot();
        p.health = player.getHealth();
        p.isSprinting = player.isSprinting();

        try { p.shootCooldown = op.getSynShootCoolDown(); } catch (Throwable ignored) { }
        try { p.meleeCooldown = op.getSynMeleeCoolDown(); } catch (Throwable ignored) { }
        try { p.aimingProgress = op.getSynAimingProgress(); } catch (Throwable ignored) { }
        try { p.isAiming = op.getSynIsAiming(); } catch (Throwable ignored) { }

        ShooterDataHolder d = op.getDataHolder();
        if (d != null) {
            p.baseTimestamp = d.baseTimestamp;
            p.lastShootTimestamp = d.lastShootTimestamp;
            p.shootTimestamp = d.shootTimestamp;
            p.shootCount = d.shootCount;
            p.meleeTimestamp = d.meleeTimestamp;
            p.drawTimestamp = d.drawTimestamp;
            p.boltTimestamp = d.boltTimestamp;
            p.isBolting = d.isBolting;
            p.aimingTimestamp = d.aimingTimestamp;
            p.reloadTimestamp = d.reloadTimestamp;
            p.reloadState = d.reloadStateType == null ? "null" : d.reloadStateType.name();
            p.heatTimestamp = d.heatTimestamp;
            p.isCrawling = d.isCrawling;
            p.sprintTimeS = d.sprintTimeS;
        }
        return p;
    }
}
