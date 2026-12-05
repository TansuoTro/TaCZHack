# TACZ Audit 客户端 Native 化与加密加载设计（最终版）

状态：接口冻结待评审
适用范围：`tacz-audit-client`（Minecraft Forge 1.20.1, Java 17, Windows x64）
方案：内存 PE 映射 + 自写变换叠加 AES-256-GCM + JNA 桥（纯用户态，无内核驱动）

---

## 1. 目标与范围

### 1.1 目标

- 把核心逻辑从 Java 下沉到 C++，抬高反编译门槛。
- 磁盘上不出现明文 payload；payload 运行时解密后**手动映射**到本进程，不落盘、不进模块列表。
- Java 侧只做薄壳（事件、Mixin、网络、GUI），业务决策全部在 native。
- 加密采用「自写变换层 + AES-256-GCM」，密钥与环境绑定。

### 1.2 明确无法保护的部分

以下必须留在 Java，靠**混淆**降低暴露面：

- `@Mod` 入口、`@SubscribeEvent` 事件、命令注册、GUI 渲染、HUD。
- 5 个 Mixin 注入点（字节码注入无法用 C++ 表达）。
- Forge `SimpleChannel` 注册与实际收发、`NetworkHandler.CHANNEL.sendToServer`。
- `FriendlyByteBuf` 编码/解码。

### 1.3 安全边界声明

本地加密只能**抬高逆向成本**，无法做到不可逆。密钥种子必须存在于 `driver.dll` 内，逆向者可提取。若需真正保密，需要在线激活/授权服务器（超出本设计范围）。

---

## 2. 总体架构

```
Minecraft 进程 (JVM, x64)
├─ Java 薄壳 (taczaudit.jar, 混淆)
│   ├─ @Mod / 事件 / Mixin / GUI / 命令
│   ├─ 启动：从 jar 提取 driver.dll → System.load(绝对路径)
│   ├─ JNA: Native.load(driver, Driver.class)
│   └─ Driver.I.tp_*  ⇄  JNA  ⇄  driver.dll (C 转发层)
│
└─ driver.dll  (正常 LoadLibrary, 未加密/轻度保护)
    ├─ 内嵌 payload 密文 (PE 资源段)
    ├─ tp_install():
    │     1) 读取内嵌密文
    │     2) KDF → KEK → 解出 DEK
    │     3) AES-256-GCM 解密 + tag 校验
    │     4) 自写逆变换 → 明文 PE
    │     5) 手动映射 PE 到本进程（无 LoadLibrary）
    │     6) 解析 payload 导出表 → 函数指针表
    ├─ 导出 tp_* 包装函数，转发到 payload 函数表
    └─ 通过 JNA Callback 结构回调用 Java
         └─ payload.dll (纯 C ABI 核心, 不依赖 JNI/JavaVM)
```

**关键分工**：

- `driver.dll` 是**正常模块**（可被 `LoadLibrary`），但不含核心逻辑，只含加载器 + 转发层。
- `payload.dll` 从不以文件形式出现，映射后无模块记录。
- payload **不依赖 JNI**，回调通过函数指针（JNA `Callback` 地址）传入，因此映射器只需解析 `kernel32/ntdll`。

---

## 3. 组件划分

| 组件 | 语言 | 位置 | 职责 |
|---|---|---|---|
| Java 壳 | Java 17 | `src/main/java` | 事件、Mixin、网络、GUI、命令；全部决策调 JNA |
| driver | C/C++ | `src/main/cpp/driver` | 释放/解密 payload、PE 映射、导出转发 |
| payload | C/C++ | `src/main/cpp/payload` | 核心状态机、时序、协议、加密 |
| crypto | C | `src/main/cpp/crypto` | ARX 变换、AES-256-GCM、KDF |
| packer | Python | `tools/pack_payload.py` | payload → 加密 → 嵌入 driver 资源 |

---

## 4. payload 容器格式

