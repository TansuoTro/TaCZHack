# TACZ Audit

Minecraft Forge 1.20.1 平台的 TACZ 枪械模组审计 / 渗透测试 Mod（Java 17，Windows x64）。

本项目用于在受控测试环境中研究和验证 TACZ 服务端的射击时序、网络包校验与状态机一致性问题，配套漏洞分析文档供修复方参考。请勿用于未经授权的环境。

## 架构

- **Java 薄壳**：事件、Mixin、网络、GUI、命令（`@Mod` / `ClientAudit` / `AuditGui`）
- **Native 核心**：核心逻辑下沉到 C，通过 JNA 桥接（`NativeBridge` → `tacz_driver.dll`）
  - `driver`：解密内嵌 payload、手动内存映射 PE、导出转发
  - `payload`：模块状态机、时序调度、发包节奏、互斥规则
  - `crypto`：自写变换 + AES-256-GCM + KDF
- 详细设计见 [`docs/DESIGN.md`](docs/DESIGN.md)

## 构建

```bash
./gradlew build
```

产物：`build/libs/tacz-audit-client-1.0.0.jar`

> 运行环境（Forge 1.20.1）自带 JNA 5.12.1，`libs/jna-5.14.0.jar` 仅作编译期签名对齐，
> 不会打进 jar；TACZ 相关 stub 同样只在编译期使用，被打上 `exclude 'com/tacz/guns/**'`。

## 用法

客户端进服后按 `U` 打开模块 / 链面板，或用命令：

```
/tacaudit list        列出所有模块
/tacaudit chains      列出所有预设链
/tacaudit <模块|链>   开关模块 / 激活链
/tacaudit off         全部关闭
/tacaudit status      查看当前状态与 native 状态
/tacaudit snap        请求服务端审计快照（需服务端也安装本 Mod）
```

## 说明

- 运行环境需安装 TACZ 及默认枪包。
- Java 8 起需要 Java 17（Forge 1.20.1 要求）。
- 本地加密只抬高逆向成本，不等于不可破解；详见 `docs/DESIGN.md` 的安全边界声明。
