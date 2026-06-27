# SkyblockLite

> **这个项目已经终止。**

为 Hypixel Skyblock 设计的 Fabric 1.21.10 客户端辅助模组。包含模块系统、HUD 引擎、VapeLite 风格 ClickGUI，以及针对 Skyblock 玩法的宏、路线、Failsafe 和远程控制等功能。

## 功能概览

### 模块系统

基于 `Module` 基类的可扩展模块框架，支持按类别管理、键位绑定和设置项。已实现的模块包括：

| 类别 | 模块 | 说明 |
|------|------|------|
| Render | FullBright | 全亮照明 |
| Render | NameProtect | 隐藏玩家名称 |
| Render | Superpairs Solver | Superpairs 小游戏自动配对 |
| World | TimeChanger | 自定义世界时间 |
| Macro | AutoFish | 自动钓鱼 |
| Macro | HarpBot | 竖琴小游戏自动弹奏 |
| Macro | AutoGalatea | 自动 Galatea |
| Macro | AutoSell | 自动售卖物品 |
| Macro | AutoExperiment | 自动实验台 |
| Macro | BeachBallBot | 沙滩球小游戏 |
| Failsafe | Failsafe | 异常检测与自动保护 |

### 路线系统 (Route)

- 支持录制和回放行走路线，用于重复性任务自动化
- 两种模式：`NORMAL`（普通行走）和 `AOTV`（Aspect of the End / Aspect of the Void 传送）
- 路线数据以 JSON 存储在 `<游戏目录>/skyblocklite/routes/` 下
- 支持路线渲染（世界内可视化路径和节点）

### 操作录制 (Reaction)

- 可录制玩家操作序列并回放
- 支持多种操作类型的存储与重放

### Failsafe 系统

检测异常情况并自动保护，包括：

- **位置/视角被强制修改** — 防止被传送或卡住
- **背包已满** — 及时提醒
- **服务器断连** — 自动通知远程端

触发时可通过 WebSocket 推送告警到 QQ 机器人，并自动截图。

### 远程控制

通过 WebSocket 服务器实现远程管理：

- QQ 机器人集成，推送游戏聊天消息和 Failsafe 告警
- 远程执行断连、配置修改等命令
- Failsafe 触发时自动截图并推送
- Token 认证保障安全

### HUD 系统

可拖拽的屏幕 HUD 元素，支持编辑模式：

- Watermark（水印）
- ArrayList（模块列表）
- Coords（坐标显示）

### ClickGUI

VapeLite 暗色主题的点击式 GUI：

- 左侧分类导航
- 中间模块卡片（点击切换启用，箭头打开设置）
- 右侧设置面板（布尔开关、数值滑块、枚举下拉、颜色选择等）
- 可拖拽标题栏

### 命令系统

游戏内命令：

| 命令 | 说明 |
|------|------|
| `/sl toggle <module>` | 切换模块 |
| `/sl bind <module> <key>` | 绑定键位 |
| `/sl route ...` | 路线管理（录制/回放/删除等） |
| `/sl record ...` | 操作录制 |
| `/sl failsafe ...` | Failsafe 管理 |
| `/sl hud` | 切换 HUD 编辑模式 |
| `/sl say <msg>` | 发送消息 |
| `/sl namep <name>` | NameProtect 设置 |

## 项目结构

```
skyblocklite/src/main/java/com/skyblocklite
├── SkyblockLite.java              // ModInitializer
├── SkyblockLiteClient.java        // ClientModInitializer（启动管理器和键位）
├── module/
│   ├── Module.java                // 模块基类
│   ├── ModuleManager.java         // 模块注册与 tick 调度
│   ├── Category.java              // 模块分类枚举
│   ├── settings/                  // 设置项类型（Boolean/Double/Integer/Enum/Color/String/StringList）
│   └── implement/
│       ├── render/                // FullBright, NameProtect, Superpairs Solver
│       ├── world/                 // TimeChanger
│       ├── macro/                 // AutoFish, HarpBot, AutoGalatea, AutoSell, AutoExperiment, BeachBallBot
│       └── failsafe/             // FailsafeModule
├── route/
│   ├── Route.java                 // 路线数据
│   ├── RouteNode.java             // 路线节点
│   ├── RouteMode.java             // NORMAL / AOTV
│   ├── RouteRecorder.java         // 路线录制
│   ├── RoutePlayer.java           // 路线回放
│   ├── RouteRenderer.java         // 路线渲染
│   ├── RouteStore.java            // 路线文件 I/O
│   ├── RouteSettings.java         // 路线设置
│   └── RouteSettingsHolder.java
├── reaction/
│   ├── Action.java                // 操作类型
│   ├── ReactionRecorder.java      // 操作录制
│   ├── ReactionPlayer.java        // 操作回放
│   └── ReactionStore.java         // 录制文件 I/O
├── failsafe/
│   ├── Failsafe.java              // Failsafe 接口
│   ├── FailsafeManager.java       // Failsafe 管理
│   ├── FailsafeLog.java           // 日志
│   ├── EmergencyType.java         // 异常类型枚举
│   └── impl/                      // PositionRotation, InventoryFull, Disconnect
├── remote/
│   ├── RemoteConfig.java          // 远程控制配置
│   ├── RemoteControlManager.java  // WebSocket 服务器管理
│   ├── RemoteDispatcher.java      // 远程命令分发
│   ├── RemoteEventBus.java        // 事件总线
│   ├── RemoteTask.java            // 异步任务
│   └── ScreenshotUtil.java        // 截图工具
├── config/
│   └── ConfigManager.java         // 配置持久化
├── command/
│   ├── Command.java               // 命令基类
│   ├── CommandManager.java        // 命令注册
│   └── commands/                  // Toggle, Bind, Route, Record, Failsafe, Hud, Say, NameP
├── hud/
│   ├── HudElement.java            // HUD 元素基类（9 锚点，编辑模式拖拽）
│   ├── HudManager.java            // HUD 注册/渲染/编辑
│   ├── Anchor.java
│   └── impl/                      // Watermark, ArrayList, Coords
├── gui/clickgui/
│   └── ClickGUIScreen.java        // VapeLite 主题 ClickGUI
├── event/
│   ├── GameEventManager.java
│   └── impl/ModuleToggleEvent.java
├── util/
│   ├── RenderUtil.java            // DrawContext 绘制工具
│   ├── ColorUtil.java
│   ├── ChatUtils.java
│   └── KeyUtil.java
└── mixin/
    ├── InGameHudMixin.java        // HUD 渲染层
    ├── ChatScreenMixin.java
    ├── HandledScreenMixin.java
    ├── ClientPlayNetworkHandlerMixin.java
    ├── MinecraftClientDisconnectMixin.java
    ├── PlayerPositionLookMixin.java
    ├── FullBrightMixin.java
    ├── TextRendererMixin.java
    └── WorldTimeMixin.java
```

## 默认键位

| 功能 | 按键 |
|------|------|
| 打开 ClickGUI | Right Shift |
| 切换 HUD 编辑 | Right Ctrl |

## 技术栈

- Minecraft 1.21.10 + Fabric Loader
- Yarn Mappings
- Fabric Loom 构建插件
- Gson（配置与数据序列化）
- Java WebSocket（远程控制）
