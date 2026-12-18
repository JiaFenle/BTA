# BTA · 哔哩哔哩缓存管理器

一个 Android 端的 B 站缓存视频管理工具：扫描并解析哔哩哔哩缓存，用 FFmpeg 将分离的音视频合并、转码或提取音频，界面参考 Apple App Store：大标题、圆角卡片、半透明悬浮 Dock。

![platform](https://img.shields.io/badge/Android-8.0%2B-3DDC84)
![kotlin](https://img.shields.io/badge/Kotlin-2.1-7F52FF)
![compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![ffmpeg](https://img.shields.io/badge/FFmpeg-8.1-007808)

## 功能

- **缓存扫描**：自动识别 `tv.danmaku.bili` / `tv.danmaku.bilibilihd` 的缓存目录，解析 `entry.json`、`index.json`、`video.m4s`、`audio.m4s`、`danmaku.xml`
- **媒体库**：按标题 / UP 主搜索，按 H.264 / H.265 / AV1 筛选，展示清晰度、编码、体积、缓存时间
- **批量管理**：在媒体库中长按任意视频进入批量模式，可多选后批量封装、批量转码（H.264 / H.265 / AV1）、批量提取音频或批量删除缓存
- **应用内 / 应用外播放**：缓存视频可在应用内用 Media3 ExoPlayer 直接播放（进度条、暂停、重播），也可调用系统播放器或第三方播放器打开
- **音频页**：单独一页列出所有含音轨的缓存与已导出的 M4A，可应用内播放、应用外播放或一键提取音频
- **FFmpeg 处理**
  - 原样封装：音视频直通合并为 MP4（`-c copy`，最快）
  - H.264：`libx264` 软件编码，兼容性最好
  - H.265 / HEVC：`libx265`，同画质体积更小
  - AV1：`libaom-av1`，压缩率最高（软件编码，耗时较长）
  - 仅音频：提取音轨并转码为 AAC（`.m4a`）
- **后台任务**：前台服务 + 通知进度，支持取消、查看 FFmpeg 日志、分享输出文件
- **日志管理**：任务完成 / 失败时自动把完整 FFmpeg 日志保存到 `Logs/` 目录，支持单任务导出日志、设置页合并导出全部日志；日志每 7 天自动清理（WorkManager 定时任务 + 启动时检查）
- **提权中心**：Root / Shizuku / 无线 ADB / 有线 ADB 四种方式，用于绕过 Android 11+ 对 `Android/data` 的读取限制
- **界面**：App Store 风格大标题、精选卡片、分组设置、深色模式；底部悬浮 Dock 分配为「今天 / 缓存 / 音频 / 任务 / 设置」

## 界面与 Dock

| 位置 | 按钮 | 作用 |
| --- | --- | --- |
| 1 | 今天 | 概览页：缓存统计、精选卡片、最近缓存、提权提醒 |
| 2 | 缓存 | 媒体库：搜索、筛选、长按批量管理、查看详情、播放与导出 |
| 3 | 音频 | 缓存音轨与已导出音频：应用内播放、应用外播放、提取 M4A |
| 4 | 任务 | FFmpeg 任务队列、进度、日志、分享 |
| 5 | 设置 | 提权中心、存储、编码偏好、关于 |

> 缓存扫描入口在「今天」精选卡片与「缓存」页右上角刷新按钮；1.0.0 版 Dock 中央的渐变扫描按钮已移除，由「音频」标签取代。

## 提权方式

Android 11 起，普通应用无法直接读取其他应用的 `Android/data`，而 B 站缓存正保存在
`/storage/emulated/0/Android/data/tv.danmaku.bili/download`。BTA 提供四种提权方式：

| 方式 | 前提 | 权限身份 | 说明 |
| --- | --- | --- | --- |
| Root | 设备已 Root（Magisk / KernelSU 等） | `root` | 通过 `su -c` 执行，最稳定 |
| Shizuku | 安装并启动 [Shizuku](https://shizuku.rikka.app/)，授权 BTA | `shell` | 无需 Root，适合大多数设备 |
| 无线 ADB | 开发者选项开启「无线调试」；或电脑执行 `adb tcpip 5555` | `shell` | 连接 `127.0.0.1:5555` 等端口 |
| 有线 ADB | USB 连接电脑并开启 USB 调试 | `shell` | 应用内实现 ADB 传输层，直接与 adbd 通信，首次需在系统弹窗允许调试 |

提权仅用于读取缓存与复制文件，BTA 不会修改 B 站原始缓存（删除操作除外，需二次确认）。

## FFmpeg 编解码矩阵

内置 `dev.ffmpegkit-maintained:ffmpeg-kit-full-gpl:8.1.9`（FFmpeg 8.1 维护分支，含 libx264 / libx265 / libaom-av1 / dav1d / opus）：

| 编码 | 解码 | 编码 | 说明 |
| --- | --- | --- | --- |
| H.264 / AVC | ✅ | ✅ `libx264` | 默认，兼容性最好 |
| H.265 / HEVC | ✅ | ✅ `libx265` | `-tag:v hvc1`，系统相册可识别 |
| AV1 | ✅ `libdav1d` | ✅ `libaom-av1` | 软件编码，压缩率最高、耗时较长（`-cpu-used 8 -row-mt 1`） |
| AAC 音频 | ✅ | ✅ | 输出 MP4 / M4A |

> 1.1.0 及以前使用的 `com.arthenica:ffmpeg-kit-full:6.0-2` 实际不包含 `libx264`、`libx265` 与 `libaom-av1`，转码 AV1 会报 `Unknown encoder 'libaom-av1'`；1.2.0 已切换为包含完整 GPL 编码器的维护版 `ffmpeg-kit-full-gpl 8.1.9`。

## 使用步骤

1. 安装 APK（`arm64-v8a` 为手机版本，`x86_64` 为模拟器版本）
2. 打开「设置 → 提权中心」，选择任一方式并启用，确认显示「可访问 Android/data」
3. 在哔哩哔哩中缓存视频
4. 在「今天」页点击「立即扫描」，或进入「缓存」页点击右上角刷新按钮
5. 点击某个缓存 → 应用内播放 / 应用外播放，或选择「原样封装 / H.264 / H.265 / AV1 / 仅音频」
6. 在「缓存」页长按任意视频进入批量管理，可多选后批量封装、转码、提取音频或删除
7. Dock 的「音频」页可集中管理缓存音轨与已导出的 M4A
8. 在「任务」页查看进度，完成后可分享到其他应用或文件管理器

> 输出文件位于应用外部目录 `Android/data/com.jiafenle.bta/files/Exports/`，可通过分享发送到相册、网盘或其他应用。
> 播放前会在应用外部目录 `Playback/` 生成无损封装缓存（`-c copy`，不重新编码），再次播放直接复用。

## 构建

环境：JDK 17、Android SDK 35（build-tools 35.0.0）、Gradle 8.14。

```bash
# Debug
gradle :app:assembleDebug

# Release（需要在项目根目录放置 signing.properties）
gradle :app:assembleRelease
```

`signing.properties` 示例：

```properties
storeFile=/path/to/your.jks
storePassword=******
keyAlias=bta
keyPassword=******
```

产物（按 ABI 拆分）：

- `app/build/outputs/apk/release/BTA-release-1.2.0-arm64-v8a.apk`
- `app/build/outputs/apk/release/BTA-release-1.2.0-x86_64.apk`

## 下载

前往 [Releases](https://github.com/JiaFenle/BTA/releases) 下载最新版本：

| 文件 | 适用设备 |
| --- | --- |
| `BTA-release-1.2.0-arm64-v8a.apk` | 绝大多数 Android 手机 / 平板 |
| `BTA-release-1.2.0-x86_64.apk` | Android 模拟器（x86_64）、部分特殊设备 |

## 常见问题

**Q：扫描提示无法读取缓存目录？**
A：Android 11+ 的限制。请到「设置 → 提权中心」启用 Root / Shizuku / ADB 之一。

**Q：Shizuku 显示“服务未运行”？**
A：请先安装并启动 Shizuku（可通过无线调试启动），再回到 BTA 点击刷新并授权。

**Q：无线 ADB 连不上？**
A：Android 11+ 的无线调试端口是随机的，需使用「无线调试」页面显示的端口；若使用电脑执行过 `adb tcpip 5555`，则填写 `127.0.0.1:5555`。首次连接需要在手机弹窗中允许该电脑/应用的调试密钥。

**Q：有线 ADB 一直握手超时？**
A：请确认数据线连接、USB 调试已开启，并在首次连接时勾选「一律允许使用这台计算机进行调试」。部分厂商 ROM 需要额外开启「USB 安装 / USB 调试（安全设置）」。

**Q：AV1 转码很慢？**
A：AV1 为软件编码（libaom-av1），速度取决于 CPU 与视频时长，长视频可能需要较长时间。日常使用建议「原样封装」或 H.264 / HEVC。1.2.0 起已修复 `Unknown encoder 'libaom-av1'`，可正常输出 AV1 MP4。

**Q：转码日志保存在哪里？会自动清理吗？**
A：任务结束（成功 / 失败 / 取消）时会自动写入 `Android/data/com.jiafenle.bta/files/Logs/`，包含任务信息、完整 FFmpeg 命令与输出。可在「任务」页单个任务点「导出日志」，或在「设置 → 日志」合并导出全部日志并分享。日志默认保留 7 天，每 7 天由定时任务自动清理，应用启动时也会检查一次。

**Q：转码后的文件在哪里？**
A：`Android/data/com.jiafenle.bta/files/Exports/`，在任务页可直接分享，或使用文件管理器访问。

**Q：点击播放后为什么要等几秒？**
A：B 站缓存的 `video.m4s` 与 `audio.m4s` 是分离的，BTA 会先复制并用 FFmpeg 无损封装为单个文件再播放。封装结果缓存在 `Playback/`，同一视频第二次播放会直接打开。

**Q：应用外播放没有反应？**
A：系统需要至少一个支持 `video/mp4` 或 `audio/mp4` 的播放器。BTA 会弹出播放器选择器，请确保已安装系统相册 / 第三方播放器。

**Q：批量任务会同时跑很多个吗？**
A：不会。批量添加的任务会进入队列，前台服务按顺序串行执行，避免同时启动多个 FFmpeg 进程导致内存不足。

## 技术栈

- Kotlin + Jetpack Compose（Material 3）
- [ffmpeg-kit](https://github.com/ffmpegkit-maintained/ffmpeg) 8.1.9（full-gpl 维护分支）
- [Shizuku API](https://github.com/RikkaApps/Shizuku-API) 13.1.5
- [adblib](https://github.com/tananaev/adblib)（TCP ADB），USB ADB 为自研传输层
- [Media3 ExoPlayer](https://developer.android.com/media/media3/exoplayer) 1.5.1
- WorkManager（日志定时清理）
- Coil、DataStore、Coroutines

## 免责声明

本项目仅用于管理用户自己已经缓存的视频，方便导出与格式转换。缓存内容的版权归哔哩哔哩及原作者所有，请勿用于任何侵权用途。使用本工具产生的后果由使用者自行承担。
