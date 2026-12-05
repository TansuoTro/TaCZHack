package com.taczaudit.client.net;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * 审计专用网络通道（与 TACZ 自带通道独立）。
 * S→C 推权威状态快照；C→S 请求快照。
 * 只有服务端也安装了本 mod 时才有快照——否则客户端 HUD 会显示 "SERVER: not installed"。
 */
public final class AuditNetwork {
    public static final String PROTOCOL = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("taczaudit", "main"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    private static boolean registered = false;

    public static void register() {
        if (registered) return;
        registered = true;

        CHANNEL.messageBuilder(AuditSnapshotPacket.class, 0)
                .encoder(AuditSnapshotPacket::encode)
                .decoder(AuditSnapshotPacket::decode)
                .consumerMainThread(AuditNetwork::handleSnapshot)
                .add();

        CHANNEL.messageBuilder(AuditRequestPacket.class, 1)
                .encoder((msg, buf) -> { })
                .decoder(buf -> new AuditRequestPacket())
                .consumerMainThread(AuditNetwork::handleRequest)
                .add();
    }

    /** 在服务端调用：把快照推给指定玩家。 */
    public static void sendSnapshot(net.minecraft.server.level.ServerPlayer player, AuditSnapshotPacket packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    private static void handleSnapshot(AuditSnapshotPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        // 接收侧必须是客户端，防止伪造包打到专用服务端
        if (context.getDirection().getReceptionSide().isServer()) {
            context.setPacketHandled(true);
            return;
        }
        AuditClientState.lastSnapshot = packet;
        AuditClientState.lastSnapshotMs = System.currentTimeMillis();
        if (AuditClientState.debugLog) {
            System.out.println("[TACZ-AUDIT-CLIENT] SERVER SNAPSHOT " + AuditClientState.format(packet));
        }
        context.setPacketHandled(true);
    }

    private static void handleRequest(AuditRequestPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        if (context.getDirection().getReceptionSide().isClient()) {
            context.setPacketHandled(true);
            return;
        }
        net.minecraft.server.level.ServerPlayer sender = context.getSender();
        if (sender != null) {
            AuditServerState.pendingRequest.set(true);
        }
        context.setPacketHandled(true);
    }
}
