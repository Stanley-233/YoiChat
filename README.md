# YoiChat

YoiChat 是为 ACode 开发的 **Minecraft Java 26.3** 语音模组，支持 Fabric 和 NeoForge。普通语音可以听到同维度 **32 格以内**的玩家，声音随说话者移动和距离衰减。组队后只能听到队友，支持跨距离、跨维度通话。

麦克风默认关闭，进服即可收听。在 **选项 → 音乐和声音 → YoiChat 语音设置** 中手动开启麦克风。Fabric 安装 Mod Menu 后和 NeoForge 自带的模组列表也提供设置入口。

- **按住说话** 默认使用 V，点击「发言按键」可重新绑定键盘键或鼠标键，也可以在原版「按键绑定」中修改。松开发言键即停止采集。
- **自动感应** 使用系统默认麦克风，音量达到阈值就开始发送，安静约 0.25 秒后停止发送。两种模式都会在打开游戏菜单或切出窗口时暂停采集。

麦克风开关和发言方式保存在客户端的 `config/yoichat-client.properties`，按键保存在 Minecraft 的 `options.txt`。主音量、语音音量和输出设备继续使用游戏设置。

## 组队语音

与支持 YoiChat 的 ACodeRefreshed 一起使用时，可以直接在 **ACode 设置 → 语音** 调整麦克风、发言方式和按键。服务端接管组队后，`/acode team` 和 ACode 小队面板管理队籍，语音随入队、离队、踢出和移队自动切换。恢复存档后，重连的玩家会回到自己的小队语音。两个模组各自安装。[Fabric 集成接口](docs/fabric-integration.md)

独立运行时，已连接 YoiChat 的普通玩家可以使用以下命令。

| 命令 | 用法 |
| --- | --- |
| `/yoichat create` | 创建临时队伍，成为队长并切到队内语音。 |
| `/yoichat invite <玩家>` | 队长邀请一名已连接语音模组的在线玩家。每位玩家同时可接收一份邀请，有效期 2 分钟。 |
| `/yoichat accept` | 接受当前邀请，切到队伍房间，使用已选的发言方式与队友通话。 |
| `/yoichat decline [时长]` | 省略时长或填 `0` 只拒绝这一次。`/yoichat decline 10m` 会在十分钟内屏蔽同一邀请者。时长为非负整数，可加 `s`（秒）、`m`（分钟）、`h`（小时）或 `d`（天），纯数字按秒计算。屏蔽期限随世界保存。 |
| `/yoichat dissolve` | 队长解散队伍，在线队员返回附近语音，待处理的组队邀请同时失效。 |

普通队员离线即退队，队长离线则自动解散。切换房间会停止当前发送。按住说话需要重新按键，自动感应会在新房间连接成功后重新检测声音。

## 让两名玩家通话

1. 在 MC 服务端和两个客户端都安装对应加载器的 YoiChat 和下表列出的依赖。客户端 jar 需要包含与玩家操作系统及 CPU 对应的原生库。
2. 准备一个玩家可以访问的 LiveKit 服务。首次启动 MC 服务端会生成 `config/yoichat.properties`。将 LiveKit 的信令地址填入 `url`，将该实例的 API key 和 secret 填入 `api_key`、`api_secret`，保留自动生成的 `room`，然后重启 MC 服务端。只在服务端保存这份文件。
3. 两名玩家使用本版模组进入同一个 MC 服务端，在同一维度靠近至 32 格内。说话方在设置中开启麦克风，再按住 V 或用自动感应发言。收听方无需开启麦克风。升级旧版时服务端和客户端需要一起更新，以支持区分附近和队伍房间的新握手协议。

