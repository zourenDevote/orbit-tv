# 暖阳 TV（Warm TV）

给妈妈用的 Android TV 桌面：暖色大字、6 格首页，功能与 ORBIT TV 保持一致（Kodi 直播、云视听极光、全部应用、手机遥控、正在播放状态条、翻页时钟屏保、壁纸、设置/网络/投屏/电源）。独立 APK，包名 `com.diy.tv.warm`，可与 ORBIT TV 共存。

## 界面

- 首页：顶部「暖阳 TV」+ 大时钟 + 日期（含农历，如「12月25日 星期五 · 农历冬月十七」）+ 天气（城市 · 天气 · 温度）+ 正在播放状态条；中央 3×2 六个格子
  **看电视**（Kodi）/ **看剧**（云视听极光）/ **更多应用** / **手机遥控** / **设置** / **电源**；右下角「屏保」按钮（月亮图标，可手动进入屏保）；底部按键提示
- 焦点：橙黄粗描边 + 放大；▲ 可从第一行聚焦到「正在播放」状态条，确定键展开媒体控制卡片（上一个 / 播放暂停 / 下一个 + 天气 / 温度 / 音量）
- 全部应用：4 列大格子，带真实应用图标
- 电源：二次确认，默认聚焦「取消」
- 屏保：闲置 2 分钟自动进入（暖色翻页大时钟 + 日期含农历 + 天气 + 核心温度 + 正在播放），任意键 / 触摸唤醒；首页右下角「屏保」按钮可手动进入
- 手机控制：内置 `PhoneServer`（`assets/web/` 暖色主题页面，扫码即用），接口与 ORBIT TV 相同（/api/state、/api/remote、/api/apps/launch、/api/apps/config、/api/settings、/api/wallpaper、/api/kodi/playlist、/api/system）
- 壁纸：手机上传后保存到 `files/wallpaper.img`，`WarmBackgroundView` 铺满并叠浅暖色蒙层；未上传时显示奶油色日出远山默认背景
- 天气地区：默认「自动」（按公网 IP 用 ip-api.com 识别城市，每 30 分钟刷新；需要 IPv4），也可在手机页「设置 → 天气地区」手动输入城市名（Open-Meteo 地理编码转经纬度）或点「自动定位」切回；天气来自 Open-Meteo
- 农历：`LunarUtil` 使用系统 `android.icu.util.ChineseCalendar`（Android 8+ 自带，离线可用）；日期同时显示在首页右上和屏保

## 源码结构

```
warm/
  launcher/                         暖阳 TV 桌面（包名 com.diy.tv.warm，minSdk 27 / targetSdk 28）
    AndroidManifest.xml
    build.sh                        无 Gradle 构建（aapt2 + javac + d8 + apksigner）
    assets/*.wav                    按键音效
    assets/web/                     手机遥控页（暖色主题）
    src/com/diy/tv/warm/
      MainActivity.java             首页、应用列表、电源/手机/媒体弹层、Kodi JSON-RPC、天气、root 注入
      PhoneServer.java              局域网 HTTP 服务（8790–8799，8 位 token）
      WarmBackgroundView.java       奶油色渐变 + 日出光晕 + 远山 / 壁纸
      WarmSaverView.java            暖色屏保大时钟
      WarmIconDrawable.java         矢量图标（太阳 / 电视 / 剧 / 网格 / 手机 / 设置 / 电源）
      WarmSounds.java               SoundPool 音效
      LunarUtil.java                农历日期（android.icu.util.ChineseCalendar）
  phone/                            暖阳遥控 App（包名 com.diy.tv.warm.phone，minSdk 26 / targetSdk 34）
    src/com/diy/tv/warm/phone/      ConnectActivity / RemoteActivity（WebView 壳）/ ScanActivity（扫码）
    res/mipmap-xxxhdpi/ic_launcher.png
  README.md
```
二维码库 `zxing-core` 复用仓库根目录 `libs/zxing-core-3.5.3.jar`（Apache-2.0）。

## 构建与安装

```bash
bash warm/launcher/build.sh         # → warm/launcher/build/diy-os.apk
bash warm/phone/build.sh            # → warm/phone/build/warm-tv-phone.apk
adb install -r warm/launcher/build/diy-os.apk
adb shell cmd package set-home-activity com.diy.tv.warm/.MainActivity
```

## 机型说明（新盒子 X96Max 2G/16G，Android 8.1，u211）

- 开机动画：标准 `/system/media/bootanimation.zip`（1920×1080 25fps JPG 帧，`c 1 0 part0` + 末帧 part1，实际显示约 5.6s，所以 `vedio/bootstrap2.mp4` 抽成 13.5fps × 135 帧 = 5.4s）；原厂备份 `..\backup\bootanimation-x96max-u211.orig.zip`
- 开机静态图：`logo` 分区（`/dev/block/logo`，AML_RES! 格式）`bootup` 条目 = 0x2c1b0 起 0x3f4848 字节的 1920×1080 RGB565 BMP，已替换为视频末帧「暖阳TV」；原厂备份 `..\backup\logo-x96max-u211.orig.img`
