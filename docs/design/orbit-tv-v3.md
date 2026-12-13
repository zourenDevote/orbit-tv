# ORBIT TV v3 桌面设计（2026-12-13）

## 背景与目标

在现有 hex-grid 轮盘桌面（CarouselView）上做一次增强，不改变轮盘主线：

- 更精美：双层六边形选中框、金边流光、扩散光环、更大的 hub、更细的字号层级
- 更有生命感：hub 呼吸光 + 操作瞬间的动效爆发
- 全面化：新增右侧系统快捷栏（设置 / 网络 / 投屏 / 电源）
- 约束：优美但不是很吃 CPU，长期开机不烫

设计方向采用方案 A「凝聚光效」：静态精修底图 + 少量慢速动态元素，交互时短时爆发。

## 已批准的 HTML 原型

- 原型：`launcher/mockup/orbit-v3.html`（键盘 `← →` 轮转、`Enter` 启动、`↓` 进入系统快捷、`Backspace` 回全部应用）
- 静态预览：`docs/images/ui-main.png`、`docs/images/ui-panel.png`
- 原型支持 `?still=1` 冻结动画用于截图，`?zone=panel` 展示系统快捷焦点态

## 界面布局

```
┌──────────────────────────────────────────────────────┐
│ ◇ ORBIT TV  HEXTECH CAROUSEL   状态标签   时间/日期  │
│                                                      │
│ ┌─────────┐      ╭──────────────────╮   ┌─────────┐  │
│ │ CORE TEMP│      │   应用轮盘       │   │ 设置    │  │
│ │ MEMORY   │      │   选中项固定 12点 │   │ 网络·IP │  │
│ │ STORAGE  │      │   hub 显示图标    │   │ 投屏    │  │
│ │ BUILD 07 │      ╰──────────────────╯   │ 电源    │  │
│ └─────────┘                             └─────────┘  │
│           ◀ ▶ 轮转  ● 启动  ▼ 系统快捷  返回 全部应用 │
└──────────────────────────────────────────────────────┘
```

- 选中节点固定在轮盘顶部（物理旋转到 12 点），双层六边形套框（内金外青）
- Hub 300px：图标 + 应用名 + 类型标签（如「直播 · 卫视」）+「● 启动」
- 右侧快捷栏与左侧监控栏左右对称，卡片使用 BevelDrawable 切角样式
- 网络项常显 wlan0/eth0 的 IPv4，例如「● 已连接 · 192.168.1.100」

## 交互

| 区域 | 按键 | 行为 |
|---|---|---|
| 轮盘 | ◀ ▶ / ▲ | 轮转选择 |
| 轮盘 | ● | 启动应用 / 打开全部应用 |
| 轮盘 | ▼ | 焦点进入系统快捷 |
| 快捷栏 | ▲ ▼ | 选择 |
| 快捷栏 | ● | 执行 |
| 快捷栏 | ◀ / 返回 | 回到轮盘 |
| 首页 | 返回 | 打开「全部应用」列表 |
| 电源弹窗 | ◀ ▶、●、返回 | 取消 / 确认关机 |

系统快捷动作（测试固件实测，其他固件可能不同，代码中有回退）：

- 设置 → `com.droidlogic.tv.settings/.MainSettings`
- 网络 → `com.android.settings/.Settings$WifiSettingsActivity`
- 投屏 → `com.android.settings/.Settings$WifiDisplaySettingsActivity`
- 电源 → 自定义确认弹窗，确认后 `su -c reboot -p`

## 动效与音效

- 选中切换：320ms 轮盘旋转 + 750ms 金边流光（PathMeasure 沿六边形周长扫过）+ 扩散六边形光环
- 环境动效：hub 外圈呼吸光，2.5fps（烘焙半分辨率位图，仅改 alpha）
- 音效由 `tools/gen_launcher_sounds.py` 用标准库合成：
  - `tick.wav` 金属轮盘刻度
  - `select.wav` 深调金属钟声
  - `launch.wav` 能量启动声
  - `panel.wav` 快捷面板刻度
  - `power.wav` 低音电源确认

## 性能

| 指标 | 结果 |
|---|---|
| 空闲 CPU | **4.5%**（10s /proc tick 采样） |
| PSS | **56MB** |
| SoC 温度 | **57°C**（空闲） |

性能取舍记录：

- 60fps 的 View alpha 呼吸动画在 S905X3 上约 **48% CPU**，不可接受
- 8fps 直接重绘 SweepGradient 约 10%，仍偏高
- 最终：烘焙半分辨率位图 + 2.5fps alpha 更新 → 4-5%，观感仍是缓慢呼吸

## 代码映射

- `CarouselView.java`
  - `Item.type` 类型标签
  - 选中节点双层框、`startFx()`（sweepP / burstP）、hub 类型行
  - `DPAD_DOWN` → `Listener.onRequestQuickPanel()`
  - 新增 5 个 SoundPool 音效与对外播放方法
- `MainActivity.java`
  - `buildQuickPanel()` / `addQuickItem()`：快捷卡片、焦点态、左键返回
  - `openSettings()` / `openNetwork()` / `openCast()` / `showPowerDialog()`
  - `networkStatus()` 实时 IP
  - `dispatchKeyEvent()`：返回键在弹窗/列表/快捷/轮盘四级处理
  - BUILD 07、`SYSTEM NOMINAL` 标签、动态提示
- `HubGlowView.java`：烘焙位图 + 2.5fps 呼吸

## 验收

- 真机：Amlogic S905X3 电视盒子（Android 9，32 位 `armeabi-v7a`）
- 已验证：轮转、启动 Kodi、全部应用列表、返回键、系统快捷四项、电源弹窗取消、网络/投屏/设置跳转、Home 回桌面
- 构建：`bash launcher/build.sh` → `launcher/build/diy-os.apk`