如果两个测试客户端和两个服务端都在自己的电脑上，可以运行 `livekit-server --dev`，并使用下面的本机开发配置。远程玩家需要能够访问信令及 WebRTC 媒体端口，公网部署应使用自己的密钥和 WSS 地址。当前版本通过配置接入独立运行的 LiveKit 进程。[LiveKit 本地启动](https://docs.livekit.io/transport/self-hosting/local/) · [公网端口说明](https://docs.livekit.io/transport/self-hosting/ports-firewall/)

```properties
url=ws://127.0.0.1:7880
api_key=devkey
api_secret=secret
room=yoichat-local
```

## 在 IntelliJ IDEA 中开发

1. 安装 JDK 25、CMake 3.25+ 和 C++17 工具链（Windows 使用带「使用 C++ 的桌面开发」的 Visual Studio 2022）。在 IDEA 中选择 **File → Open**，打开包含 `settings.gradle.kts` 的仓库根目录。
2. 在 **Settings → Build Tools → Gradle** 选择项目自带的 Gradle Wrapper，将 **Gradle JVM** 设为 JDK 25。Project SDK 也选 25。
3. 等待第一次 Gradle 同步。首次构建会下载 Minecraft 和加载器依赖，以及固定版本、校验 SHA-256 的 LiveKit C++ SDK。Gradle 调用 CMake 编译 JNI 桥，并把当前主机平台的原生库打进两个 mod jar。玩家无需安装 CMake。
4. 在 IDEA 右上角选择 `YoiChat Fabric Client`，点击运行。仓库自带 Fabric、NeoForge 各一组 Client / Server 配置。也可以从 Gradle 工具窗口执行下表中的任务。

| 想做什么 | Gradle 任务 |
| --- | --- |
| 编译、检查并打包两个平台 | `build` |
| 启动 ACode 对应的 Fabric 客户端 | `:fabric:runClient` |
| 启动 Fabric 开发服务端 | `:fabric:runServer` |
| 启动 NeoForge 客户端 | `:neoforge:runClient` |
| 启动 NeoForge 开发服务端 | `:neoforge:runServer` |

在 Windows 终端也可以直接运行：

```powershell
.\gradlew.bat build
.\gradlew.bat :fabric:runClient
```

macOS 和 Linux 使用 `./gradlew`。第一次启动独立服务端时，游戏会在相应模块的 `runs/server` 下生成 `eula.txt`。阅读并同意 [Minecraft EULA](https://www.minecraft.net/eula) 后，将该文件设为 `eula=true`，再次启动。关闭测试服时在控制台输入 `stop`。

## CI 出包

推送到 `main` 或在 Gitea Actions 手动运行 **Package YoiChat candidate** 即可出包。工作流从同一提交构建选定平台的 JNI 和 LiveKit 原生库，运行 Gradle 检查，然后把两个 jar 和一份清单保存在本次运行的 **`yoichat-candidate`** 制品中。ACodeCI 的客户端发布流程仍由 ACodeCI 单独管理。

Gradle 构建优先使用仓库 Actions secret `YOICHAT_CI_PROXY` 指定的 HTTP 代理，也支持 runner 已配置的 `HTTPS_PROXY` 或 `HTTP_PROXY`。未配置代理时会直接访问上游 Maven。

| 制品文件 | 用途 |
| --- | --- |
| `yoichat-fabric.jar` | ACode 客户端包后续接入时选用，也适用于 Fabric 服务端。 |
| `yoichat-neoforge.jar` | 同版本 NeoForge 客户端和服务端。 |
| `candidate.json` | 记录源码仓库、提交、运行 ID、MC 和模组版本、实际打包的平台，以及两个 jar 的 SHA-256。 |

默认使用组织的 `acode-release` 构建 Linux x64。要支持 Windows 玩家，在仓库的 **Settings → Actions → Variables** 设置 `YOICHAT_WINDOWS_X64_RUNNER`，值为本仓库可用的 Windows x64 runner 标签。该 runner 需要 JDK 25、CMake 3.25+、PowerShell 7 和 Visual Studio C++ x64 工具链。

Linux ARM64、Apple Silicon 和 Intel Mac 可分别通过 `YOICHAT_LINUX_ARM64_RUNNER`、`YOICHAT_MACOS_ARM64_RUNNER`、`YOICHAT_MACOS_X64_RUNNER` 加入构建。使用与目标架构匹配的 JDK 25、CMake 和 C++17 编译器。每个加载器的 jar 会包含本次所有选定平台，清单中的 `nativeBundles` 列出客户端覆盖范围。任一选定平台构建失败，工作流就不会生成最终候选包。

## 安装与验证

将对应加载器的 YoiChat 模组包和依赖放入实例的 `mods/`。

| 加载器 | YoiChat 产物目录 | 开发环境的依赖版本 |
| --- | --- | --- |
| Fabric 0.19.5（ACode） | `fabric/build/libs/` | Fabric API 0.161.0+26.3、Architectury API 22.0.4（Fabric） |
| NeoForge 26.3.0.119 | `neoforge/build/libs/` | Architectury API 22.0.4（NeoForge） |

在 NeoForge 26.3.0.119 上，YoiChat 支持的 Architectury API 从 **22.0.4** 起（22.x）。NeoForge 把方块转换逻辑移到了 `transformBlock` 的双参数重载，旧版 Architectury 的 Mixin 因此找不到注入点。22.0.4 已包含上游修复。ACode 的 Fabric 实例可以继续使用 22.0.2。[NeoForge 的重载变更](https://github.com/neoforged/NeoForge/pull/3575) · [Architectury 的注入修复](https://github.com/architectury/architectury-api/commit/10201d49f9c75723fb92927f36aa7c9f9857c55c)

启动后在 `logs/latest.log` 中搜索 `YoiChat loaded on Fabric` 或 `YoiChat loaded on NeoForge`。服务端完成启动时还会输出 `YoiChat server started.`。

Fabric 客户端进入 NeoForge 26.3.0.119 服务端时，YoiChat 会让跨加载器握手在服务端 tick 内结束。这样接下来的出生点准备工作在服务端主线程执行。此处理只发生在进服时。[NeoForge #3779](https://github.com/neoforged/NeoForge/issues/3779)

## 代码入口

| 模块 | 职责 |
| --- | --- |
| [common](common/src/main/java/cn/apisium/yoichat) | 签票、麦克风采集、会话生命周期及有界 PCM 缓冲 |
| [Minecraft 适配](common/src/minecraft/java/cn/apisium/yoichat/minecraft) | 两端共用的握手、按键和游戏内语音音源 |
| [native](native/voice.cpp) | LiveKit C++ SDK 的房间、音轨、编解码和 JNI 接口 |
| [fabric](fabric/src/main/java/cn/apisium/yoichat/fabric/YoiChatFabric.java) | Fabric 入口与 Architectury 事件 |
| [neoforge](neoforge/src/main/java/cn/apisium/yoichat/neoforge/YoiChatNeoForge.java) | NeoForge 入口与 Architectury 事件 |
