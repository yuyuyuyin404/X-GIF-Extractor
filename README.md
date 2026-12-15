# X GIF 提取器 V3.0

安卓公开帖子动图提取及本地视频编辑工具。

## 安装

- [下载 V3.0 签名 APK](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/download/v3.0/X_GIF_Extractor_v3.0.apk)
- [SHA-256 校验文件](downloads/X_GIF_Extractor_v3.0.sha256)
- Android 8.0+；应用包名 `com.xgif.extractor`，VersionCode 30。
- V2.1/V2.2 固定签名版可覆盖升级；V2.0 临时签名版不一定兼容。

## 功能
多接口解析、自动重试、系统分享、进度与诊断、后台原媒体下载、批量队列、历史收藏、裁剪、黑边检测、GIF 压缩、旋转、镜像、倒放、速度、水印与色彩抖动。GIF 编码在前台执行。

## 更新检测
在现有 V3.0 设置中的版本 JSON 地址填入：
`https://raw.githubusercontent.com/yuyuyuyin404/X-GIF-Extractor/main/version.json`
公开版本源不需要 GitHub 登录。现有版本不会自动改变默认私有地址。

## 测试
2026-12-15：私有构建 #13 的回归、GIF 独立完整解码、编译与固定签名验证通过；Android 15 模拟器通过 V2.2 安装、V3.0 原地覆盖、UI 启动及重启冒烟测试。真实 X 批量网络和 V3.0 手机全功能仍需验证。

## 源码
`source/` 为 V3.0 Android 工程，使用 JDK 17、Android SDK 35、Gradle 8.9。自行编译的调试 APK 不具有正式发布签名。正式 APK 由独立私有构建系统签名；仓库不包含签名私钥、密码或私有构建产物备份。

仅处理有权保存的公开媒体。第三方解析服务可能限流或变动。
