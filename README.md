<p align="center">
  <img src="docs/icon.svg" width="72" height="72" alt="Qingdu">
</p>

<h1 align="center">轻读提词器</h1>

<p align="center">
  一款离线 Android 提词器。把文字框拖到镜头旁，录制时也能自然地看向观众。
</p>

<p align="center">
  <strong>简体中文</strong> · <a href="README.en.md">English</a>
  &nbsp;&nbsp;|&nbsp;&nbsp; <a href="https://github.com/c3hache/Qingdu-Telepromter/releases/tag/v1.0">v1.0</a> &nbsp;·&nbsp; <a href="LICENSE">MIT</a> &nbsp;·&nbsp; Android 8.0+ &nbsp;·&nbsp; 7 种界面语言
</p>

<p align="center">
  <a href="https://github.com/c3hache/Qingdu-Telepromter/releases/download/v1.0/Qingdu-v1.0.apk">下载 APK</a> &nbsp;·&nbsp;
  <a href="#第一次提词">第一次提词</a> &nbsp;·&nbsp;
  <a href="docs/screenshots/zh/settings.png">提词设置</a> &nbsp;·&nbsp;
  <a href="#源码构建">源码构建</a>
</p>

| 文稿库 | 当前行高亮 | 自定义文字范围 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/zh/library.png" alt="带四篇示例文稿的首页" width="244"> | <img src="docs/screenshots/zh/reader.png" alt="正在提词的高亮行和播放控制栏" width="244"> | <img src="docs/screenshots/zh/area.png" alt="带四角拖动手柄的文字范围" width="244"> |

## 下载安装

在本仓库的 **Releases → v1.0 → Assets** 下载 `Qingdu-v1.0.apk`，传到 Android 手机后打开安装。页面中的 Source code 压缩包供开发者使用。需要验证文件时可[校验安装包](#校验安装包)。

已安装同一签名的内部测试版（含 1.2.0）可以直接覆盖安装。正式版显示为 **1.0**，Android 内部版本号已升至 **6**。请保留旧应用，卸载会清除本机文稿。

## 第一次提词

1. **选稿。** 打开首页示例，或点「新建文稿」粘贴正文。点「开始提词」进入阅读页。
2. **把文字放在镜头旁。** 点「范围 → 自由框选」，沿对角线拖出矩形。拖框内移动，拖边缘或四角缩放。点「完成」保存。横屏和竖屏分别记忆，所有文稿共用。
3. **试读。** 点播放，倒计时结束后开始滚动。点正文暂停或继续，上下滑动找回刚才的一句。全屏暂停时可点「退出全屏」。
4. **边拍边读。** 点「悬浮」，根据提示允许轻读显示在其他应用上层，然后打开相机或直播应用。拖「移动」调整位置，拖三角手柄改变大小，点 × 关闭。视频由相机应用录制，部分应用可能会隐藏悬浮窗。

## 按习惯调整

| 操作 | 用法 |
| --- | --- |
| 调整节奏 | 点「速度」或按音量键。速度按每分钟非空白字符数计算，文稿时长为估算值。 |
| 提高可读性 | 设置字号、行距、粗体、居中和阅读线位置。可选六种配色，包括黑底白字和白底黑字。 |
| 使用反射式提词器 | 在设置中开启水平或垂直镜像。只翻转文字区域，控件方向不变。 |
| 外接键盘或遥控器 | 空格或回车控制播放，上下键逐行定位，左右键调速。蓝牙遥控器需能发送对应按键。 |
| 管理文稿 | 点封面更换图片。长按文稿进入多选，可批量收藏、取消收藏或删除。 |
| 切换语言 | 点右上角调节图标，打开「界面语言」。可跟随系统，或选择简体中文、英语、西班牙语、法语、德语、葡萄牙语和日语。已有文稿保留原文。 |

## 文稿与隐私

- **Word** 支持常见的 DOC（Word 97–2003）和 DOCX，文件上限为 16 MB。仅提取正文，复杂排版、图片和扫描件不做识别。密码保护的文件需先另存为未加密副本。
- **TXT 和 Markdown** 文件上限为 512 KB，支持 UTF-8、带 BOM 的 UTF-16 和 GB18030。Markdown 按原文显示。
- **本机保存** 文稿、阅读位置、偏好和缩小后的封面。无需账号，应用未申请网络、摄像头、麦克风或全部文件访问权限。文件和图片由系统选择器授权，悬浮窗权限可选。
- **备份** 请用「分享文本」另存重要文稿。删除文稿不会删除原文件，卸载应用会移除本机数据。

## 校验安装包

下载同一版本的 `SHA256SUMS.txt`，使用 PowerShell 执行以下命令，核对输出的 SHA-256 值。

```powershell
Get-FileHash .\Qingdu-v1.0.apk -Algorithm SHA256
```

在 Linux 上可将两个文件放在同一目录，执行 `sha256sum -c SHA256SUMS.txt`。

## 源码构建

项目使用 Kotlin、Jetpack Compose 和 Material 3。用 Android Studio 打开仓库根目录，安装 Android SDK Platform 37.0 和 Build Tools 36.0.0，使用兼容 Gradle 9.4.1 的 JDK。首次构建需下载依赖。

| 环境 | 构建调试版 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| macOS / Linux | `sh ./gradlew :app:assembleDebug` |

调试安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。将任务改为 `:app:assembleRelease` 可生成未签名的发布包。自行分发时请用自己的密钥签名。不同签名无法直接覆盖安装。

应用 ID 为 `cn.qingdu.prompt`。本次发布在 Android 17 模拟器上验证了全新安装和从内部版本 1.2.0 升级。

## 许可证

轻读提词器采用 [MIT 许可证](LICENSE)。Copyright © 2026 c3hache。第三方依赖保留各自的许可证。
