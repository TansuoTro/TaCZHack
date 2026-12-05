package com.taczaudit.client;

/** 预设攻击链：把多个模块组合成一个可一键触发的链式效果。 */
public enum AuditChain {
    SUPPRESS("Suppress", "高射速 + 低散布 + 无后坐 + 假位置",
            AuditModule.SPEED, AuditModule.AIM, AuditModule.NORCOC, AuditModule.CRITICALS),
    MELEE_COMBO("Melee Combo", "近战连发 + 假位置暴击 + 快速拔枪刷冷却",
            AuditModule.MELEE, AuditModule.CRITICALS, AuditModule.QUICKDRAW),
    RELOAD_RACE("Reload Race", "短促换弹竞态 + 安全窗口射击（不再锁死枪械）",
            AuditModule.RELOAD, AuditModule.CANCELRELOAD, AuditModule.FIRESELECT, AuditModule.SPEED),
    TIMING("Timing", "短促时序扰乱 + 安全窗口射击（不再只在换枪时开火）",
            AuditModule.SYNCSPAM, AuditModule.SPEED, AuditModule.BOLT),
    ITEM_ABUSE("Item Abuse", "伪造制造 + 装配 + 卸件，测物品所有权",
            AuditModule.CRAFT, AuditModule.REFIT, AuditModule.UNLOAD),
    GHOST("Ghost", "强制趴下 + 缩放 + 死亡射击，测状态机自洽",
            AuditModule.CRAWL, AuditModule.ZOOM, AuditModule.DEADSHOT);

    private final String display;
    private final String description;
    private final AuditModule[] modules;

    AuditChain(String display, String description, AuditModule... modules) {
        this.display = display;
        this.description = description;
        this.modules = modules;
    }

    public String getDisplay() { return display; }
    public String getDescription() { return description; }
    public AuditModule[] getModules() { return modules; }

    /** 激活整条链（先全关，再打开链内模块）。 */
    public void activate() {
        TaczAuditClient.disableAll();
        for (AuditModule m : modules) {
            TaczAuditClient.setEnabledRaw(m, true);
        }
        TaczAuditClient.setActiveChain(this);
    }

    public static AuditChain fromName(String s) {
        for (AuditChain c : values()) {
            if (c.name().equalsIgnoreCase(s)
                    || c.commandName().equalsIgnoreCase(s)) {
                return c;
            }
        }
        return null;
    }

    public String commandName() {
        return name().toLowerCase();
    }
}
