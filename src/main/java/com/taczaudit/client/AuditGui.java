package com.taczaudit.client;

import com.taczaudit.client.net.AuditClientState;
import com.taczaudit.client.net.AuditNetwork;
import com.taczaudit.client.net.AuditRequestPacket;
import com.taczaudit.client.net.AuditSnapshotPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;

/**
 * Wurst 风格的现代点击 GUI：
 *  - 左侧分类栏（Combat / Exploit / World / ALL）
 *  - 中间模块卡片，点击开关，hover 显示说明
 *  - 底部统计 + 服务端权威快照
 *  - 滚轮滚动，Esc 关闭，不暂停游戏
 */
public class AuditGui extends Screen {
    private static final int PANEL_W = 470;
    private static final int PANEL_H = 300;
    private static final int CARD_H = 26;
    private static final int CARD_GAP = 3;

    // Wurst-like 配色（ARGB）
    private static final int C_BG = 0xF0100F16;      // 半透明深底
    private static final int C_PANEL = 0xF01C1B26;   // 面板
    private static final int C_SIDEBAR = 0xF0252333; // 侧栏
    private static final int C_CARD = 0xF02A2838;    // 卡片
    private static final int C_CARD_ON = 0xF03A2B4A; // 开启卡片
    private static final int C_ACCENT = 0xFFB84DFF;  // 紫
    private static final int C_ON = 0xFF4DFF9E;      // 绿
    private static final int C_OFF = 0xFFFF5C7A;     // 红
    private static final int C_TEXT = 0xFFFFFFFF;
    private static final int C_DIM = 0xFF9A97AC;

    private String category = "ALL";
    private int scroll = 0;
    private final List<AuditModule> visible = new ArrayList<>();

    private int panelX;
    private int panelY;
    private int sidebarW = 96;
    private int listX;
    private int listY;
    private int listW;
    private int listH;

    public AuditGui(Screen parent) {
        super(Component.literal("TACZ Audit"));
        this.parent = parent;
    }

    private final Screen parent;

    @Override
    protected void init() {
        super.init();
        panelX = (this.width - PANEL_W) / 2;
        panelY = (this.height - PANEL_H) / 2;
        listX = panelX + sidebarW + 8;
        listY = panelY + 34;
        listW = PANEL_W - sidebarW - 16;
        listH = PANEL_H - 34 - 58;
        rebuildVisible();
    }

    private void rebuildVisible() {
        visible.clear();
        if (!category.equals("Chains")) {
            for (AuditModule m : AuditModule.values()) {
                if (category.equals("ALL") || category.equals(m.getCategory())) {
                    visible.add(m);
                }
            }
        }
        int count = category.equals("Chains") ? AuditChain.values().length : visible.size();
        scroll = Mth.clamp(scroll, 0, Math.max(0, count * (CARD_H + CARD_GAP) - listH));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        drawPanel(g);
        drawSidebar(g, mouseX, mouseY);
        drawModuleList(g, mouseX, mouseY);
        drawFooter(g);
        super.render(g, mouseX, mouseY, partialTick);
    }

    private void drawPanel(GuiGraphics g) {
        // 阴影 + 面板
        g.fill(panelX + 4, panelY + 4, panelX + PANEL_W + 4, panelY + PANEL_H + 4, 0x90000000);
        g.fill(panelX, panelY, panelX + PANEL_W, panelY + PANEL_H, C_PANEL);
        // 顶部标题栏
        g.fill(panelX, panelY, panelX + PANEL_W, panelY + 30, C_SIDEBAR);
        g.fill(panelX, panelY, panelX + PANEL_W, panelY + 2, C_ACCENT);
        g.drawString(font, "TACZ AUDIT", panelX + 12, panelY + 10, C_ACCENT);
        String hint = "U / ESC close";
        g.drawString(font, hint, panelX + PANEL_W - 12 - font.width(hint), panelY + 10, C_DIM);
        // 侧栏背景
        g.fill(panelX, panelY + 30, panelX + sidebarW, panelY + PANEL_H, C_SIDEBAR);
    }

    private static final String[] CATS = {"ALL", "Combat", "Exploit", "World", "Chains"};

