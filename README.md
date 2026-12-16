# X GIF 提取器 V3.2

Android 公开帖子动图提取与本地视频编辑工具。支持一键批量解析、下载、转换及保存，独立提取、任务、编辑、我的四个页面，后台下载、断网恢复及任务持久化。

## 下载

- [V3.2 签名 APK](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/download/v3.2/X_GIF_Extractor_v3.2.apk)
- [V3.2 Release 与校验文件](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/tag/v3.2)
- [V3.2 洁净源码 ZIP](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/download/v3.2/X_GIF_Extractor_v3.2_source.zip)
- 历史版本：[V3.1](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/tag/v3.1)、[V3.0](https://github.com/yuyuyuyin404/X-GIF-Extractor/releases/tag/v3.0)

Android 8.0+，VersionCode 32；自动相册保存需要 Android 10+。固定签名版可覆盖升级，V2.0 临时签名版可能不兼容。

## 使用

复制公开帖子链接或分享至应用，在提取页选择 GIF 或原始媒体、画质，再点击一键提取并保存。批量运行中可切换页面。失败项目在任务页恢复；GIF 转换仍需要保持应用前台。单批最多 10 个不同帖子。

## 在线更新

默认版本源：`https://raw.githubusercontent.com/yuyuyuyin404/X-GIF-Extractor/main/version.json`。
旧版本若使用私有版本地址，请手动设置为此公开地址。

## 本版变更与测试

见 [V3.2 更新日志及专项验收](docs/V3.2.md)。测试环境及素材限定，不保证固定提速比例，也不代表全量测试通过。失败恢复为重新下载。

## 源码与构建

`source/` 为已验收版本的 Android 源码，JDK 17、Gradle 8.9、Android SDK 35；`tests/` 为 JavaScript 回归测试代码。自行构建不具有正式发布签名。正式 APK 与独立洁净源码 ZIP 为验收原件，不包含签名私钥、私有构建历史、测试媒体或签名备份。

仅处理有权保存的公开媒体。