```c
// 小端
struct PayloadBlob {
    u32  magic;            // 'TPAY' = 0x59415054
    u16  version;          // 1
    u16  flags;            // bit0: 压缩, bit1: 绑定环境
    u32  origSize;         // 明文 PE 长度
    u32  cipherSize;       // AES 密文长度
    u8   salt[16];         // KDF salt
    u8   iv[12];           // GCM IV
    u8   tag[16];          // GCM tag
    u8   wrappedKey[32];   // KEK 包裹的 DEK（可选）
    u32  xformId;          // 自写变换标识
    u8   data[];           // 密文区
};
```

### 4.1 打包顺序（构建期）

1. `payload.dll` →（可选 LZNT 压缩）→ 明文
2. 自写变换（§5）→ 中间量
3. AES-256-GCM(DEK) → 密文 + tag
4. DEK 用 KEK 包裹（KEK 由 KDF 派生）
5. 写入 `PayloadBlob`，嵌入 driver 资源段

### 4.2 解包顺序（运行期）

逆序执行：KDF → KEK → 解 DEK → GCM 解密 + tag 校验 → 自写逆变换 → 明文 PE。

---

## 5. 自写变换层

独立于 AES 的混淆层：**ARX 密钥流 XOR + 密钥派生 S-box 替换 + 每块循环移位**。

```c
#define XFORM_BLOCK 64
void xform_forward (u8* p, size_t n, const u8 key[32], u64 nonce);
void xform_inverse(u8* p, size_t n, const u8 key[32], u64 nonce);
```

- 每 64B 块：先与自定义 ARX keystream XOR，再按 key 派生 S-box 做字节替换，最后块内循环移位 `rot = key[i % 32] & 7`。
- 逆变换严格可逆。
- 密钥与 AES 密钥不同源（由 KDF 派生两个子键）。
- **定位**：仅作混淆层，强度依赖 AES，不得当作主加密。

---

## 6. 密钥派生（KDF）

```c
// KEK = KDF(seed_material, salt)
// seed_material 来源（多因子，避免单一 HWID 锁死）：
//   - 卷序列号 / 机器 SID 的 HMAC
//   - driver 内部分 3 段存储、运行时拼接（磁盘不连续）
//   - 可选：离线许可证文件
// KDF: HMAC-SHA256 迭代 60000 次 + 自写置换
```

派生两个子键：`KEK`（解 DEK）与 `XKEY`（自写变换）。

---

## 7. 内存 PE 映射器

`driver.dll` 解密得到 PE 映像后：

```c
MapResult map_pe(const u8* pe, size_t n) {
    // 1. 校验 DOS/NT 头，申请 RW 内存（SizeOfImage）
    // 2. 拷贝 headers；按 SectionTable 拷入各节
    // 3. 应用 base relocations（AMD64 重定位类型）
    // 4. 解析导入表：遍历 IID，LoadLibraryA + GetProcAddress 填 IAT
    //    - 仅需 kernel32/ntdll；payload 不得依赖 jvm.dll
    // 5. 修复 section 内存属性（RX/RW/R）
    // 6. 调用 DllMain(hinst, DLL_PROCESS_ATTACH)
    // 7. 解析导出表（EAT）→ 填充函数指针表
    // 8. 可选：擦除 PE 头（抗内存扫描）
}
```

- 不调用 `LoadLibrary(payload)`，避免模块记录。
- 映射前校验 PE 机器类型为 AMD64。
- 映射失败 → `tp_install` 返回错误码，Java 壳禁用 native 功能。

---

## 8. driver 转发层

`driver.dll` 导出 C ABI 包装函数，内部查 payload 函数表：

```c
static TpExports g_exports;   // 由 map_pe 解析 EAT 填充

int tp_install(void) {
    PayloadBlob* blob = read_embedded();          // 资源段
    u8* pe = decrypt_and_unwrap(blob);            // §4.2 + §5
    if (!pe) return -1;
    if (map_pe(pe, blob->origSize) != MAP_OK) return -2;
    return resolve_exports(&g_exports) ? 0 : -3;
}

void tp_tick(AuditCore* c, i64 nowMs) { g_exports.tick(c, nowMs); }
// ... 其余 tp_* 同理
```

---

## 9. JNA 桥（Java 侧）

### 9.1 Driver 接口

