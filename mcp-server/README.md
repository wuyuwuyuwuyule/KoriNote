# KoriNote MCP Server

为 **澄记 KoriNote** 打造的云同步 **Model Context Protocol (MCP)** 服务端，支持通过外部 AI Agent（AntiGem、Claude Desktop、Cursor、Cherry Studio、RikkaHub、dshgo 等）安全读写笔记、两级文件夹与原生待办事项，**无需修改 Android APK**。

---

## 核心特性

- **100% 协议兼容 KoriNote Android**：直接复用 `sync_index.json` / `notes/<id>.json` / SHA-256 哈希与两级文件夹/原生待办协议（`CloudSyncModels.kt` & `CloudSyncEngine.kt`），手机端与 Agent 双向无缝同步。
- **双云端存储后端**：
  - **GitHub 私有同步仓库**（推荐，使用 Git Data API 原子提交 + `force: false` 防并发覆盖）
  - **WebDAV**（支持坚果云、Nextcloud、Alist 等，`MKCOL` 自动建目录 + 404/409 自恢复）
- **本地增量哈希缓存**：基于 `sync_index.json` 中的笔记 SHA-256 哈希做本地磁盘 + 内存增量缓存，列表与全文检索极快，大幅节省 API 配额。
- **双传输协议**：
  - **本地 `stdio`**：适合 AntiGem、Claude Desktop、Cursor、Cherry Studio 等本机客户端。
  - **本地 Node `Streamable HTTP` (`/mcp`) + 兼容 `SSE` (`/sse` + `/messages`)**：强制 `Authorization: Bearer <token>` 认证，适合手机端 RikkaHub、dshgo 及局域网/远程桌面客户端。
- **富文本媒体保护**：读取 `RICH_TEXT` 笔记时将 TipTap HTML 转为干净 Markdown，自动将本地图片与附件保护为 `[[kori-image:N]]` / `[[kori-attachment:N]]` 占位符；写回时原样还原 TipTap HTML，不破坏手机端图片缩放与附件卡片。

---

## 五层防误删 / 防误改安全护栏（默认开启）

1. **禁止永久删除**：不提供任何永久删除笔记、清空回收站或删除文件夹的工具；`trash_note` 仅软删除移入回收站，随时可用 `restore_note` 恢复。
2. **自动修改前快照**：每次 `update_note`、`append_note`、`batch_organize_notes`、`trash_note`、`delete_todo` 写入前，自动将原始状态备份至云端隐藏目录 `.mcp_backups/`（Android 端自动忽略），可随时通过 `list_note_backups` + `restore_note_backup` 一键回滚（且 GitHub 后端还保留完整 Git Commit 历史）。
3. **破坏性编辑拦截**：`update_note` 若检测到正文纯文本缩水超过 **30%**（可配）或丢失任意已有图片/附件占位符，默认直接拦截拒绝写入；手绘笔记（`Drawing`）禁止覆盖正文。
4. **乐观并发锁**：`update_note` 必须携带 `read_note` 返回的 SHA-256 `expectedHash`，且 GitHub 分支更新严格使用 `force: false`，绝不静默覆盖你在手机上刚编辑的内容。
5. **三级权限控制（`KORINOTE_PERMISSION_LEVEL`）**：
   - `read-only`：仅允许读取、搜索、列出、查备份与查状态。
   - `safe-write`（**默认**）：允许新建、追加、安全编辑、批量整理（默认 `dryRun: true` 预览）、恢复笔记、管理两级文件夹、创建/修改/勾选待办、恢复备份；**禁止** `trash_note`、`delete_todo` 以及 `confirmDestructive: true` 强制覆盖。
   - `full`：在 `safe-write` 基础上允许移入回收站、删除待办及显式确认的破坏性编辑（仍保留 `.mcp_backups/` 备份且无永久删除）。

---

## 全部 20 个 MCP 工具一览

| 分类 | 工具名 | 说明 | 最低权限 |
| --- | --- | --- | --- |
| 笔记 | `list_notes` | 按文件夹（含子文件夹）/置顶/回收站/类型列出笔记摘要与哈希 | `read-only` |
| 笔记 | `search_notes` | 多关键词全文检索标题与正文，返回上下文片段 | `read-only` |
| 笔记 | `read_note` | 读取完整笔记（富文本转 Markdown + 媒体占位符保护） | `read-only` |
| 笔记 | `create_note` | 新建笔记（默认 `RICH_TEXT`，Markdown 自动转 TipTap HTML） | `safe-write` |
| 笔记 | `append_note` | 安全追加内容至笔记末尾（不动原有内容与媒体，自动备份） | `safe-write` |
| 笔记 | `update_note` | 更新笔记（需 `expectedHash`，媒体还原 + 防误删检查 + 自动备份） | `safe-write` (`confirmDestructive` 需 `full`) |
| 笔记 | `batch_organize_notes` | 批量移动文件夹/置顶/移入回收站（默认 `dryRun: true` 先预览） | `safe-write`（含 `trash` 需 `full`） |
| 笔记 | `trash_note` | 软删除移入回收站（自动备份，绝不硬删除） | `full` |
| 笔记 | `restore_note` | 从回收站恢复笔记 | `safe-write` |
| 文件夹 | `list_folders` | 获取严格两级目录树及直属/汇总笔记数量 | `read-only` |
| 文件夹 | `create_folder` | 新建顶层文件夹或二级子文件夹 | `safe-write` |
| 文件夹 | `rename_folder` | 重命名、调整父文件夹（严格两级校验）、颜色与星标 | `safe-write` |
| 待办 | `list_todos` | 列出原生待办（含解码后的子任务列表、逾期/今日分类与哈希） | `read-only` |
| 待办 | `create_todo` | 新建原生待办（支持备注、截止日期 `YYYY-MM-DD`、置顶与子任务） | `safe-write` |
| 待办 | `update_todo` | 更新待办属性或替换子任务 | `safe-write` |
| 待办 | `toggle_todo` | 一键勾选/取消待办或其指定子任务 | `safe-write` |
| 待办 | `delete_todo` | 按 KoriNote 墓碑协议删除待办（同步保存 `.mcp_backups/todos/` 备份） | `full` |
| 备份与状态 | `list_note_backups` | 查看 `.mcp_backups/` 历史快照及 GitHub 最近提交记录 | `read-only` |
| 备份与状态 | `restore_note_backup` | 从指定快照一键恢复笔记（恢复前自动备份当前状态） | `safe-write` |
| 备份与状态 | `get_sync_status` | 测试云端连接、查看同步索引版本号、数据统计、护栏配置与缓存命中率 | `read-only` |

