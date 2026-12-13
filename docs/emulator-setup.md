# Android TV 模拟器搭建指南

> 在真机到货前，用 PC 模拟 Android TV 环境验证 UI、遥控器交互和安装流程。
> 模拟器不能替代真机：没有硬件视频解码、HDR、CEC、蓝牙外设，也读不到盒子特有的温度/分区接口。

## 1. 基本概念

- **System Image**：按 CPU 架构编译的 Android 系统镜像
  - `x86` / `x86_64`：在 PC 上接近原生速度（Windows 用 WHPX）
  - `armeabi-v7a` / `arm64-v8a`：真机架构；x86 上需要 ARM 转译（Android 11+ 的 Play Store 镜像）
- **AVD**：系统镜像 + 硬件档案（屏幕、分辨率）+ 用户数据镜像
- **adb**：PC 与模拟器/真机的调试桥；模拟器暴露 `localhost:5554/5555`
- **模拟器网络**：NAT，`10.0.2.2` 指向 PC 本机

| AVD | 镜像 | 用途 |
|---|---|---|
| `tv1080p` | Android TV 9 (API 28) x86 | 最接近 Android 9 盒子的 TV 形态；装不了纯 ARM 原生库的 APK |
| `x64tv` | Android 11 (API 30) x86_64 Play | 带 ARM 转译，可测试纯 ARM APK |

> 真机 ABI 以 `adb shell getprop ro.product.cpu.abilist` 为准。有的盒子 SoC 是 64 位，但系统镜像只有 32 位（`armeabi-v7a`）。

## 2. 安装 SDK 组件

```bash
SDK="${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"   # Windows: %LOCALAPPDATA%\Android\Sdk

sdkmanager --licenses
sdkmanager --install \
  "platform-tools" "emulator" "platforms;android-28" \
  "system-images;android-28;android-tv;x86"
sdkmanager --install \
  "system-images;android-30;google_apis_playstore;x86_64"
```

`cmdline-tools` 解压后目录必须命名为 `latest`。

## 3. 创建 AVD

```bash
avdmanager create avd -n tv1080p \
  -k "system-images;android-28;android-tv;x86" -d "tv_1080p"
avdmanager create avd -n x64tv \
  -k "system-images;android-30;google_apis_playstore;x86_64" -d "tv_1080p"
```

## 4. 启动与验证

```bash
emulator -avd tv1080p -gpu auto
emulator -accel-check          # 检查 WHPX
adb devices
adb shell getprop sys.boot_completed   # 1 = 启动完成
```

常用参数：

- `-no-snapshot-load`：冷启动
- `-wipe-data`：重置用户数据
- `-gpu swiftshader_indirect`：纯软件渲染，用于排查花屏

## 5. adb 日常操作

```bash
adb install -r app.apk
adb uninstall <package>
adb shell monkey -p <package> -c android.intent.category.LAUNCHER 1

# 遥控器
adb shell input keyevent 19   # 上
adb shell input keyevent 20   # 下
adb shell input keyevent 21   # 左
adb shell input keyevent 22   # 右
adb shell input keyevent 23   # OK
adb shell input keyevent 4    # 返回
adb shell input keyevent 3    # Home

adb exec-out screencap -p > shot.png
adb logcat -d | grep -i "keyword"
```

## 6. 为什么有的 APK 装不上（ABI）

```
INSTALL_FAILED_NO_MATCHING_ABIS
```

说明 APK 的 `lib/<abi>/` 里没有设备支持的 `.so`。查看 APK 的 ABI：

```bash
python3 - <<'EOF'
import zipfile, sys
z = zipfile.ZipFile(sys.argv[1])
print(sorted({n.split('/')[1] for n in z.namelist() if n.startswith('lib/')}))
EOF
```

纯 Java/Kotlin 的 APK（比如本项目的 ORBIT TV）没有 native 库，任何 ABI 都能装。

## 7. HLS 直播源检测

- 国内直播源多为 HLS：`index.m3u8` 指向若干 `.ts` 分片
- 真直播的 `EXT-X-MEDIA-SEQUENCE` 会递增；不递增的是僵尸源
- 检测方法：间隔 12 秒拉两次列表比较序列号；master playlist 先解析子列表
- 4K HEVC 在模拟器上通常无法硬解，卡顿/黑屏属于环境限制

## 8. 模拟器的局限

- 无硬件视频解码（HEVC 4K 会卡）
- 无 HDMI / HDR / CEC / 蓝牙完整体验
- 无 SoC 温度、`/vendor` 分区、bootloader 等真机接口
- 适合验证：UI 布局、遥控器导航、APK 安装/启动、网络播放、`bootanimation.zip` 格式
