# Live TV / Kodi 配置（可选）

> 本仓库不提供任何直播源。请只使用你有权访问的 M3U 播放列表，并遵守当地法律与运营商条款。
> `samples/demo.m3u` 里只有公开测试流（Big Buck Bunny / Apple BipBop），用于验证链路。

## 1. M3U 格式

一个最小可用的 HLS 播放列表：

```m3u
#EXTM3U
#EXTINF:-1 tvg-name="频道名" group-title="分组",显示名称
https://example.com/live/index.m3u8
```

推荐字段：

- `tvg-name`：频道名（Kodi 会优先使用）
- `group-title`：分组，例如「央视」「卫视」
- `tvg-logo`：频道图标（可选）

## 2. Kodi + PVR IPTV Simple Client

1. 安装与设备 ABI 匹配的 Kodi（32 位盒子用 `armeabi-v7a`，64 位用 `arm64-v8a`）
2. 启用 **PVR IPTV Simple Client**（Kodi 21 是 21.x 版本）
3. 把 M3U 放到共享存储（推荐，ORBIT TV 手机页可直接上传）：
   ```
   /storage/emulated/0/iptv-unicom.m3u
   ```
   也可以放在 Kodi 自己的目录（但 ORBIT TV 无法直接写入）：
   ```
   /storage/emulated/0/Android/data/org.xbmc.kodi/files/channels.m3u
   ```
4. Kodi 21 的 PVR 插件使用**多实例设置**，关键文件：
   ```
   <kodi-profile>/userdata/addon_data/pvr.iptvsimple/instance-settings-1.xml
   ```
   必须包含：
   ```xml
   <setting id="kodi_addon_instance_enabled">true</setting>
   <setting id="m3uPathType">0</setting>
   <setting id="m3uPath">/storage/emulated/0/iptv-unicom.m3u</setting>
   ```
   `kodi_addon_instance_enabled` 缺失时 PVR 会显示 0 个频道。
5. 启用 PVR 管理器并重启 Kodi：
   ```bash
   adb shell am force-stop org.xbmc.kodi
   adb shell am start -n org.xbmc.kodi/.Splash
   ```
   也可以用 JSON-RPC（Web 服务需在 Kodi 设置里开启）：
   ```json
   {"jsonrpc":"2.0","method":"Addons.SetAddonEnabled",
    "params":{"addonid":"pvr.iptvsimple","enabled":true},"id":1}
   ```

## 3. 中文显示

Kodi 界面出现方块乱码时，在 `userdata/guisettings.xml` 中设置：

```xml
<setting id="lookandfeel.font">Arial</setting>
<setting id="locale.language">resource.language.zh_cn</setting>
```

改完后重启 Kodi（`am force-stop` 再启动）生效。

## 4. 频道源维护

公网直播源会过期，建议：

- 播放失败时先替换 M3U，再排查网络
- **liveness 检测**：间隔 10–15 秒拉两次播放列表，比较 `EXT-X-MEDIA-SEQUENCE` 是否递增；不递增的通常是「僵尸源」，播完缓存就停
- master playlist 需要先解析出子播放列表再检测
- 只保留你自己验证过、且有权观看的频道

## 5. 播放测试

在 PC 上快速验证一个 HLS 源是否存活：

```bash
curl -sL -m 10 "<m3u8-url>" | head -30
# 等待 12 秒后再次拉取，对比 EXT-X-MEDIA-SEQUENCE
```

在设备上播放：

```bash
adb shell am start -a android.intent.action.VIEW \
  -d "<m3u8-url>" -t "application/vnd.apple.mpegurl"
```

> 4K HEVC 频道需要硬件解码。模拟器通常只能软解，会卡顿或黑屏，不代表真机不可用。