    private void drawSidebar(GuiGraphics g, int mouseX, int mouseY) {
        int y = panelY + 40;
        for (String cat : CATS) {
            int x = panelX + 8;
            int h = 20;
            boolean selected = cat.equals(category);
            boolean hover = inRect(mouseX, mouseY, x, y, x + sidebarW - 16, y + h);
            int color = selected ? C_ACCENT : (hover ? 0xFF3A384C : C_SIDEBAR);
            g.fill(x, y, x + sidebarW - 16, y + h, color);
            g.drawString(font, cat, x + 8, y + 6, selected ? 0xFF1A1420 : C_TEXT);
            y += h + 2;
        }
        // 侧栏底部：全开/全关/清日志
        int by = panelY + PANEL_H - 78;
        drawSmallButton(g, mouseX, mouseY, panelX + 8, by, sidebarW - 16, "ALL ON", 0xFF2E7D5B);
        drawSmallButton(g, mouseX, mouseY, panelX + 8, by + 24, sidebarW - 16, "ALL OFF", 0xFF8B3A4A);
        drawSmallButton(g, mouseX, mouseY, panelX + 8, by + 48, sidebarW - 16, "SNAP", 0xFF4B5A8B);
    }

    private void drawModuleList(GuiGraphics g, int mouseX, int mouseY) {
        g.enableScissor(listX, listY, listX + listW, listY + listH);
        int itemCount = category.equals("Chains") ? AuditChain.values().length : visible.size();
        int maxScroll = Math.max(0, itemCount * (CARD_H + CARD_GAP) - listH);
        scroll = Mth.clamp(scroll, 0, maxScroll);

        if (category.equals("Chains")) {
            int y = listY - scroll;
            for (AuditChain chain : AuditChain.values()) {
                if (y + CARD_H < listY || y > listY + listH) {
                    y += CARD_H + CARD_GAP;
                    continue;
                }
                boolean active = TaczAuditClient.activeChain == chain;
                boolean hover = inRect(mouseX, mouseY, listX, y, listX + listW, y + CARD_H);
                int bg = active ? C_CARD_ON : C_CARD;
                if (hover) bg = lighten(bg);
                g.fill(listX, y, listX + listW, y + CARD_H, bg);
                g.fill(listX, y, listX + 3, y + CARD_H, C_ACCENT);
                g.drawString(font, "▶ " + chain.getDisplay(), listX + 10, y + 3, active ? C_ON : C_TEXT);
                g.drawString(font, chain.getDescription(), listX + 10, y + 14, C_DIM);
                y += CARD_H + CARD_GAP;
            }
            g.disableScissor();
            drawScrollbar(g, maxScroll, itemCount);
            return;
        }

        int y = listY - scroll;
        for (AuditModule m : visible) {
            if (y + CARD_H < listY || y > listY + listH) {
                y += CARD_H + CARD_GAP;
                continue;
            }
            boolean on = TaczAuditClient.isEnabled(m);
            boolean hover = inRect(mouseX, mouseY, listX, y, listX + listW, y + CARD_H);
            int bg = on ? C_CARD_ON : C_CARD;
            if (hover) bg = lighten(bg);
            g.fill(listX, y, listX + listW, y + CARD_H, bg);
            // 左侧色条
            g.fill(listX, y, listX + 3, y + CARD_H, on ? C_ON : C_OFF);
            // 名称
            g.drawString(font, m.getDisplay(), listX + 10, y + 4, C_TEXT);
            // 说明（灰色小字）
            g.drawString(font, m.getDescription(), listX + 10, y + 15, C_DIM);
            // 开关按钮
            int bx = listX + listW - 42;
            int by = y + 5;
            g.fill(bx, by, bx + 36, by + 16, on ? C_ON : C_OFF);
            String label = on ? "ON" : "OFF";
            g.drawString(font, label, bx + (36 - font.width(label)) / 2, by + 4,
                    on ? 0xFF0C2015 : 0xFF2A0A10);
            y += CARD_H + CARD_GAP;
        }
        g.disableScissor();
        drawScrollbar(g, maxScroll, visible.size());
    }

    private void drawScrollbar(GuiGraphics g, int maxScroll, int itemCount) {
        if (maxScroll <= 0) return;
        int sbx = listX + listW - 4;
        int sbh = Math.max(16, listH * listH / (itemCount * (CARD_H + CARD_GAP)));
        int sby = listY + (int) ((float) scroll / maxScroll * (listH - sbh));
        g.fill(sbx, listY, sbx + 3, listY + listH, 0x40000000);
        g.fill(sbx, sby, sbx + 3, sby + sbh, C_ACCENT);
    }

