# 手机控制（v0.2）

ORBIT TV 在电视端内置了一个局域网 HTTP 服务（`PhoneServer.java`），手机与电视连同一 Wi-Fi 即可控制桌面，不需要电脑或云端。

## 使用

1. 电视打开 ORBIT TV → `▼` 进入系统快捷 → 选 **手机** → `●`
2. 弹层显示二维码和完整地址，例如 `http://192.168.1.100:8790/k7m2x9qa/`
3. 手机两种方式接入：
   - **浏览器 / PWA**：扫码或输入地址；浏览器菜单「添加到主屏幕」可当 App 用
   - **ORBIT 遥控 App**：安装 Release 中的 `orbit-tv-phone-*.apk`，点「扫一扫」扫描二维码；也可以复制地址到 App 里粘贴，或用系统相机扫码后在分享菜单里选择「ORBIT 遥控」
4. 在 TV 的弹层里按「更换令牌」会让旧二维码/旧链接立即失效

## 功能

| 页面 | 能力 |
|---|---|
| 遥控 | 上/下/左/右/OK、返回、主页、音量±、启动 Kodi、电源 |
| 应用 | 列出电视应用，一键启动；「编辑轮盘」可调整轮盘顺序、隐藏/恢复应用 |
| 媒体 | 上传壁纸（自动压缩为 ≤1920×1080 JPEG）、恢复默认背景；上传 M3U 替换 Kodi 播放列表 |
| 设置 | 温度/内存/存储；桌面音效、流光动效、呼吸光、灵动岛、翻页时钟屏保开关；网络/投屏/系统设置；关机/重启 |

## 响应速度（v0.4）

- HTTP 服务支持 **keep-alive**：手机页的连续小请求复用同一个 TCP 连接（空闲 10 秒关闭）
- **Kodi 快速路径**：从手机启动 Kodi 后，方向/OK/返回直接通过 Kodi JSON-RPC（`http://127.0.0.1:8080/jsonrpc` 的 `Input.*`，实测约 4ms），不经过 root
- **其它 App**：root shell 直接 `sendevent /dev/input/eventX` 写入按键事件（DOWN/UP/SYN 三连，约 140ms），替代原先每键启动一次 `input keyevent` 进程（实测约 850ms）
- 桌面内遥控仍然直接派发按键，不需要 root
- 手机键盘事件实测：旧版 `input keyevent` 0.85s/次；`sendevent` 0.14s/次；Kodi JSON-RPC 0.004s/次

## 服务端实现

- `PhoneServer.java`：纯 Java `ServerSocket` HTTP/1.1 服务，端口 `8790–8799`（被占用则顺延）；最多 4 个 worker 线程
- 地址：`http://<LAN IP>:<port>/<8位token>/`；token 由 `SecureRandom` 生成，存 `phone_page` SharedPreferences
- 局域网 IP 选择：优先 wlan/wifi，其次 eth/en；跳过 VPN（tun/ppp/rmnet）、198.18.0.0/15
- 静态资源位于 `launcher/assets/web/`（`index.html`、`style.css`、`app.js`、`manifest.webmanifest`、`icon.svg`）
- 二维码由 `libs/zxing-core-3.5.3.jar` 生成（`QRCodeWriter`），只在打开弹层/换令牌时生成
- 所有响应带 `Cache-Control: no-store`、`X-Content-Type-Options: nosniff`、`Referrer-Policy: no-referrer`、CSP
- JSON 请求体上限 64KB（整体上限 8MB）；上传接口只接受图片或 M3U 文本
- 服务生命周期跟随桌面 Activity（`onCreate` 启动、`onDestroy` 停止）；空闲时线程阻塞在 `accept()`，CPU 可忽略

### API

所有路径以 `/<token>/` 开头：

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `api/state` | 设备信息、统计、应用列表、轮盘顺序、设置、壁纸状态 |
| GET | `api/wallpaper` | 当前上传的壁纸（JPEG） |
| POST | `api/remote` | `{"cmd":"up\|down\|left\|right\|ok\|back\|home\|volup\|voldown"}` |
| POST | `api/apps/launch` | `{"pkg":"org.xbmc.kodi"}` |
| POST | `api/apps/config` | `{"order":[...],"hidden":[...]}` |
| POST | `api/settings` | `{"sounds":true,"effects":true,"glow":true}`（任意子集） |
| POST | `api/wallpaper` | 原始 JPEG 请求体 |
| POST | `api/wallpaper/reset` | 删除上传的壁纸 |
| POST | `api/kodi/playlist` | `text/plain` 的 M3U 内容 |
| POST | `api/system` | `{"action":"settings\|network\|cast\|power_off\|reboot"}` |

## 权限与限制

- **遥控**：桌面在前台时直接向 Activity 派发按键，不需要 root；其它 App（如 Kodi）在前台时走持久 root shell（Kodi 走 JSON-RPC 更快，见上）。SuperSU 建议设置：**默认操作 = 授权**（或单独给 ORBIT TV 授权），并关闭「重新验证」（否则每次重装/升级都会重新询问）；本机已按此设置，实测 Kodi 内遥控无弹窗
- **主页**：通过拉起 `MainActivity` 实现，不需要 root
- **Kodi 列表**：写入 `/storage/emulated/0/iptv-unicom.m3u`，首次上传时电视会弹出「存储」权限请求，允许后重试；需把 Kodi PVR IPTV Simple 的 `m3uPath` 指向该文件，上传后重启 Kodi 生效
- **电源/重启**：复用同一个 root shell 执行 `reboot` / `reboot -p`，需要 root 授权

## 手机 App

- 工程位于 `phone/`，包名 `com.orbit.tv.phone`，`minSdk 26` / `targetSdk 34`
- `ConnectActivity`：输入/粘贴/扫码连接；也支持 `ACTION_SEND`（`text/plain`）接收从系统相机扫码后分享的链接
- `ScanActivity`：Camera + ZXing `MultiFormatReader` 解码二维码（相机权限）
- `RemoteActivity`：顶部栏「切换电视」+ WebView 加载电视控制页；支持网页里的文件选择（壁纸/M3U）
- 明文 HTTP 通过 `android:usesCleartextTraffic="true"` 允许（仅局域网）
- 小米 14 Ultra / HyperOS 安装提示：在文件管理/浏览器中允许「安装未知应用」；如开启「纯净模式」需先关闭或选择继续安装；首次扫码会请求相机权限
- 构建：`bash phone/build.sh` → `phone/build/orbit-tv-phone.apk`

## 排错

- **连不上**：确认手机和电视在同一 Wi-Fi（不是访客网络）；电视上重新打开「手机」弹层看 IP 是否变化；路由器可能给电视分配了新 IP
- **二维码扫不出**：用 App 内的「粘贴地址」；或让手机和电视都重新连一次 Wi-Fi
- **上传 M3U 提示权限**：在电视上允许「存储」权限后重试；或在系统设置里给 ORBIT TV 打开存储权限
- **非桌面界面遥控没反应**：在 SuperSU 中允许 ORBIT TV 的 root 请求
- **令牌换了之后**：旧书签/旧二维码失效，用电视上新的地址重新连接