---

## 快速开始

### 1. 安装与构建（需要 Node.js >= 20 与 `pnpm`）

```bash
cd mcp-server
pnpm install
pnpm run build
```

### 2. 配置环境变量

复制 `.env.example` 为 `.env`（已被 `.gitignore` 忽略，不会被提交）：

```bash
cp .env.example .env
```

#### 方案 A：GitHub 私有同步仓库（与手机端 KoriNote 设置一致）

```env
KORINOTE_PROVIDER=github
KORINOTE_GITHUB_REPO=your-username/KoriNote-Sync
KORINOTE_GITHUB_BRANCH=main
KORINOTE_GITHUB_REMOTE_DIR=KoriNote
KORINOTE_GITHUB_TOKEN=github_pat_xxxxxxxxxxxxxxxxxxxx
KORINOTE_PERMISSION_LEVEL=safe-write
```

#### 方案 B：WebDAV（如坚果云）

```env
KORINOTE_PROVIDER=webdav
KORINOTE_WEBDAV_URL=https://dav.jianguoyun.com/dav/
KORINOTE_WEBDAV_REMOTE_DIR=KoriNote
KORINOTE_WEBDAV_USERNAME=you@example.com
KORINOTE_WEBDAV_PASSWORD=your-app-password
KORINOTE_PERMISSION_LEVEL=safe-write
```

### 3. 一键检测云端连接与同步状态

```bash
pnpm run check
```

---

## 客户端接入指南

### 1. 本地 `stdio` 模式（AntiGem / Claude Desktop / Cursor / Cherry Studio）

在客户端的 MCP 配置中添加（将路径替换为你的实际绝对路径）：

```json
{
  "mcpServers": {
    "korinote": {
      "command": "node",
      "args": [
        "/ABSOLUTE/PATH/TO/KoriNote/mcp-server/dist/index.js"
      ],
      "env": {
        "KORINOTE_PROVIDER": "github",
        "KORINOTE_GITHUB_REPO": "your-username/KoriNote-Sync",
        "KORINOTE_GITHUB_BRANCH": "main",
        "KORINOTE_GITHUB_REMOTE_DIR": "KoriNote",
        "KORINOTE_GITHUB_TOKEN": "github_pat_xxxxxxxxxxxxxxxxxxxx",
        "KORINOTE_PERMISSION_LEVEL": "safe-write"
      }
    }
  }
}
```

> 若已在 `mcp-server/.env` 中写好配置，`env` 字段也可省略，程序会自动加载 `mcp-server/.env`。

### 2. 本地 `Streamable HTTP` & `SSE` 模式（RikkaHub / dshgo / 局域网远程接入）

在 `.env` 中设置一个强随机的 `KORINOTE_HTTP_TOKEN`（HTTP 模式强制要求）：

```env
KORINOTE_TRANSPORT=http
KORINOTE_HTTP_HOST=127.0.0.1
KORINOTE_HTTP_PORT=3789
KORINOTE_HTTP_TOKEN=replace-with-a-long-random-secret
```

启动服务：

```bash
pnpm run start:http
# 或指定参数：
node dist/index.js --transport http --host 127.0.0.1 --port 3789
```

可用端点：

- **Streamable HTTP（新版 MCP 客户端推荐）**：`http://127.0.0.1:3789/mcp`
- **Legacy SSE（RikkaHub / dshgo / 旧版客户端）**：`http://127.0.0.1:3789/sse`
- **健康检查**：`http://127.0.0.1:3789/health`

在客户端 Header 中配置：

```text
Authorization: Bearer <你的 KORINOTE_HTTP_TOKEN>
```

> 如需在局域网或公网访问，建议配合 Tailscale / Cloudflare Tunnel / Caddy HTTPS 反代使用，勿将明文 HTTP 暴露至公网。

---

## 开发与测试

```bash
pnpm run typecheck   # 严格 TypeScript 类型检查（含 src 与 tests）
pnpm run build       # 编译至 dist/
pnpm test            # 运行全部单元测试与 HTTP/SSE 端到端测试（纯 Node 内置测试器，零原生二进制依赖）
```
