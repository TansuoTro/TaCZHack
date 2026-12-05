package com.taczaudit.client;

import com.sun.jna.Callback;
import com.sun.jna.Library;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.Structure;

import java.io.File;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class NativeBridge {

    public interface Driver extends Library {
        int tp_install();

        long tp_create(int side);

        void tp_destroy(long h);

        void tp_tick(long h, long nowMs, byte[] ctx, int len);

        void tp_set_module(long h, int id, boolean on);

        void tp_set_chain(long h, int id);

        void tp_set_hud(long h, boolean on);

        int tp_build_packet(long h, int moduleId, byte[] ctx, int len, byte[] out, int outCap);

        void tp_on_snapshot(long h, byte[] raw, int len);

        String tp_status(long h);

        void tp_set_callbacks(long h, TpCallbacks cb);

        int tp_local_tick(long h, byte[] ctx, int len);

        int tp_force_aim(long h, int isAim);

        int tp_quick_draw(long h);

        int tp_no_recoil(long h);

        int tp_get_active(long h);

        int tp_get_chain(long h);
    }

    // 与 C 侧 TpCallbacks 结构体一一对应：5 个独立函数指针。
    // 每个 Callback 只能有一个 public 方法（JNA 限制），因此拆成 5 个接口。
    @Structure.FieldOrder({"send", "shoot", "aim", "drawTime", "noRecoil"})
    public static class TpCallbacks extends Structure {
        public SendCb send;
        public ShootCb shoot;
        public AimCb aim;
        public DrawTimeCb drawTime;
        public NoRecoilCb noRecoil;

        public TpCallbacks() {
        }

        public TpCallbacks(SendCb send, ShootCb shoot, AimCb aim,
                           DrawTimeCb drawTime, NoRecoilCb noRecoil) {
            this.send = send;
            this.shoot = shoot;
            this.aim = aim;
            this.drawTime = drawTime;
            this.noRecoil = noRecoil;
        }
    }

    public interface SendCb extends Callback {
        void invoke(int type, Pointer data, int len);
    }

    public interface ShootCb extends Callback {
        void invoke();
    }

    public interface AimCb extends Callback {
        void invoke(int on);
    }

    public interface DrawTimeCb extends Callback {
        void invoke(Pointer out);
    }

    public interface NoRecoilCb extends Callback {
        void invoke();
    }

    private static Driver driver;
    private static long core;
    private static boolean installed;
    private static TpCallbacks callback;

    private NativeBridge() {
    }

    public static boolean isInstalled() {
        return installed;
    }

    public static long core() {
        return core;
    }

    public static boolean install() {
        if (installed) return true;
        try {
            File tmp = new File(System.getProperty("java.io.tmpdir"), "tacz_driver.dll");
            try (InputStream in = NativeBridge.class.getResourceAsStream("/native/tacz_driver.dll")) {
                if (in == null) return false;
                java.nio.file.Files.copy(in, tmp.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            System.setProperty("jna.library.path", tmp.getParent());
            driver = Native.load(tmp.getAbsolutePath(), Driver.class);
            int r = driver.tp_install();
            if (r != 0) return false;
            core = driver.tp_create(0);
            if (core == 0) return false;
            installed = true;
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setCallback(TpCallbacks cb) {
        callback = cb; // 保持强引用，防止 GC 回收 JNA 回调指针
        if (installed) driver.tp_set_callbacks(core, cb);
    }

    public static TpCallbacks callback() {
        return callback;
    }

    public static void tick(long nowMs, byte[] ctx) {
        if (installed) driver.tp_tick(core, nowMs, ctx, ctx.length);
    }

    public static void setModule(int id, boolean on) {
        if (installed) driver.tp_set_module(core, id, on);
    }

    public static void setChain(int id) {
        if (installed) driver.tp_set_chain(core, id);
    }

    public static void setHud(boolean on) {
        if (installed) driver.tp_set_hud(core, on);
    }

    public static String status() {
        return installed ? driver.tp_status(core) : "native-off";
    }

    public static int localTick(byte[] ctx) {
        return installed ? driver.tp_local_tick(core, ctx, ctx.length) : 0;
    }

    public static boolean forceAim(int isAim) {
        return installed && driver.tp_force_aim(core, isAim) != 0;
    }

    public static boolean quickDraw() {
        return installed && driver.tp_quick_draw(core) != 0;
    }

    public static boolean noRecoil() {
        return installed && driver.tp_no_recoil(core) != 0;
    }

    public static void onSnapshot(byte[] raw) {
        if (installed) driver.tp_on_snapshot(core, raw, raw.length);
    }

    public static int activeMask() {
        return installed ? driver.tp_get_active(core) : 0;
    }

    public static int chainId() {
        return installed ? driver.tp_get_chain(core) : -1;
    }

    public static byte[] packCtx(long nowMs, boolean isDead, boolean isSprinting, float sprintTimeS,
                                 double x, double y, double z, int lastAmmo, boolean hasGun, int gunAmmo,
                                 long baseTimestamp, float yaw, float pitch, float health) {
        ByteBuffer b = ByteBuffer.allocate(76).order(ByteOrder.LITTLE_ENDIAN);
        b.putLong(nowMs);
        b.putInt(isDead ? 1 : 0);
        b.putInt(isSprinting ? 1 : 0);
        b.putFloat(sprintTimeS);
        b.putDouble(x);
        b.putDouble(y);
        b.putDouble(z);
        b.putInt(lastAmmo);
        b.putInt(hasGun ? 1 : 0);
        b.putInt(gunAmmo);
        b.putLong(baseTimestamp);
        b.putFloat(yaw);
        b.putFloat(pitch);
        b.putFloat(health);
        return b.array();
    }
}