```java
import com.sun.jna.*;

public interface Driver extends Library {
    Driver I = Native.load("driver", Driver.class);   // x64

    int  tp_install();                       // 解密+映射+建表；0=成功
    long tp_create(int side);                // 0=client, 1=server
    void tp_destroy(long h);
    void tp_tick(long h, long nowMs);        // 每 client tick
    void tp_set_module(long h, int id, boolean on);
    void tp_set_chain(long h, int id);
    void tp_set_hud(long h, boolean on);
    int  tp_build_packet(long h, int moduleId, byte[] ctx, byte[] out);
    void tp_on_snapshot(long h, byte[] raw, int len);
    String tp_status(long h);
    void tp_set_callbacks(long h, NativeCb cb);

    // Mixin 专用
    int  tp_local_tick(long h);              // Shoot/Aim 注入
    int  tp_force_aim(long h, int isAim);    // MixinLocalPlayerAim
    int  tp_quick_draw(long h);              // MixinLocalPlayerDraw
    int  tp_no_recoil(long h);               // MixinCameraSetupEvent
}
```

### 9.2 回调接口

```java
public interface NativeCb extends Callback {
    void send(int type, byte[] data, int len);   // → NetworkHandler.sendToServer
    void shoot();                                 // → operator.shoot()
    void aim(boolean on);                         // → operator.aim(on)
    void drawTime(LongByReference out);           // QUICKDRAW 回写 0
    void noRecoil();
}
```

```c
// payload 侧
typedef struct {
    void (*send)(int type, const u8* data, int len);
    void (*shoot)(void);
    void (*aim)(int on);
    void (*drawTime)(i64* out);
    void (*noRecoil)(void);
} TpCallbacks;
void tp_set_callbacks(AuditCore* c, const TpCallbacks* cb);
```

### 9.3 约束

- `NativeCb` 实例必须 **static final 强引用**，防止 GC 后野指针。
- 所有 `tp_tick` 由 Java 线程调用，回调同步回到同一线程；payload 不得自起线程。
- JNA / driver / payload / JVM 必须同为 **x64**。
- `jna.jar` 打包进 mod（或 shaded）。

---

## 10. payload C ABI（导出表）

```c
typedef struct AuditCore AuditCore;

AuditCore* tp_create(int side);
void       tp_destroy(AuditCore* c);
void       tp_tick(AuditCore* c, i64 nowMs);
void       tp_set_module(AuditCore* c, int id, int on);
void       tp_set_chain(AuditCore* c, int id);
void       tp_set_hud(AuditCore* c, int on);
int        tp_build_packet(AuditCore* c, int moduleId, const u8* ctx, int ctxLen,
                           u8* out, int outCap);
void       tp_on_snapshot(AuditCore* c, const u8* raw, int len);
const char* tp_status(AuditCore* c);
void       tp_set_callbacks(AuditCore* c, const TpCallbacks* cb);

int  tp_local_tick(AuditCore* c);
int  tp_force_aim(AuditCore* c, int isAim);
int  tp_quick_draw(AuditCore* c);
int  tp_no_recoil(AuditCore* c);
```

### 10.1 数据跨边界约定

- 一律 `byte[]` / 基本类型，**不传 Java 对象**。
- `ctx` 由 Java 侧打包（如 `baseTimestamp`、坐标、弹药数），因为 native 无法访问 Java 对象。
- `out` 为 native 产出的包体，Java 交 Forge 通道发送。
- `raw` 快照采用自定义二进制格式，字段顺序与 `AuditSnapshotPacket` 一致。

---

## 11. Java 壳改造清单

| 现状 | 改造 |
|---|---|
| `ClientAudit.onClientTick` | 只调 `tp_tick(h, now)`；链/模块/时序全在 native |
| `ClientAudit.fireModule` | 删除，由 native `tick` 决策后回调 `send/shoot/aim` |
| `ClientAudit.sendExploitShoot` | 移入 native（±280ms、速率统计） |
| `AuditModule/AuditChain` | 保留枚举（Java 需 ordinal/显示名），互斥/激活逻辑下沉 native |
| 5 个 Mixin | 方法体改为一行 `tp_local_tick/tp_force_aim/tp_quick_draw/tp_no_recoil` |
| `AuditGui` / HUD | 保留渲染；读 `tp_status(h)` 显示，不再读静态字段 |
| `ServerAudit.capture` | 采集逻辑移 native，Java 只回传 `byte[]` |
| `AuditNetwork` | 保留通道；`tp_build_packet` 产出的 `byte[]` 交 Forge 发送 |
| 静态统计字段 | 移入 native 状态结构，Java 只读字符串 |

