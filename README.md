# reRPG

Minecraft 1.12.2 Forge 巡逻与自动化客户端模组，适用于 Forge 14.23.5.2864 和 MixinBooter 12.5。

## 下载

[下载 RPG Patrol 1.2.10](https://github.com/reback666/reRPG/releases/latest/download/rpgpatrol-1.12.2-1.2.10.jar)，将 JAR 放入游戏实例的 `mods` 文件夹，并安装 MixinBooter 12.5 或更新版本。每个实例只保留一个 RPG Patrol JAR。

## 功能和使用说明

查看 [完整项目说明](README-project.md)，了解按键、巡逻设置、紧急脱战、自定义规则和自动登录预设。

## 本机构建

需要 JDK 17、已安装的 Minecraft 1.12.2 Forge 14.23.5.2864 与 MixinBooter，以及本机 Gradle 缓存中的 Minecraft 映射和 SpecialSource 1.9.0。首次构建前启动一次目标游戏实例，让启动器生成依赖列表。

```powershell
powershell.exe -NoProfile -File tools/build-local.ps1 `
  -GameRoot "$env:APPDATA\.minecraft" `
  -Profile "1.12.2-Forge_14.23.5.2864" `
  -Jdk "C:\Program Files\Java\jdk-17" `
  -CheckUi
```

脚本从本机游戏目录读取依赖，不会将游戏文件或配置加入仓库。构建产物写入 `dist/`，该目录不纳入 Git。

## 项目结构

- `src/main/java/` 模组实现
- `src/test/java/` 逻辑和界面检查
- `tools/` 本机构建及 Baritone 重映射工具
- `libs/` 构建所需的 Baritone Forge API
- `licenses/baritone/LICENSE` Baritone 许可文本
- `README-project.md` 功能、配置和验证说明
- `TODO.md` 待进行的游戏内验证
