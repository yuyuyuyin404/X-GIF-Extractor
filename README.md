# X GIF 提取器 V3.1

Android 公开帖子动图提取与本地视频编辑工具。支持批量解析、系统后台下载、任务恢复、GIF 裁剪、黑边检测、旋转、镜像、倒放、变速、水印及自适应调色板。

## 下载

- [V3.1 签名 APK](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/download/v3.1/X_GIF_Extractor_v3.1.apk)
- [V3.1 Release 与校验文件](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/tag/v3.1)
- [V3.1 洁净源码 ZIP](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/download/v3.1/X_GIF_Extractor_v3.1_source.zip)
- [历史版本 V3.0](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/tag/v3.0)

Android 8.0+，VersionCode 31。固定签名版可覆盖升级，V2.0 临时签名版可能不兼容。

## 在线更新

默认版本源：`https://raw.githubusercontent.com/yuyuyuyin404/X-GIF-Extractor/main/version.json`。
V3.0 若使用旧私有版本地址，请手动设置为此公开地址。

## 本版变更与测试

见 [V3.1 更新日志及验收范围](docs/V3.1.md)。专项回归通过，不代表全量测试完成。后台失败恢复为重新下载，不保证断点续传。第三方接口可能变动，GIF 编码需要前台运行。

## 源码与构建

`source/` 是已验收版本的 Android 源码，JDK 17、Gradle 8.9、Android SDK 35。
`tests/` 包含 JavaScript 回归测试。自行构建 APK 不具有正式发布签名。
正式 APK 与独立洁净源码 ZIP 均为验收时的原始产物。此仓库不包含签名私钥、私有构建历史、测试媒体或签名备份。

仅处理有权保存的公开媒体。
