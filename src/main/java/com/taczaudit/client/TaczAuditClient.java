package com.taczaudit.client;

import com.taczaudit.client.net.AuditNetwork;
import net.minecraftforge.fml.common.Mod;

import java.util.EnumSet;
import java.util.Set;

/**
 * 纯 common 主类：只能包含两端都安全的代码。
 * 任何引用客户端类（Minecraft / LocalPlayer / Screen / GuiGraphics）的逻辑
 * 都必须放在 {@link ClientAudit}（Dist.CLIENT）里，否则专用服务端会因
 * RuntimeDistCleaner 拒绝加载本 mod 而崩溃。
 */
@Mod(TaczAuditClient.MODID)
public class TaczAuditClient {
    public static final String MODID = "taczaudit";

    public TaczAuditClient() {
        AuditNetwork.register();
    }

    // ---- 模块状态：copy-on-write 的 EnumSet，GUI / 命令 / Mixin 共用 ----
    private static volatile Set<AuditModule> enabled = EnumSet.noneOf(AuditModule.class);

    public static boolean isEnabled(AuditModule module) {
        return enabled.contains(module);
    }

    public static Set<AuditModule> getEnabled() {
        return enabled;
    }

    /** 用户手动开关：开启时自动关闭所有与它冲突的模块，避免"全开反而打不响"。 */
    public static synchronized void setEnabled(AuditModule module, boolean on) {
        EnumSet<AuditModule> next = EnumSet.copyOf(enabled);
        if (on) {
            next.removeIf(m -> m != module && module.conflictsWith(m));
            next.add(module);
        } else {
            next.remove(module);
        }
        enabled = next;
    }

    /** 链激活专用：批量开启，不走互斥（链内模块已保证可共存）。 */
    public static synchronized void setEnabledRaw(AuditModule module, boolean on) {
        EnumSet<AuditModule> next = EnumSet.copyOf(enabled);
        if (on) next.add(module); else next.remove(module);
        enabled = next;
    }

    public static synchronized void toggle(AuditModule module) {
        activeChain = null;
        setEnabled(module, !isEnabled(module));
    }

    public static synchronized void disableAll() {
        enabled = EnumSet.noneOf(AuditModule.class);
    }

    public static synchronized void setEnabledAll(Set<AuditModule> next) {
        enabled = next.isEmpty() ? EnumSet.noneOf(AuditModule.class) : EnumSet.copyOf(next);
    }

    /**
     * ALL ON：只开启互不冲突的最大集合。
     * 射击触发器只留 SPEED；阻断射击的模块（拉栓/换弹/时序/切模式）全部跳过。
     * GUI 的 "ALL ON" 和 /tacaudit all 都走这里，杜绝"全开打不响"。
     */
    public static synchronized void enableAll() {
        EnumSet<AuditModule> next = EnumSet.noneOf(AuditModule.class);
        for (AuditModule m : AuditModule.values()) {
            if (m.blocksShooting()) continue;
            if (m.isShooter() && m != AuditModule.SPEED) continue;
            next.add(m);
        }
        enabled = next;
    }

    public static volatile boolean showHud = true;

    /** 当前激活的预设链（null 表示手动模式）。 */
    public static volatile AuditChain activeChain = null;

    public static void setActiveChain(AuditChain chain) {
        activeChain = chain;
    }

    // ---- 统计（客户端写入，HUD/GUI 读取，均为基本类型，两端安全）----
    public static volatile long sentCount = 0;
    public static volatile long lastOffset = 0;
    public static volatile long serverConfirmed = 0;
    public static volatile long lastAmmo = -1;
    public static volatile double rate = 0.0;

    public static String moduleNames(Set<AuditModule> active) {
        if (active.isEmpty()) return "OFF";
        StringBuilder sb = new StringBuilder();
        for (AuditModule m : active) {
            if (sb.length() > 0) sb.append(" ");
            sb.append(m.name());
        }
        return sb.toString();
    }
}
