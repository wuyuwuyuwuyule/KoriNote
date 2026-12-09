# KoriNote

> 一款本地优先、纯粹离线、所见即所得的 Android 富文本笔记应用。
> An offline-first, WYSIWYG rich-text note-taking app for Android.

## ✨ 核心特性

- **真正所见即所得的离线富文本编辑器**：基于 TipTap / ProseMirror 深度定制，完全离线运行，零 Markdown 语法干扰，所见即所得。
  - 完整排版能力：撤销/重做、多级标题（H1–H3）、加粗/斜体/下划线/删除线、文字颜色与高亮底色、对齐方式、引用块、分割线、无序/有序/待办清单、代码块、表格、超链接。
  - 本地图片支持：支持一次插入多张本地图片、4 档等比缩放（50% / 75% / 原图 / 125%）以及原生全屏缩放查看。
  - **可自定义工具栏**：支持自由选择常驻主工具栏的常用按钮、调整排序，其余功能收纳入二级菜单。
- **清爽卡片流与横向文件夹胶囊栏**：
  - 顶部横向文件夹胶囊筛选栏（文件夹管理按钮 + 高亮「全部」+ 自定义文件夹彩色圆点）。
  - 单列圆角笔记卡片：加粗标题、1–2 行纯文本摘要、置顶与中文相对时间、有图笔记自动在右侧展示本地缩略图。
- **隐私与数据安全**：
  - 所有笔记、文件夹与图片均保存在手机本地，支持本地 JSON 备份与恢复、密码/生物识别应用锁、防截屏保护。
  - 支持多格式兼容（富文本默认，同时保留纯文本、Markdown、Todo.txt 与手绘笔记）及 HTML/PDF 导出打印。

## 🛠️ 技术架构

- **Android / UI**：Kotlin + Jetpack Compose（Material 3）+ Room + DataStore + Glance 小部件 + Coil
- **离线富文本内核**：TipTap + ProseMirror，通过 `rich-editor/` 使用 `pnpm` + `esbuild` 打包为单个离线 HTML 资源嵌入 Android `assets/`，经由 `WebViewAssetLoader` 在离线环境下安全加载。

## 📦 云端构建与下载 APK（GitHub Actions）

项目已配置自动化云端打包工作流（[.github/workflows/android-build.yml](.github/workflows/android-build.yml)），无需在本地配置 Android SDK 或 Gradle：

1. **自动打包**：每次推送代码到 `master` / `main` 分支，或在 GitHub 仓库的 **Actions → Build Android APK → Run workflow** 中点击运行，云端会自动先编译离线富文本编辑器，再构建 Android APK。
2. **下载安装包**：构建完成后，在运行记录底部 **Artifacts** 中下载 `KoriNote-arm64-v8a-*`（绝大多数现代 Android 手机推荐）或 `KoriNote-all-apks-*` 解压即可安装；若推送了版本标签（如 `v1.0.0`）或在手动触发时勾选「同时发布到 GitHub Releases」，会在 **Releases** 页面直接提供免解压的 `.apk` 下载链接。
3. **可选：配置固定签名正式版（Release）**：
   - 未配置签名密钥时，默认自动构建可直接安装的测试版（Debug）APK。
   - 若希望每次更新都能**直接覆盖安装且不丢失本地笔记**，可在仓库 **Settings → Secrets and variables → Actions** 中添加以下 4 个 Secrets，添加后云端会自动切换为 R8 压缩优化的固定签名正式版（Release）：
     - `KORINOTE_KEYSTORE_BASE64`：`.jks` 签名证书的 Base64 编码内容
     - `KORINOTE_KEYSTORE_PASSWORD`：证书库密码
     - `KORINOTE_KEY_ALIAS`：密钥别名
     - `KORINOTE_KEY_PASSWORD`：密钥密码

## 📜 开源协议与致谢（AGPL-3.0）

本项目遵循 **GNU Affero General Public License v3.0 (AGPL-3.0)** 开源发布，完整协议见 [LICENSE.txt](LICENSE.txt)。

### 上游派生声明

KoriNote 是基于 [YangDai2003/Kori](https://github.com/YangDai2003/Kori)（原作者 Yang Dai，AGPL-3.0）开发的衍生开源项目。

**主要修改记录（2026）**：
1. 新增离线所见即所得富文本编辑器模块（`rich-editor/`），基于 TipTap & ProseMirror 构建，支持自定义主工具栏顺序与常驻按钮、本地多图插入与 4 档缩放等。
2. 扩展 `NoteType.RICH_TEXT` 并设为默认新建笔记类型，集成 Android `WebViewAssetLoader`、原生相册/全屏看图/打印及 DataStore 持久化。
3. 重构首页笔记列表为清爽单列圆角卡片与顶部横向文件夹胶囊栏，新增本地缩略图解析与中文相对时间展示。
4. 独立应用品牌标识（`KoriNote`）、独立 Android 包名（`io.korinote.app`）及全新自适应矢量图标。

更多第三方开源组件与版权声明请参阅 [NOTICE.md](NOTICE.md)。

## 🔐 隐私政策

详情请参阅 [PRIVACY_POLICY.md](PRIVACY_POLICY.md)。
