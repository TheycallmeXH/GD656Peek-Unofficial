# GD656Peek (Enhanced Unofficial Fork)

[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1%20Forge-brightgreen.svg)](https://files.minecraftforge.net/)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

> **版权与原作者声明 / Original Author & Credits**
>
> 本项目是基于开源模组 **[GD656Peek](https://modrinth.com/mod/gd656peek)**（版本 `0.1.1-1.20.1-forge`，原作者：**Minecraft_GD656**，[GitHub](https://github.com/MinecraftGD656)）的非官方增强改版（Enhanced Unofficial Fork）。
>
> - 原项目主页：<https://modrinth.com/mod/gd656peek>
> - 原作者：`Minecraft_GD656`
> - 开源协议：遵循原项目 **[MIT License](LICENSE)** 协议开源。
> - 本改版保持 `mod_id = gd656peek`，可直接作为原版 `GD656Peek` 的无缝替代版本使用（多人联机需客户端与服务端均更新至协议 `v7`）。

---

## 核心特性（中文说明）

### 1. 帧级高刷平滑引擎 & 10 种 FPS 侧头曲线
- **告别 20Hz 折线顿挫**：渲染帧级 `DeltaTime` 视觉平滑，在 120Hz/144Hz/240Hz 高刷屏下零输入延迟、丝滑顺畅。
- **10 种可调平滑曲线**：
  1. `临界阻尼弹簧`（默认，丝滑无过冲、速度 $C^1$ 连续）
  2. `双级惯性阻尼`（$C^2$ 奶油级超丝滑，速度与加速度均连续）
  3. `微弹战术弹簧`（物理惯性微回弹）
  4. `正弦 S 型缓动`（柔和对称、低晕动症）
  5. `五次 S 型曲线`（Perlin Smootherstep，首尾零速度零加速度）
  6. `三次缓出`（经典干脆）
  7. `五次迅猛缓出`（R6S 极速闪身拉枪感）
  8. `过冲定格曲线`（可控枪感微回弹锁死）
  9. `指数极速衰减`（零延迟竞技）
  10. `线性匀速`
- **精细手感微调**：支持 **独立回正曲线**（如探出过冲 + 回正双级阻尼）、**探出/回正独立耗时**、**连续 Q↔E 跨侧直切倍率**、**惯性速度保留系数**、**曲线张力/陡峭度**与**过冲回弹强度**。

### 2. 连续 Q ↔ E 极致操控与防卡墙位移
- **零吞键连切**：长按模式默认 `后按优先（LATEST_KEY）`（彻底解决快速交替按 Q/E 重叠帧误回正），支持毫秒级 **输入缓冲（Input Buffer）** 与 **连续换向豁免冷却**。
- **暗区突围风格「顶墙自适应限幅探头」**：
  - 从未侧移前的锚点头部发射多点净空探测射线（含前后脸颊防门框/墙角穿模，自动区分半高矮墙与趴下高度）；
  - **完全顶死实墙**：剩余净空不足安全边距时限幅为 `0°`，无法向墙侧穿模歪头（另一侧开阔方向正常满幅歪头）；
  - **部分靠墙**：按实际剩余墙距平滑限制最大歪头角度与位移，走近墙面自动扶正、滑出墙角瞬间顺滑探出，且同步至服务端受击盒与第三人称模型。
- **Wall-Safe 真实位移回正**：追踪每次 `player.move` 的实际水平移动量，彻底修复原版“贴墙探头松手反推离掩体”与“探头期间转身 90° 后回正漂移”的问题。

### 3. 精细姿态拆分（支持陆地趴下歪头）与多模组深度兼容
所有模组联动均为**零硬依赖软反射 + 独立服务端安全隔离**：
- **陆地趴下 vs 水中游泳分离**：独立开关 `allowPeekWhenProne`（默认开启，自动覆盖 **TaCZ 趴下**、**ParCool 爬行**、原版 1 格通道爬行，配专属趴下滚转/侧移倍率、贴地骨骼防浮空与贴地受击盒）与 `allowPeekWhenSwimming`（默认关闭）。
- **[ParCool](https://modrinth.com/mod/parcool) 深度兼容**：自动识别并三分类 ParCool 动作——`Crawl` 走陆地趴下规则、`FastRun` 联动疾跑规则、`Slide`/`Dive`/`Roll`/`Dodge`/`WallRun`/`WallSlide`/`ClingToCliff`/`Vault` 等高机动动作默认自动平滑暂停回正并向 ParCool 全身动画让权，不把人推离墙面、骨骼不拧麻花。
- **[TaCZ](https://www.curseforge.com/minecraft/mc-mods/timeless-and-classics-zero) 及其多附属兼容**：
  - **三段式精准受击盒**：将侧头受击盒拆分为**下肢 AABB（非爆头）+ 旋转躯干 OBB（非爆头）+ 旋转头部 OBB（爆头）**，修复原版打胸口算爆头的问题，F3+B 三色线框可见（绿/蓝/红）；
  - **TaCZ 开镜连续插值**：按 `getClientAimingProgress` 平滑过渡腰射与开镜滚转倍率，支持半开镜自动探头预判；
  - **TaCZ Tweaks**：兼容同步滑铲拦截、手动斜握枪（`TiltGun`）滚转柔化、以及 `EntityUtil` Mixin 零冲突透传；
  - **TaCZ Additions**：兼容贴墙收枪（`GunTuck`）与自由瞄准（`FreeAim`）增量滚转；
  - **TaCZ First-to-Third / TaCZ: Labs / Z-Tweaks**：第三人称持枪模型同步倾斜、ADS 准星对齐、打开改装台/背包等 GUI 自动回正避让。
- **视角与飞行模组兼容**：第三人称默认保持水平不歪镜头（仅角色模型侧倾，可选开关滚转），通过官方 `IShoulderSurfingPlugin` 深度联动 **Shoulder Surfing Reloaded**（右侧头自动切右肩、左侧头自动切左肩，支持 PUBG 风格保持新肩位 / 临时切肩双模式 + 可调额外视角外移补偿并受 Shoulder Surfing 防穿墙保护）；同时兼容 `CameraOverhaul` 增量滚转、`FirstBody` 第一人称防穿模、`Do A Barrel Roll` 鞘翅与 **Gliders** 滑翔伞自动避让。

### 4. Cloth Config 4 页签可视化配置界面
- 可选软依赖 **Cloth Config**（未安装也不崩溃）：支持 Mods 列表「配置」按钮与可绑定快捷键打开，包含「手感与平滑度 / 视角与操控 / 自动探头与联动 / 姿态权限与服务端规则」4 个完整中英双语页签，单人存档保存即刻热生效。

---

## Overview (English)

An enhanced unofficial fork of **[GD656Peek](https://modrinth.com/mod/gd656peek)** (`0.1.1-1.20.1-forge`, original author: **Minecraft_GD656**, **MIT License**) for **Minecraft 1.20.1 (Forge)**.

### Highlights
- **High-Refresh Dynamics & 10 Smoothing Curves**: Frame-rate-independent visual roll with 10 distinct curves (`Critically Damped`, $C^2$ `Double Damped`, `Tactical Spring`, `Sine S-Curve`, `Quintic Smootherstep`, `Ease-Out Cubic`, R6S-style `Ease-Out Quint`, `Ease-Out Back`, `Exponential`, `Linear`), independent return curve, tension exponent, and overshoot bounce tuning.
- **Seamless Q ↔ E Switching & Arena Breakout Wall-Clearance Limiter**: `LATEST_KEY` hold overlap priority, millisecond input buffering, direction-switch cooldown bypass, **dynamic wall-clearance limiting** (leans only up to available wall gap; `0°` when flush against solid walls; synced to server hitbox/3rd-person), and **Wall-Safe Anchored Return** (zero wall push-back or yaw-turn return drift).
- **Prone vs. Swim Split & Multi-Mod Compatibility (Zero Hard Deps, Dedicated-Server Safe)**:
  - Separate land prone (`TaCZ` crawl / `ParCool` Crawl / 1-block crawl with grounded hitbox & prone skeleton) from water swimming.
  - Deep **ParCool** integration (`Crawl` / `FastRun` / auto-pause & animation yielding on `Slide`, `Roll`, `WallRun`, `Dodge`, `ClingToCliff`, `Vault`, etc.).
  - **TaCZ & Addons**: 3-part hitbox (legs + non-headshot torso OBB + headshot head OBB), continuous ADS roll scaling, `TaCZ Tweaks` (`SyncedSlide` & `TiltGun`), `TaCZ Additions` (`GunTuck` & `FreeAim`), **PUBG-style `ShoulderSurfing` integration** (horizon-level 3rd-person camera by default, auto left/right shoulder swap + wall-safe outward camera offset compensation), `CameraOverhaul`, `FirstBody`, `Do A Barrel Roll`, and `Gliders`.
- **Cloth Config 4-Tab UI**: Optional in-game GUI with live singleplayer hot-reload and full `zh_cn` / `en_us` localization.

---

## 构建说明 / Building from Source

需要 **JDK 17**（Minecraft 1.20.1 Forge）。

```bash
./gradlew test build
```

> 可选：将本地 `tacz-1.20.1-1.2.0-hotfix.jar` 与 `player-animation-lib-forge-1.0.2-rc1+1.20.jar` 放入 `libs/` 目录可离线加速构建；若未放置将自动从 CurseMaven 与 KosmX Maven 拉取。

## 开源协议 / License

本项目沿用原项目 **[GD656Peek](https://modrinth.com/mod/gd656peek)** 的 **[MIT License](LICENSE)**。感谢原作者 **Minecraft_GD656** 的开源贡献！