### 11.1 混淆要求（否则前功尽弃）

- 类/方法/字段改名。
- 字符串加密（模块名、命令名、`±280` 等语义串）。
- 控制流平坦化（建议商业混淆器或 ProGuard 变体）。
- JNA 接口名与 C 导出同名但语义中性（`tp_*`）。

---

## 12. 加载时序

```
1. Minecraft 启动 → Forge 加载 mod → @Mod 构造
2. Java: 从 jar 提取 driver.dll 到临时目录
3. Java: System.load(绝对路径)
4. JNA: Native.load(driver, Driver.class)
5. Driver.I.tp_install()  → 解密 + 映射 + 建函数表
      ├─ 成功 → tp_create(side)
      └─ 失败 → 禁用 native 功能并提示（不半可用）
6. 事件循环: tp_tick / tp_set_module / tp_local_tick ...
7. 进程退出: 可选删除临时 driver.dll
```

- driver.dll 落盘可接受（非核心）；payload 永不落盘。
- 只支持 `windows-x64`；其他平台拒绝加载。

---

## 13. 构建与打包

```
tacz-audit-client/
├─ src/main/cpp/
│   ├─ driver/        # 加载器 + PE 映射器 + KDF + 变换层
│   ├─ payload/       # 核心逻辑 + 导出表
│   ├─ crypto/        # ARX 变换 + AES-GCM + KDF
│   └─ CMakeLists.txt # MSVC x64, /O2, strip
├─ src/main/java/...  # 薄壳
├─ src/main/resources/native/driver.dll
└─ tools/pack_payload.py
```

- `build.gradle` 增加 CMake 任务（Windows x64），打包前执行 `pack_payload.py`。
- jar 内只放 `driver.dll`（payload 密文嵌入其中，不单独出现）。

---

## 14. 实施里程碑

| 阶段 | 内容 | 产出 |
|---|---|---|
| M1 | 接口冻结（本文档 + JNA 头 + 打包格式） | 评审通过 |
| M2 | crypto 库：ARX 变换 + AES-GCM + KDF 单元测试 | 独立测试全绿 |
| M3 | PE 映射器 + 纯 C payload 骨架 | 本进程映射成功 |
| M4 | driver 内嵌 + 解密 + 映射 + 导出转发 | `driver.dll` 可 load |
| M5 | JNA 桥 + Java `Driver`/`NativeCb` | 空核心跑通 |
| M6 | 移植状态机/时序/协议（18 模块 / 6 链 / 快照） | 功能对齐旧版 |
| M7 | Java 壳改造 + 混淆 + 字符串加密 | jar 无可读敏感串 |
| M8 | 联调 + 内存 dump/反逆向测试 + 打包 | 验收 |

---

## 15. 风险与对策

| 风险 | 对策 |
|---|---|
| EDR/杀软报内存映射 PE | 避免 RWX、映射后改 RX；driver 签名；行为分散 |
| Java 壳暴露设计意图 | 强混淆 + 字符串加密 + 反射注册 JNA 接口 |
| 密钥被提取 | 分段种子 + 白盒常量 + 可选在线激活 |
| 加载时序竞争 | `tp_install` 同步完成；失败即禁用 |
| PE 映射兼容性 | 只支持 x64；映射前校验机器类型 |
| JNA 回调 GC | `static final` 强引用 + 同线程调用 |
| native 崩溃 | 核心异常回调 Java，避免 JVM crash |

---

## 16. 验收标准

1. 磁盘上 `driver.dll` 内无明文 payload；payload 密文 + tag 校验。
2. payload 不落盘、不出现在模块列表。
3. Java 壳混淆后无 `SPEED / RELOAD_RACE / ±280` 等可读语义串。
4. 18 模块 / 6 链行为与现版一致；服务端快照字段一致。
5. 内存 dump 需绕过映射器/反 dump 才能还原 PE。
6. JNA 回调无 GC 崩溃；x64 一致性检查通过。
