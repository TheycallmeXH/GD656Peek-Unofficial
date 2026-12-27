# GD656Peek (Enhanced Unofficial Fork)

[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1%20Forge-brightgreen.svg)](https://files.minecraftforge.net/)
[![Version](https://img.shields.io/badge/Release-v1.0.0-blue.svg)](https://github.com/TheycallmeXH/GD656Peek-Unofficial/releases)
[![License](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

> **版权与原作者声明 / Original Author & Credits**
>
> 本项目是基于开源模组 **[GD656Peek](https://modrinth.com/mod/gd656peek)**（版本 `0.1.1-1.20.1-forge`，原作者：**Minecraft_GD656**，[GitHub](https://github.com/MinecraftGD656)）的非官方增强改版（Enhanced Unofficial Fork）。
>
> - 原项目主页：<https://modrinth.com/mod/gd656peek>
> - 原作者：`Minecraft_GD656`
> - 开源协议：遵循原项目 **[MIT License](LICENSE)** 协议开源。
> - 本改版保持 `mod_id = gd656peek`，可直接作为原版 `GD656Peek` 的无缝替代版本使用（多人联机需客户端与服务端均更新至协议 `v9`）。

---

## 核心特性（中文说明）

### 1. C2 双级惯性阻尼超丝滑引擎（高刷零延迟）
- **告别 20Hz 折线顿挫**：在每渲染帧 `RenderTickEvent(Phase.START)` 按真实 `DeltaTime` 严格单步推进，120Hz/144Hz/240Hz 高刷屏丝滑无输入延迟。
- **纯净 C2 双级惯性阻尼**：速度与加速度全连续、零过冲、无抽搐，开箱即享电影级奶油顺滑手感（默认 `探出 0.28s / 回正 0.24s / 倾角 13.5°`），支持自由微调耗时、角度、张力与弧线下沉量。
- **零延迟瞬间回弹**：松开 Q/E 瞬间立即清除向外残留动量，且回正速度不受服务端防瞬移下限拖慢；连续 Q↔E 换向平滑无缝、零吞键。
- **蹲起丝滑过渡**：站立 ↔ 潜行 ↔ 趴下切换时，镜头滚转与侧移幅度均走独立临界阻尼通道平滑过渡，同时为自动探头提供姿态切换防抖保护期。

### 2. 歪头双脚不动 + 暗区风格顶墙自适应限幅 + 墙角架枪减后坐力
- **歪头双脚不动（默认开启）**：歪头时不推动脚底坐标（站在屋檐/悬崖边不会滑落，也不发多余脚步声），仅上半身骨骼模型、第一人称摄像机、TaCZ 子弹出生点及三段式受击盒同步探出，并内置防穿墙射线保护。
- **暗区突围风格「顶墙自适应限幅探头」**：
  - 按实际剩余墙距平滑限制最大歪头幅度；完全贴死实墙时限幅为 `0°`（另一侧空旷方向仍可正常满幅歪头）。
- **墙角架枪减后坐力增益（可配置，服务端同步）**：
  - 倚靠墙角或门框探头瞄准且不在空中时，为 TaCZ 枪械提供适度后坐力稳定增益（默认垂直后坐力 `×0.82`、水平后坐力 `×0.80`，支持在配置中开关、调整倍率及切换是否要求贴近掩体）；采用 `@ModifyArg` 与 `TaCZ Additions` / `TaCZ Tweaks` 后坐力系统无冲突叠乘。
- **连续 Q ↔ E 极致操控**：长按模式默认 `后按优先（LATEST_KEY）`，支持毫秒级输入缓冲、连续换向豁免冷却、以及下蹲按住 Shift/C 时的底层 GLFW 键位兜底防吞键。

### 3. 全生态模组深度兼容（零硬依赖 & 独立服务端安全）
- **TaCZ & TaCZ Additions**：
  - **三段式精准受击盒**：拆分下肢 AABB（非爆头）+ 旋转躯干 OBB（非爆头）+ 旋转头部 OBB（爆头），修复打胸口算爆头的问题，F3+B 三色线框可视化；
  - **顶墙收枪兼容**（`GunTuckMathMixin`）：将 `TaCZ Additions` 枪口顶墙检测起点重定向至真实歪头眼位，告别墙角探头“顶空气墙开不了镜”；
  - **镭射激光点兼容**（`LaserDotHandlerMixin`）：本地与联机远程玩家的激光落点均实时跟随歪头眼位，与歪头后的枪口激光束精确重合；
  - 兼容开镜进度连续插值、`FreeAim` 增量滚转、以及 `TaCZ Tweaks` 斜握枪（`TiltGun`）柔化。
- **Tactical Movement Renewed（`taczadvanced`）**：
  - `TaczAdvancedEventsMixin` 自动将 `tick()` 与 `renderHand()` 的 1 格顶墙检测起点重定向至真实歪头眼位，不再在墙角探头时误收枪。
- **Shoulder Surfing Reloaded 越肩视角深度联动**：
  - 第三人称默认保持水平不歪镜头（仅角色模型侧倾，可选开启滚转）；
  - 官方 `IShoulderSurfingPlugin` 接入：右侧头自动切右肩、左侧头自动切左肩（PUBG 风格保持新肩位 / 临时切肩双模式）+ 可调额外外移补偿；
  - **第一人称 ↔ 越肩视角瞄准点对齐**（`shoulderSurfingAimPointSync`，默认开启）：按切前真实视线射线采样三维世界目标点（兼顾方块与实体），自动校准越肩摄像机朝向，消除越肩横向偏移造成的准星跳变。
- **First Body 第一人称身体显示**：
  - `FirstBodyClientMixin` 在歪头时按实际侧移幅度动态放宽水平分离阈值，即使大侧移（如 `0.85` 格）歪头低头也清晰显示身体与防具，且保留原版自由视角隐藏保护。
- **ParCool & 姿态精细拆分**：
  - 陆地趴下（`TaCZ` 趴下 / `ParCool` 爬行 / 1 格通道）与水中游泳独立拆分；
  - `ParCool` 滑铲/翻滚/蹬墙跑/抓墙/闪避等高机动动作自动平滑回正并让权给全身动画；
  - 兼容 `Do A Barrel Roll` 鞘翅、`Gliders` 滑翔伞、`CameraOverhaul`。

### 4. Cloth Config 4 页签可视化配置界面
- 可选软依赖 **Cloth Config**（未安装也不崩溃），支持 Mods 列表「配置」按钮与快捷键打开，单人存档保存即刻热生效。

---

## Overview (English)

An enhanced unofficial fork of **[GD656Peek](https://modrinth.com/mod/gd656peek)** (`0.1.1-1.20.1-forge`, original author: **Minecraft_GD656**, **MIT License**) for **Minecraft 1.20.1 (Forge)**.

### Highlights (`v1.0.0`)
- **Pure C2 Double-Damped High-Refresh Engine**: Frame-rate-independent `RenderTickEvent` visual dynamics with zero overshoot, instant zero-hesitation rebound, silky Q ↔ E reversals, and smoothed standing/crouch/prone transitions.
- **Stationary Feet + Dynamic Wall-Clearance Lean + Corner-Brace Recoil Bonus**:
  - Feet remain planted on ledges while camera, TaCZ bullet spawn origin, and 3-part hitbox (`lowerBody` + non-headshot `torso` OBB + headshot `head` OBB) shift with wall-clip safety.
  - Arena Breakout-style dynamic wall-clearance limiting scales lean angle & offset to available space (`0°` when flush against walls).
  - **Configurable Corner-Brace Recoil Reduction**: subtle TaCZ vertical/horizontal recoil stabilization when leaning around corners or doorframes (server-synced, composable with `TaCZ Additions` / `TaCZ Tweaks`).
- **Zero-Hard-Dep Multi-Mod Compatibility (Dedicated-Server Safe)**:
  - **TaCZ Additions**: leaned eye-position compatibility for both `GunTuckMath` (no false corner ADS blocking) and `LaserDotHandler` (local & remote laser dots follow lean).
  - **Tactical Movement Renewed (`taczadvanced`)**: leaned eye-position compatibility for wall-tuck checks in `tick()` and `renderHand()`.
  - **Shoulder Surfing Reloaded**: horizon-level 3rd-person camera by default, PUBG-style auto shoulder swap + outward offset compensation, and **3D aim-point parallax sync** on First-Person ↔ ShoulderSurfing transitions.
  - **First Body (`firstbody`)**: dynamically expands the horizontal camera-to-feet guard during lean so the first-person body stays visible even at large lateral offsets.
  - **ParCool / TaCZ Tweaks / CameraOverhaul / Do A Barrel Roll / Gliders**: prone vs. swim split, parkour auto-pause, and conflict-free animation/camera integration.
- **Cloth Config 4-Tab GUI**: Full `zh_cn` & `en_us` localization with live singleplayer hot-reload.

---

## 构建说明 / Building from Source

需要 **JDK 17**（Minecraft 1.20.1 Forge）。

```bash
./gradlew clean test build
```

## 开源协议 / License

本项目沿用原项目 **[GD656Peek](https://modrinth.com/mod/gd656peek)** 的 **[MIT License](LICENSE)**。感谢原作者 **Minecraft_GD656** 的开源贡献！
