# YoiChat

YoiChat 是为 ACode 开发的 Minecraft Java 版近距离语音模组。当前工程面向 **Minecraft 26.3**，提供 Fabric 和 NeoForge 两套入口。现在可以启动客户端和服务端，验证模组加载。LiveKit、C++/JNI 音频和游戏内通话属于后续开发。

## 在 IntelliJ IDEA 中开发

1. 安装 JDK 25，在 IDEA 中选择 **File → Open**，打开包含 `settings.gradle.kts` 的仓库根目录。
2. 在 **Settings → Build Tools → Gradle** 选择项目自带的 Gradle Wrapper，将 **Gradle JVM** 设为 JDK 25。Project SDK 也选 25。
3. 等待第一次 Gradle 同步。首次构建会下载 Minecraft 和加载器开发依赖，并准备游戏文件。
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

## 安装与验证

将对应加载器的 YoiChat 模组包和依赖放入实例的 `mods/`。

| 加载器 | YoiChat 产物目录 | 开发环境的依赖版本 |
| --- | --- | --- |
| Fabric 0.19.5（ACode） | `fabric/build/libs/` | Fabric API 0.161.0+26.3、Architectury API 22.0.4（Fabric） |
| NeoForge 26.3.0.119 | `neoforge/build/libs/` | Architectury API 22.0.4（NeoForge） |

在 NeoForge 26.3.0.119 上，YoiChat 支持的 Architectury API 从 **22.0.4** 起（22.x）。NeoForge 把方块转换逻辑移到了 `transformBlock` 的双参数重载，旧版 Architectury 的 Mixin 因此找不到注入点。22.0.4 已包含上游修复。ACode 的 Fabric 实例可以继续使用 22.0.2。[NeoForge 的重载变更](https://github.com/neoforged/NeoForge/pull/3575) · [Architectury 的注入修复](https://github.com/architectury/architectury-api/commit/10201d49f9c75723fb92927f36aa7c9f9857c55c)

启动后在 `logs/latest.log` 中搜索 `YoiChat loaded on Fabric` 或 `YoiChat loaded on NeoForge`。服务端完成启动时还会输出 `YoiChat server started.`。

## 代码入口

| 模块 | 职责 |
| --- | --- |
| [common](common/src/main/java/cn/apisium/yoichat/YoiChat.java) | 两个加载器共用的初始化和服务端生命周期逻辑，随各自的模组包分发 |
| [fabric](fabric/src/main/java/cn/apisium/yoichat/fabric/YoiChatFabric.java) | Fabric 入口与 Architectury 事件 |
| [neoforge](neoforge/src/main/java/cn/apisium/yoichat/neoforge/YoiChatNeoForge.java) | NeoForge 入口与 Architectury 事件 |
