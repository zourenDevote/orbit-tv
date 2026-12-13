# ORBIT TV

[English](#english) · 中文

**ORBIT TV** 是一个为 Android TV 盒子写的原生自定义桌面：中央六边形应用轮盘、实时系统监控、系统快捷面板，以及为低功耗盒子调过的动效与音效。纯 Java、无第三方依赖、不打包任何播放器或内容。

![ORBIT TV main screen](docs/images/ui-main.png)

## 特性

- **Hex-grid 轮盘**：选中项固定在 12 点方向，双层六边形套框、金边流光、扩散光环
- **中央 Hub**：应用图标 / 名称 / 类型标签，随轮盘联动
- **系统监控**：SoC 温度、内存占用、/data 存储、构建号
- **系统快捷面板**：设置、网络（实时 IPv4）、投屏、电源（需 root）
- **低功耗动效**：静态背景 + 烘焙呼吸光 + 按需爆发；实测空闲 CPU ~4.5%
- **遥控器优先**：全部操作可用方向键 / OK / 返回完成
- **配套工具**：开机动画打包、音效合成、HTML 原型

![System quick panel](docs/images/ui-panel.png)

> 截图来自 HTML 原型（`launcher/mockup/orbit-v3.html`），与真机画面一致。

## 下载

- 最新 Release：<https://github.com/zourenDevote/orbit-tv/releases>
- Release 中的 APK **就是 ORBIT TV 桌面本身**，不包含 Kodi、影视应用或直播源
- 官方 Release 由 GitHub Actions 自动构建；本地 `build.sh` 生成的签名和 Release 版不同，覆盖安装前可能需要先卸载旧版
- 当前版本：**v0.1**（versionCode 1）

## 环境要求

- Android 9+（API 28+）的电视盒子 / 平板，带方向键或遥控器
- 构建：
  - Android SDK：`platforms;android-28` + `build-tools`（34 以上均可）
  - JDK 17+（推荐 Android Studio 自带 JBR 21）
  - Python 3（打包 APK 资源，生成音效）
  - Bash（Windows 用 Git Bash / WSL）
- 安装：adb

## 构建

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"   # Windows: %LOCALAPPDATA%\Android\Sdk
bash launcher/build.sh
```

构建脚本会自动寻找 `aapt2` / `javac` / `d8` / `zipalign` / `apksigner`，输出：

```
launcher/build/diy-os.apk
```

音效可以重新生成（输出到 `launcher/assets/`）：

```bash
python3 tools/gen_launcher_sounds.py
```

## 安装与设为桌面

```bash
adb connect <box-ip>:5555
adb install -r launcher/build/diy-os.apk
adb shell cmd package set-home-activity com.diy.tv.launcher/.MainActivity
```

如果系统仍弹「选择桌面」，选 ORBIT TV 并勾选「始终」。部分固件需要先禁用原厂桌面（通常需要 root）：

```bash
adb shell pm disable-user --user 0 <stock-launcher-package>
```

## 遥控器操作

| 区域 | 按键 | 行为 |
|---|---|---|
| 轮盘 | ◀ ▶ / ▲ | 轮转选择 |
| 轮盘 | ● | 启动应用 / 打开全部应用 |
| 轮盘 | ▼ | 进入系统快捷 |
| 快捷面板 | ▲ ▼ | 选择 |
| 快捷面板 | ● | 执行 |
| 快捷面板 | ◀ / 返回 | 回到轮盘 |
| 首页 | 返回 | 打开全部应用列表 |
| 电源弹窗 | ◀ ▶ / ● / 返回 | 选择 / 确认 / 取消 |

## 系统快捷面板

- **设置**：优先启动 `com.droidlogic.tv.settings`，不存在则回退到 `Settings.ACTION_SETTINGS`
- **网络**：`Settings.ACTION_WIFI_SETTINGS`，面板里实时显示 wlan0 / eth0 的 IPv4
- **投屏**：`android.settings.CAST_SETTINGS`，回退到无线设置
- **电源**：确认弹窗 → `su -c reboot -p`

> 电源关机需要 root。没有 root 的设备会提示「关机失败：需要 root 授权」，可以直接使用遥控器电源键。

## 直播 / Kodi（可选）

本仓库**不包含任何直播源、播放器或受版权保护的内容**。推荐方案：

1. 安装 Kodi 21+（需与设备 ABI 匹配，例如 `armeabi-v7a` / `arm64-v8a`）
2. 安装 PVR IPTV Simple Client
3. 使用**你有权使用的** M3U 播放列表（仓库里 `samples/demo.m3u` 只有公开测试流）
4. 在 Kodi 的 `addon_data/pvr.iptvsimple/instance-settings-1.xml` 中设置 `kodi_addon_instance_enabled=true` 和 `m3uPath`

更完整的配置步骤见 [docs/live-tv.md](docs/live-tv.md)。

## 开机动画（可选，需 root）

`tools/build_bootanimation.py` 可以生成标准 `bootanimation.zip`：

```bash
python3 tools/build_bootanimation.py --help
```

- **Amlogic** 盒子通常播放 `/vendor/etc/bootvideo`（MP4），需要 `mount -o rw,remount /vendor` 后替换，重启生效
- **Rockchip / 高通等** 常见路径是 `/system/media/bootanimation.zip`
- 替换系统分区文件有风险，请先备份；不同固件路径可能不同

## 性能

在 X96 Max+（Amlogic S905X3，Android 9，4GB）上实测：

| 指标 | 结果 |
|---|---|
| 空闲 CPU | **~4.5%** |
| PSS | **~56 MB** |
| SoC 温度 | **~57°C** |

关键取舍：60fps 的 View alpha 呼吸动画在这台盒子上约 **48% CPU**；8fps 直接重绘 SweepGradient 约 10%。最终把光晕烘焙成半分辨率位图，只用 2.5fps 更新 alpha，降到 4-5%，观感仍是缓慢呼吸。

## 兼容性

- 纯 Java、无 native 库，**不挑 ABI**；minSdk 28，Android 9+ 可安装
- 已在 **X96 Max+（S905X3，Android 9，32 位用户空间 armeabi-v7a）** 上验证
- 温度读取 `/sys/class/thermal/thermal_zone0/temp`，读不到时显示 `--°C`
- 设置/投屏的 Activity 名称因固件而异，已做回退，仍可能需要在 `MainActivity` 中适配包名
- 4K 输出会按屏幕宽度等比缩放 UI

## 目录结构

```
launcher/              Android 应用源码（原生 Java + Canvas）
  assets/              合成音效
  mockup/              HTML 交互原型
  build.sh             无 Gradle 构建脚本
tools/                 开机动画 / 音效生成工具
tests/                 build_bootanimation 单元测试
docs/                  设计、Kodi 配置、模拟器指南
samples/demo.m3u       公开测试流示例
```

## 免责声明

- 这是一个非官方爱好者项目。视觉风格为 hex-grid / arcane-tech 风格，致敬性质，**与 Riot Games 无关联，不包含任何游戏素材**。
- 与 Kodi、Amlogic、Rockchip、Google 均无关联。
- 仓库不提供 IPTV 源、影视内容或第三方 APK。使用者需自行确保直播源与内容的合法性。
- 修改 `/vendor`、`/system` 分区或禁用系统应用有风险，请自行备份并承担后果。

## License

[MIT](LICENSE) © 2026 Devotes

---

## English

**ORBIT TV** is a lightweight, dependency-free Android TV launcher written in plain Java. It features a rotating hex-grid app carousel, live system stats (SoC temperature, RAM, storage), a system quick panel (settings / network / cast / power), and carefully tuned animations for low-end TV boxes.

- Pure Java, no native libraries, minSdk 28 (Android 9+)
- Tested on X96 Max+ (Amlogic S905X3, Android 9, 32-bit userland)
- Idle CPU ~4.5%, PSS ~56 MB, SoC ~57°C on the test device
- Build: `bash launcher/build.sh` (Android SDK platform 28 + build-tools, JDK 17+, Python 3)
- Install: `adb install -r launcher/build/diy-os.apk`, then set it as HOME via `cmd package set-home-activity`
- Power-off action requires root; no IPTV streams or copyrighted content are bundled
- The visual style is hex-grid / arcane-tech inspired, not affiliated with Riot Games

Released under the [MIT License](LICENSE).
