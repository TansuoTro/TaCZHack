package com.taczaudit.client;

import com.sun.jna.Pointer;
import com.tacz.guns.api.client.gameplay.IClientPlayerGunOperator;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.client.gameplay.LocalPlayerDataHolder;
import com.tacz.guns.network.NetworkHandler;
import com.tacz.guns.network.message.*;
import com.taczaudit.client.net.AuditClientState;
import com.taczaudit.client.net.AuditNetwork;
import com.taczaudit.client.net.AuditRequestPacket;
import com.taczaudit.client.net.AuditSnapshotPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumSet;
import java.util.Set;

@Mod.EventBusSubscriber(modid = TaczAuditClient.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientAudit {

    private static final int EV_SHOOT_TS = 1;
    private static final int EV_MELEE = 2;
    private static final int EV_BOLT = 3;
    private static final int EV_SYNC = 4;
    private static final int EV_RELOAD = 5;
    private static final int EV_CANCEL_RELOAD = 6;
    private static final int EV_FIRE_SELECT = 7;
    private static final int EV_ZOOM = 8;
    private static final int EV_CRAWL = 9;
    private static final int EV_CRITICALS = 10;
    private static final int EV_CRAFT = 11;
    private static final int EV_REFIT = 12;
    private static final int EV_UNLOAD = 13;

    private static boolean nativeReady = false;
    private static int craftMenuId = 0;

    private static final NativeBridge.TpCallbacks CB = new NativeBridge.TpCallbacks(
            (type, data, len) -> nativeSend(type, data, len),
            ClientAudit::nativeShoot,
            ClientAudit::nativeAim,
            out -> {
                if (out != null) out.setLong(0, 0L);
            },
            () -> {
            }
    );

    private ClientAudit() {
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        if (!nativeReady) {
            nativeReady = NativeBridge.install();
            if (nativeReady) {
                NativeBridge.setCallback(CB);
                syncMirror();
            }
        }

        if (KeyBindings.OPEN_GUI.consumeClick()) {
            mc.setScreen(new AuditGui(mc.screen));
        }

        if (!nativeReady) return;

        long now = System.currentTimeMillis();
        IClientPlayerGunOperator operator = IClientPlayerGunOperator.fromLocalPlayer(player);
        LocalPlayerDataHolder data = operator.getDataHolder();
        long base = data == null ? -1L : data.clientBaseTimestamp;
        ItemStack stack = player.getMainHandItem();
        IGun gun = IGun.getIGunOrNull(stack);
        boolean hasGun = gun != null;
        int gunAmmo = gun == null ? -1 : gun.getCurrentAmmoCount(stack);

        byte[] ctx = NativeBridge.packCtx(now, player.isDeadOrDying(), player.isSprinting(), 0f,
                player.getX(), player.getY(), player.getZ(), -1, hasGun, gunAmmo, base,
                player.getYRot(), player.getXRot(), player.getHealth());
        NativeBridge.tick(now, ctx);
        syncMirror();
    }

    public static void toggle(AuditModule module) {
        NativeBridge.setModule(module.ordinal(), !TaczAuditClient.isEnabled(module));
        syncMirror();
    }

    public static void enableAll() {
        for (AuditModule m : AuditModule.values()) {
            if (m.blocksShooting()) continue;
            if (m.isShooter() && m != AuditModule.SPEED) continue;
            NativeBridge.setModule(m.ordinal(), true);
        }
        syncMirror();
    }

    public static void disableAll() {
        for (AuditModule m : AuditModule.values()) {
            NativeBridge.setModule(m.ordinal(), false);
        }
        NativeBridge.setChain(-1);
        syncMirror();
    }

    public static void activateChain(AuditChain chain) {
        NativeBridge.setChain(chain.ordinal());
        syncMirror();
    }

    private static void syncMirror() {
        if (!nativeReady) return;
        int mask = NativeBridge.activeMask();
        EnumSet<AuditModule> next = EnumSet.noneOf(AuditModule.class);
        AuditModule[] vals = AuditModule.values();
        for (int i = 0; i < vals.length && i < 32; i++) {
            if ((mask & (1 << i)) != 0) next.add(vals[i]);
        }
        TaczAuditClient.setEnabledAll(next);
        int chain = NativeBridge.chainId();
        TaczAuditClient.activeChain = chain >= 0 ? AuditChain.values()[chain] : null;
    }

    private static void nativeShoot() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        IClientPlayerGunOperator.fromLocalPlayer(mc.player).shoot();
    }

    private static void nativeAim(int on) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        IClientPlayerGunOperator.fromLocalPlayer(mc.player).aim(on != 0);
    }

    private static long readLong(Pointer data, int len) {
        if (data == null || len < 8) return 0L;
        return data.getLong(0); // native 侧为小端 int64，x64 直接读取
    }

    private static void nativeSend(int type, Pointer data, int len) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        switch (type) {
            case EV_SHOOT_TS:
                NetworkHandler.CHANNEL.sendToServer(
                        new ClientMessagePlayerShoot(readLong(data, len), 0f));
                break;
            case EV_MELEE:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerMelee());
                break;
            case EV_BOLT:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerBoltGun());
                break;
            case EV_SYNC:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessageSyncBaseTimestamp());
                break;
            case EV_RELOAD:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerReloadGun());
                break;
            case EV_CANCEL_RELOAD:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerCancelReload());
                break;
            case EV_FIRE_SELECT:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerFireSelect());
                break;
            case EV_ZOOM:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerZoom());
                break;
            case EV_CRAWL:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessagePlayerCrawl(true));
                break;
            case EV_CRITICALS:
                sendCriticals(mc, player);
                break;
            case EV_CRAFT:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessageCraft(
                        new ResourceLocation("tacz", "test_recipe"), craftMenuId));
                break;
            case EV_REFIT:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessageRefitGun(0, 0,
                        AttachmentType.SCOPE));
                break;
            case EV_UNLOAD:
                NetworkHandler.CHANNEL.sendToServer(new ClientMessageUnloadAttachment(0,
                        AttachmentType.SCOPE));
                break;
            default:
                break;
        }
    }

    private static void sendCriticals(Minecraft mc, LocalPlayer player) {
        if (mc.getConnection() == null || player == null) return;
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y + 0.0625D, z, false));
        mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y, z, true));
        mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y + 0.0100D, z, false));
        mc.getConnection().send(new ServerboundMovePlayerPacket.Pos(x, y, z, true));
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!TaczAuditClient.showHud) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        int y = 8;
        event.getGuiGraphics().drawString(mc.font, "§c§lTACZ AUDIT§r  [U] GUI", 8, y, 0xFFFFFF);
        y += 11;
        event.getGuiGraphics().drawString(mc.font,
                "modules(" + TaczAuditClient.getEnabled().size() + "): "
                        + TaczAuditClient.moduleNames(TaczAuditClient.getEnabled()), 8, y, 0xAAAAAA);
        y += 10;
        event.getGuiGraphics().drawString(mc.font, NativeBridge.status(), 8, y, 0xFFFFFF);
        y += 10;

        AuditSnapshotPacket snap = AuditClientState.lastSnapshot;
        long age = snap == null ? -1 : System.currentTimeMillis() - AuditClientState.lastSnapshotMs;
        if (snap == null) {
            event.getGuiGraphics().drawString(mc.font,
                    "§7SERVER SNAPSHOT: not installed (install mod on server to enable)", 8, y, 0x888888);
        } else if (age > 10000L) {
            event.getGuiGraphics().drawString(mc.font,
                    "§cSERVER SNAPSHOT: stale " + (age / 1000) + "s (server mod off?)", 8, y, 0xFF6666);
        } else {
            event.getGuiGraphics().drawString(mc.font,
                    "§aSERVER SNAPSHOT§r age=" + age + "ms cool=" + snap.shootCooldown
                            + " aim=" + String.format("%.2f", snap.aimingProgress)
                            + " shots=" + snap.shootCount + " sprint=" + String.format("%.2f", snap.sprintTimeS)
                            + (snap.isSprinting ? "(RUN)" : "(idle)"), 8, y, 0xFFFFFF);
        }
    }

    public static String baseStatus() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return "-";
        LocalPlayerDataHolder data = IClientPlayerGunOperator.fromLocalPlayer(mc.player).getDataHolder();
        return data == null ? "null" : String.valueOf(data.clientBaseTimestamp);
    }

    public static String reloadRacePhaseLabel() {
        return null;
    }

    public static String timingPhaseLabel() {
        return null;
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tacaudit")
                .then(Commands.argument("mode", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx -> {
                    handleCommand(ctx.getArgument("mode", String.class));
                    return 1;
                }))
                .executes(ctx -> {
                    handleCommand("status");
                    return 1;
                }));
    }

    private static void handleCommand(String arg) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        switch (arg) {
            case "off" -> ClientAudit.disableAll();
            case "all" -> ClientAudit.enableAll();
            case "chains" -> {
                if (player != null) {
                    StringBuilder sb = new StringBuilder("Chains: ");
                    for (AuditChain c : AuditChain.values()) sb.append(c.commandName()).append(" ");
                    player.displayClientMessage(Component.literal(sb.toString().trim()), false);
                }
                return;
            }
            case "gui" -> mc.setScreen(new AuditGui(mc.screen));
            case "hud" -> TaczAuditClient.showHud = !TaczAuditClient.showHud;
            case "snap" -> {
                AuditClientState.requestCount++;
                AuditNetwork.CHANNEL.sendToServer(new AuditRequestPacket());
                if (player != null) {
                    player.displayClientMessage(Component.literal("§aRequested server audit snapshot"), false);
                }
                return;
            }
            case "debug" -> {
                AuditClientState.debugLog = !AuditClientState.debugLog;
                if (player != null) {
                    player.displayClientMessage(Component.literal(
                            "Client DEBUG output: " + (AuditClientState.debugLog ? "§aON" : "§cOFF")
                                    + " §7(check client log/latest.log)"), false);
                }
                return;
            }
            case "snapinfo" -> {
                if (player != null) {
                    player.displayClientMessage(Component.literal(
                            "§7" + AuditClientState.format(AuditClientState.lastSnapshot)), false);
                }
                return;
            }
            case "status" -> {
                if (player != null) {
                    player.displayClientMessage(Component.literal(
                            "TACZ AUDIT modules(" + TaczAuditClient.getEnabled().size() + "): "
                                    + TaczAuditClient.moduleNames(TaczAuditClient.getEnabled())
                                    + " | " + NativeBridge.status()), false);
                }
                return;
            }
            case "list" -> {
                if (player != null) {
                    StringBuilder sb = new StringBuilder("Modules: ");
                    for (AuditModule m : AuditModule.values()) sb.append(m.commandName()).append(" ");
                    player.displayClientMessage(Component.literal(sb.toString().trim()), false);
                }
                return;
            }
            default -> {
                AuditChain chain = AuditChain.fromName(arg);
                if (chain != null) {
                    ClientAudit.activateChain(chain);
                    if (player != null) {
                        player.displayClientMessage(Component.literal(
                                "§aCHAIN " + chain.getDisplay() + "§r " + chain.getDescription()), false);
                    }
                    return;
                }
                AuditModule module = AuditModule.fromCommand(arg);
                if (module == null) {
                    if (player != null) {
                        player.displayClientMessage(Component.literal(
                                "§cUnknown: " + arg + " §7(try /tacaudit list or /tacaudit chains)"), false);
                    }
                    return;
                }
                ClientAudit.toggle(module);
            }
        }
        if (player != null) {
            AuditModule m = AuditModule.fromCommand(arg);
            boolean on = m != null && TaczAuditClient.isEnabled(m);
            player.displayClientMessage(Component.literal(
                    (on ? "§aON  " : "§cOFF ") + "§r" + TaczAuditClient.moduleNames(TaczAuditClient.getEnabled())), false);
        }
    }
}