    private void drawFooter(GuiGraphics g) {
        int fy = panelY + PANEL_H - 52;
        g.fill(panelX + 4, fy - 4, panelX + PANEL_W - 4, panelY + PANEL_H - 4, 0x80000000);
        g.drawString(font, "Modules: " + TaczAuditClient.getEnabled().size()
                + " | " + NativeBridge.status(),
                panelX + 12, fy, C_TEXT);

        AuditSnapshotPacket snap = AuditClientState.lastSnapshot;
        long age = snap == null ? -1 : System.currentTimeMillis() - AuditClientState.lastSnapshotMs;
        if (snap == null) {
            g.drawString(font, "SERVER: not installed (add mod to server for audit feedback)",
                    panelX + 12, fy + 14, C_DIM);
        } else if (age > 10000L) {
            g.drawString(font, "SERVER: stale " + (age / 1000) + "s", panelX + 12, fy + 14, C_OFF);
        } else {
            String race = ClientAudit.reloadRacePhaseLabel();
            String timing = ClientAudit.timingPhaseLabel();
            g.drawString(font, String.format("SERVER: cool=%d aim=%.2f shots=%d reload=%s race=%s timing=%s | DEBUG=%s",
                            snap.shootCooldown, snap.aimingProgress, snap.shootCount,
                            snap.reloadState, race == null ? "-" : race, timing == null ? "-" : timing,
                            AuditClientState.debugLog ? "ON" : "OFF"),
                    panelX + 12, fy + 14, C_ON);
        }
        String req = "[SNAP] request server state   [DEBUG] toggle client log";
        g.drawString(font, req, panelX + 12, fy + 28, C_DIM);
    }

    private void drawSmallButton(GuiGraphics g, int mouseX, int mouseY, int x, int y, int w, String label, int color) {
        boolean hover = inRect(mouseX, mouseY, x, y, x + w, y + 20);
        g.fill(x, y, x + w, y + 20, hover ? lighten(color) : color);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + 6, C_TEXT);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        int mx = (int) mouseX;
        int my = (int) mouseY;

        // 分类
        int cy = panelY + 40;
        for (String cat : CATS) {
            if (inRect(mx, my, panelX + 8, cy, panelX + sidebarW - 8, cy + 20)) {
                category = cat;
                scroll = 0;
                rebuildVisible();
                return true;
            }
            cy += 22;
        }

        // 链卡片
        if (category.equals("Chains")) {
            int ly = listY - scroll;
            for (AuditChain chain : AuditChain.values()) {
                if (inRect(mx, my, listX, ly, listX + listW, ly + CARD_H)) {
                    ClientAudit.activateChain(chain);
                    return true;
                }
                ly += CARD_H + CARD_GAP;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        // 侧栏按钮
        int by = panelY + PANEL_H - 78;
        if (inRect(mx, my, panelX + 8, by, panelX + sidebarW - 8, by + 20)) {
            ClientAudit.enableAll();
            TaczAuditClient.activeChain = null;
            return true;
        }
        if (inRect(mx, my, panelX + 8, by + 24, panelX + sidebarW - 8, by + 44)) {
            ClientAudit.disableAll();
            TaczAuditClient.activeChain = null;
            return true;
        }
        if (inRect(mx, my, panelX + 8, by + 48, panelX + sidebarW - 8, by + 68)) {
            AuditClientState.requestCount++;
            AuditNetwork.CHANNEL.sendToServer(new AuditRequestPacket());
            return true;
        }

        // 底部 SNAP / DEBUG 按钮（点文字区域）
        int fy = panelY + PANEL_H - 52 + 28;
        if (inRect(mx, my, panelX + 12, fy, panelX + 96, fy + 12)) {
            AuditClientState.requestCount++;
            AuditNetwork.CHANNEL.sendToServer(new AuditRequestPacket());
            return true;
        }
        if (inRect(mx, my, panelX + 110, fy, panelX + 200, fy + 12)) {
            AuditClientState.debugLog = !AuditClientState.debugLog;
            return true;
        }

        // 模块卡片
        int y = listY - scroll;
        for (AuditModule m : visible) {
            if (inRect(mx, my, listX, y, listX + listW, y + CARD_H)) {
                ClientAudit.toggle(m);
                return true;
            }
            y += CARD_H + CARD_GAP;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        int itemCount = category.equals("Chains") ? AuditChain.values().length : visible.size();
        int maxScroll = Math.max(0, itemCount * (CARD_H + CARD_GAP) - listH);
        scroll = Mth.clamp(scroll - (int) (delta * 12), 0, maxScroll);
        return true;
    }

    @Override
    public void onClose() {
        super.onClose();
        if (parent != null) {
            minecraft.setScreen(parent);
        }
    }

    private static boolean inRect(int px, int py, int x1, int y1, int x2, int y2) {
        return px >= x1 && px <= x2 && py >= y1 && py <= y2;
    }

    private static int lighten(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + 25);
        int g = Math.min(255, ((argb >>> 8) & 0xFF) + 25);
        int b = Math.min(255, (argb & 0xFF) + 25);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
