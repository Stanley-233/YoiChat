# YoiChat CI

推送到 `main` 或在 Gitea Actions 手动运行 **Package YoiChat candidate** 即可出包。工作流从同一提交构建选定平台的 JNI 和 LiveKit 原生库，运行 Gradle 检查，然后把两个 jar 和一份清单保存在本次运行的 **`yoichat-candidate`** 制品中。ACodeCI 的客户端发布流程仍由 ACodeCI 单独管理。

Gradle 构建优先使用仓库 Actions secret `YOICHAT_CI_PROXY` 指定的 HTTP 代理，也支持 runner 已配置的 `HTTPS_PROXY` 或 `HTTP_PROXY`。未配置代理时会直接访问上游 Maven。

| 制品文件 | 用途 |
| --- | --- |
| `yoichat-fabric.jar` | ACode 客户端包后续接入时选用，也适用于 Fabric 服务端。 |
| `yoichat-neoforge.jar` | 同版本 NeoForge 客户端和服务端。 |
| `candidate.json` | 记录源码仓库、提交、运行 ID、MC 和模组版本、实际打包的平台，以及两个 jar 的 SHA-256。 |

默认使用组织的 `acode-release` 构建 Linux x64。要支持 Windows 玩家，在仓库的 **Settings → Actions → Variables** 设置 `YOICHAT_WINDOWS_X64_RUNNER`，值为本仓库可用的 Windows x64 runner 标签。该 runner 需要 JDK 25、CMake 3.25+、PowerShell 7 和 Visual Studio C++ x64 工具链。

Linux ARM64、Apple Silicon 和 Intel Mac 可分别通过 `YOICHAT_LINUX_ARM64_RUNNER`、`YOICHAT_MACOS_ARM64_RUNNER`、`YOICHAT_MACOS_X64_RUNNER` 加入构建。使用与目标架构匹配的 JDK 25、CMake 和 C++17 编译器。每个加载器的 jar 会包含本次所有选定平台，清单中的 `nativeBundles` 列出客户端覆盖范围。任一选定平台构建失败，工作流就不会生成最终候选包。
