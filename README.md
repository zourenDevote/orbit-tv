# ORBIT TV

[English](#english) · 中文

**ORBIT TV** 是一个为 Android TV 盒子写的原生自定义桌面：中央六边形应用轮盘、实时系统监控、系统快捷面板、局域网手机控制，以及为低功耗盒子调过的动效与音效。纯 Java、无第三方依赖（仅内置 ZXing 用于二维码）、不打包任何播放器或内容。

同一个仓库还包含一套给长辈用的暖色前端 **暖阳 TV（Warm TV）**：奶油色大字、3×2 六格首页（看电视 / 看剧 / 更多应用 / 手机遥控 / 设置 / 电源），功能与 ORBIT TV 保持一致，配套独立的「暖阳遥控」手机 App，详见 [warm/README.md](warm/README.md)。

![ORBIT TV main screen](docs/images/ui-main.png)

## 特性

- **Hex-grid 轮盘**：选中项固定在 12 点方向，双层六边形套框、金边流光、扩散光环
- **中央 Hub**：应用图标 / 名称 / 类型标签，随轮盘联动
- **系统监控**：SoC 温度、内存占用、/data 存储、构建号
- **系统快捷面板**：手机、设置、网络（实时 IPv4）、投屏、屏保、电源（需 root）
- **手机控制**：电视内置局域网控制页，扫码即可用；配套「ORBIT 遥控」Android App
- **灵动岛状态胶囊**：桌面顶部实时显示正在播放 / 天气，按 ▲ 聚焦后 ● 展开媒体控制
- **翻页时钟屏保**：空闲 2 分钟自动进入（或快捷栏「屏保」），任意键唤醒；低刷新率按须重绘
- **低功耗动效**：静态背景 + 烘焙呼吸光 + 按需爆发；实测空闲 CPU ~4.5%
- **遥控器优先**：全部操作可用方向键 / OK / 返回完成
- **配套工具**：开机动画打包、音效合成、HTML 原型

![System quick panel](docs/images/ui-panel.png)

> 截图来自 HTML 原型（`launcher/mockup/orbit-v3.html`），与真机画面一致。

## 手机控制（v0.2）

电视在系统快捷面板提供 **「手机」** 入口，打开后显示二维码与连接地址（例如 `http://192.168.1.100:8790/k7m2x9qa/`）。手机与电视连同一 Wi-Fi：

1. **浏览器直接打开**：扫码或用手机浏览器输入地址，首次打开后可「添加到主屏幕」当 App 用
2. **ORBIT 遥控 App**：安装 Release 里的 `orbit-tv-phone-*.apk`，点「扫一扫」扫描电视二维码，或粘贴链接 / 从相册/浏览器分享链接到 App

| 手机端页面 | 说明 |
|---|---|
| 遥控 | 方向键 / OK / 返回 / 主页 / 音量± / 启动 Kodi / 电源 |
| 应用 | 列出电视应用，一键启动；编辑模式可调整轮盘顺序、隐藏/恢复应用 |
| 媒体 | 从手机上传壁纸（自动压缩到 1080p）、上传 M3U 替换 Kodi 播放列表 |
| 设置 | 温度/内存/存储，桌面音效/流光动效/呼吸光开关，网络/投屏/系统设置入口 |

![Phone control on TV](docs/images/tv-phone-overlay.png)

<p>
<img src="docs/images/web-remote.png" width="24%">
<img src="docs/images/web-apps.png" width="24%">
<img src="docs/images/web-media.png" width="24%">
<img src="docs/images/web-settings.png" width="24%">
</p>

**说明**

- 服务监听 `8790–8799`（被占顺延），地址包含 8 位随机 token，只有局域网可访问；TV 上可在弹层里「更换令牌」
- 电视端只负责发送几十 KB 的静态页面和 JSON，手机端负责渲染；空闲时服务线程阻塞等待，CPU 开销可忽略
- 响应速度（v0.4）：HTTP 支持 keep-alive 复用连接；在 Kodi 中遥控优先走 Kodi JSON-RPC（~4ms）；其它 App 用 root 直接写 `sendevent` 原始按键事件（~140ms，替代原来 ~850ms 的 `input keyevent` 进程）
- 遥控在桌面前台时直接驱动桌面，不需要 root；当 Kodi 等其它 App 在前台时，普通应用无法注入按键，ORBIT TV 会复用**一个持久 root shell**（SuperSU 首次询问时勾选「记住选择」并允许即可，之后不再重复弹窗）；「主页」不需要 root
- 上传 Kodi 列表需要电视授予「存储」权限（首次上传时电视会弹允许框），默认路径为 `/storage/emulated/0/iptv-unicom.m3u`，请把 Kodi PVR 的 `m3uPath` 指向该文件；上传后需重启 Kodi 生效
- 手机 App `minSdk 26`、`targetSdk 34`，适配 Android 14+ / 小米 HyperOS；安装时需允许「安装未知应用」，首次扫码需授予相机权限

## 灵动岛与翻页时钟屏保（v0.5）

- **灵动岛**：桌面顶部中央的状态胶囊，显示正在播放（Kodi 播放时显示标题/进度/播放控制）+ 天气（Open-Meteo，默认北京坐标）+ 音律条；轮盘上按 `▲` 聚焦，`●` 展开媒体卡片，`◀ ▶` 选择 上一首 / 播放暂停 / 下一首，`返回` 收起
- **翻页时钟屏保**：空闲 2 分钟自动进入，或快捷栏「屏保」手动进入；大号翻页时钟（分钟变化时翻页动画）、日期、天气、核心温度、正在播放条；**按任意键/点击唤醒**
- 两者都可以在手机页「设置」里单独开关（`island` / `saver`），默认开启；空闲时几乎不重绘（屏保只在分钟变化/翻页时刷新）
- 正在播放数据来自 Kodi JSON-RPC（`127.0.0.1:8080`），未在播放时显示「未在播放 · ORBIT TV」

## 下载

- 最新 Release：<https://github.com/zourenDevote/orbit-tv/releases>
- Release 包含 4 个 APK：
  - `orbit-tv-<版本>.apk`：**ORBIT TV 桌面**（海克斯轮盘，不包含 Kodi、影视应用或直播源）
  - `orbit-tv-phone-<版本>.apk`：**ORBIT 遥控** 手机 App（遥控 + 管理）
  - `warm-tv-<版本>.apk`：**暖阳 TV 桌面**（暖色 6 格，给长辈用，可与 ORBIT TV 共存）
  - `warm-tv-phone-<版本>.apk`：**暖阳遥控** 手机 App（配套暖阳 TV）
- 官方 Release 由 GitHub Actions 自动构建；本地 `build.sh` 生成的签名和 Release 版不同，覆盖安装前可能需要先卸载旧版
- 当前版本：ORBIT TV **v0.7**（versionCode 7）、暖阳 TV **v0.2**（versionCode 2）

## 环境要求

- Android 8.1+（API 27+）的电视盒子 / 平板，带方向键或遥控器
- 构建：
  - Android SDK：`platforms;android-28` + `build-tools`（34 以上均可）
  - JDK 17+（推荐 Android Studio 自带 JBR 21）
  - Python 3（打包 APK 资源，生成音效）
  - Bash（Windows 用 Git Bash / WSL）
- 安装：adb

## 构建

```bash
export ANDROID_SDK_ROOT="$HOME/Android/Sdk"   # Windows: %LOCALAPPDATA%\Android\Sdk
bash launcher/build.sh          # ORBIT TV 桌面 → launcher/build/diy-os.apk
bash phone/build.sh             # ORBIT 遥控 → phone/build/orbit-tv-phone.apk
bash warm/launcher/build.sh     # 暖阳 TV 桌面 → warm/launcher/build/diy-os.apk
bash warm/phone/build.sh        # 暖阳遥控 → warm/phone/build/warm-tv-phone.apk
```

构建脚本会自动寻找 `aapt2` / `javac` / `d8` / `zipalign` / `apksigner`，并编译 `libs/zxing-core-3.5.3.jar` 进 APK。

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

- **手机**：显示手机控制二维码与连接地址（`PhoneServer` + ZXing），可更换令牌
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

- 纯 Java、无 native 库，**不挑 ABI**；minSdk 27，Android 8.1+ 可安装
- 已在 **X96 Max+（S905X3，Android 9，32 位用户空间 armeabi-v7a）** 和 **X96Max（S905X2，Android 8.1，2G/16G）** 上验证
- 温度读取 `/sys/class/thermal/thermal_zone0/temp`，读不到时显示 `--°C`
- 设置/投屏的 Activity 名称因固件而异，已做回退，仍可能需要在 `MainActivity` 中适配包名
- 4K 输出会按屏幕宽度等比缩放 UI

## 目录结构

```
launcher/              ORBIT TV 桌面源码（原生 Java + Canvas）
  assets/              合成音效
  assets/web/          手机控制页（单页 HTML/CSS/JS，由 TV 内置服务提供）
  mockup/              HTML 交互原型
  build.sh             无 Gradle 构建脚本
phone/                 ORBIT 遥控手机 App 源码（WebView + 相机扫码，原生 Java）
  res/                 应用图标
  build.sh             无 Gradle 构建脚本
warm/                  暖阳 TV（给长辈的暖色前端，独立 APK）
  launcher/            暖阳 TV 桌面源码（包名 com.diy.tv.warm）
  phone/               暖阳遥控手机 App 源码（包名 com.diy.tv.warm.phone）
  README.md            暖阳 TV 说明
libs/                  ZXing core 3.5.3（Apache-2.0，二维码生成与扫码）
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

第三方组件：`libs/zxing-core-3.5.3.jar` 按 Apache License 2.0 授权（见 `libs/LICENSE-APACHE-2.0.txt` 与 `libs/NOTICE-zxing.txt`）。

---

## English

**ORBIT TV** is a lightweight, dependency-free Android TV launcher written in plain Java. It features a rotating hex-grid app carousel, live system stats (SoC temperature, RAM, storage), a system quick panel (phone / settings / network / cast / power), a built-in LAN phone control page, and carefully tuned animations for low-end TV boxes.

- Pure Java, no native libraries (only ZXing core for QR codes), minSdk 27 (Android 8.1+)
- **Warm TV (暖阳 TV)** is a warm, large-type frontend for parents in the same repo (`warm/`): 6-tile home (TV / video / all apps / phone remote / settings / power), same features and phone-control API, packaged as a separate app (`com.diy.tv.warm`) with its own phone app (`暖阳遥控`). Releases ship 4 APKs: `orbit-tv-*`, `orbit-tv-phone-*`, `warm-tv-*`, `warm-tv-phone-*`.
- **Phone control**: scan the QR shown under Quick panel → Phone, then use the browser or the bundled **ORBIT 遥控** Android app (`minSdk 26`, `targetSdk 34`) for D-pad, app management, wallpaper upload and Kodi playlist upload
- Tested on X96 Max+ (Amlogic S905X3, Android 9, 32-bit userland)
- Idle CPU ~4.5%, PSS ~56 MB, SoC ~57°C on the test device
- Build: `bash launcher/build.sh` and `bash phone/build.sh` (Android SDK platform 28 + build-tools, JDK 17+, Python 3)
- Install: `adb install -r launcher/build/diy-os.apk`, then set it as HOME via `cmd package set-home-activity`
- Power-off and global key injection require root; no IPTV streams or copyrighted content are bundled
- The visual style is hex-grid / arcane-tech inspired, not affiliated with Riot Games

Released under the [MIT License](LICENSE).
