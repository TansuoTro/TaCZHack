package com.taczaudit.client;

/**
 * TACZ 审计模块的统一定义。GUI / 命令 / 发包逻辑共用这一份真相源。
 *
 * intervalMs = 该模块在 client tick 中的最小发包间隔（0 表示纯 Mixin、无 tick 发包）。
 * 所有模块默认关闭；用户按需开启，验证服务端是否错误接受。
 */
public enum AuditModule {
    // ---- Combat（战斗）----
    SPEED("Speed", "Combat", "射速绕过：伪造 ±280ms 时间戳射击包", 20),
    AIM("Aim", "Combat", "瞄准伪造：强制 aim=true，散布压到 AIM 档", 100),
    DEADSHOT("Deadshot", "Combat", "死亡状态下仍可射击", 50),
    RUNSHOOT("Run & Gun", "Combat", "奔跑射击：伪造 aim 触发服务端 setSprinting(false) 压零 sprintTimeS", 50),
    NORCOC("No Recoil", "Combat", "取消相机后坐力，玩家朝向不被 TACZ 上抬", 0),
    MELEE("Melee Spam", "Combat", "高频近战包：绕过射击冷却的独立近战路径", 50),
    BOLT("Auto Bolt", "Combat", "高频拉栓包：无视栓动枪的拉栓间隔", 60),
    CRITICALS("Criticals", "Combat", "连续发假 Y 位置包，测试服务端是否信任客户端 Y 坐标", 200),

    // ---- Exploit（状态/时序）----
    SYNCSPAM("Sync Spam", "Exploit", "高频重发基准时间同步包，扰乱服务端时间窗", 100),
    RELOAD("Reload Spam", "Exploit", "高频换弹包，测试换弹竞态与弹药一致性", 100),
    CANCELRELOAD("Cancel Reload", "Exploit", "无成本取消换弹，测试换弹时间绕过", 100),
    QUICKDRAW("Quick Draw", "Combat", "快速换枪：拔枪/收枪动画时长压零（不发包，可与射击共存）", 0),
    FIRESELECT("Fire Select", "Exploit", "高频切换射击模式，测试状态机合法性", 100),
    ZOOM("Zoom Spam", "Exploit", "强制缩放包，测试无状态前置校验", 100),

    // ---- World（世界/物品）----
    CRAWL("Force Crawl", "World", "强制趴下状态，影响散布与碰撞判定", 100),
    CRAFT("Remote Craft", "World", "伪造制造包，测试配方与权限校验（需配方ID）", 500),
    REFIT("Remote Refit", "World", "伪造配件装配包，测试物品所有权校验", 500),
    UNLOAD("Remote Unload", "World", "伪造卸下配件包，测试物品所有权校验", 500);

    private final String display;
    private final String category;
    private final String description;
    private final int intervalMs;

    AuditModule(String display, String category, String description, int intervalMs) {
        this.display = display;
        this.category = category;
        this.description = description;
        this.intervalMs = intervalMs;
    }

    public String getDisplay() { return display; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public int getIntervalMs() { return intervalMs; }

    /** 命令名 = 枚举小写。 */
    public String commandName() { return name().toLowerCase(); }

    public static AuditModule fromCommand(String s) {
        for (AuditModule m : values()) {
            if (m.commandName().equalsIgnoreCase(s) || m.name().equalsIgnoreCase(s)) {
                return m;
            }
        }
        return null;
    }

    /** 会主动触发射击、依赖"枪可开火"的模块。 */
    public boolean isShooter() {
        return this == SPEED || this == RUNSHOOT || this == DEADSHOT;
    }

    /** 会让服务端进入"不可开火"状态的模块（拉栓/换弹/乱时间基准/切模式）。 */
    public boolean blocksShooting() {
        return this == BOLT || this == RELOAD || this == CANCELRELOAD
                || this == SYNCSPAM || this == FIRESELECT;
    }

    /**
     * 互斥判定：射击类与"阻断射击"类不能同开；多个射击触发器之间也互斥。
     * 其余模块（AIM/NORCOC/CRITICALS/MELEE/QUICKDRAW/CRAFT...）可自由并存。
     */
    public boolean conflictsWith(AuditModule other) {
        if (other == null || other == this) return false;
        if (isShooter() && other.isShooter()) return true;
        if (isShooter() && other.blocksShooting()) return true;
        if (blocksShooting() && other.isShooter()) return true;
        return false;
    }
}
