import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import type { KoriNoteMcpConfig } from '../src/config.js'
import { computeNoteHash } from '../src/protocol/hash.js'
import {
  createEmptySyncIndex,
  type NoteEntity,
  type PermissionLevel,
  type SyncNotePayload,
} from '../src/protocol/types.js'
import { GuardrailError, KoriNoteService } from '../src/store/korinote-service.js'
import { LocalIncrementalCache } from '../src/store/local-cache.js'
import type {
  CommitBatchRequest,
  CommitBatchResult,
  StorageTransport,
} from '../src/transport/storage-transport.js'

class InMemoryStorageTransport implements StorageTransport {
  readonly provider = 'github' as const
  readonly displayTarget = 'mock/KoriNote-Sync (main) · KoriNote'
  readonly cacheScopeKey = 'mock-scope'
  readonly files = new Map<string, Uint8Array>()
  commitCount = 0
  private headSeq = 1

  async testConnection(): Promise<string> {
    return 'Mock connection OK'
  }

  async getRemoteHeadToken(): Promise<string | null> {
    return `head-${this.headSeq}`
  }

  async getBytes(relativePath: string): Promise<Uint8Array | null> {
    const v = this.files.get(relativePath)
    return v ? new Uint8Array(v) : null
  }

  async listFiles(relativePrefix: string): Promise<string[]> {
    const clean = relativePrefix.replace(/^\/+|\/+$/g, '')
    const prefix = clean ? `${clean}/` : ''
    return Array.from(this.files.keys())
      .filter((k) => !prefix || k.startsWith(prefix) || k === clean)
      .sort()
  }

  async commitBatch(request: CommitBatchRequest): Promise<CommitBatchResult> {
    for (const w of request.writes) {
      this.files.set(w.relativePath, new Uint8Array(w.bytes))
    }
    for (const d of request.deletes ?? []) {
      this.files.delete(d)
    }
    this.commitCount++
    this.headSeq++
    return { commitSha: `commit-${this.headSeq}` }
  }

  async listRecentCommits() {
    return [
      {
        sha: `commit-${this.headSeq}`,
        message: 'latest mock commit',
        date: '2026-12-19T00:00:00Z',
        author: 'korinote-mcp',
      },
    ]
  }
}

function makeConfig(permissionLevel: PermissionLevel = 'safe-write'): KoriNoteMcpConfig {
  return {
    provider: 'github',
    github: {
      repository: 'mock/KoriNote-Sync',
      owner: 'mock',
      repoName: 'KoriNote-Sync',
      branch: 'main',
      remoteDir: 'KoriNote',
      token: 'test-token',
      displayTarget: 'mock/KoriNote-Sync (main) · KoriNote',
    },
    permissionLevel,
    maxShrinkRatio: 0.3,
    minShrinkCheckChars: 50,
    deviceId: 'test-mcp',
    cacheDir: '',
    transport: 'stdio',
    http: { host: '127.0.0.1', port: 3789, token: 'secret' },
  }
}

function seedRichNoteWithMedia(transport: InMemoryStorageTransport, note: NoteEntity) {
  const hash = computeNoteHash(note)
  const payload: SyncNotePayload = {
    note,
    hash,
    mediaPaths: note.noteType === 'Drawing' ? [`${note.id}/ink.png`] : [`${note.id}/pic.jpg`],
  }
  const index = createEmptySyncIndex('phone')
  index.revision = 1
  index.updatedAt = note.updatedAt
  index.notes[note.id] = {
    hash,
    updatedAt: note.updatedAt,
    isDeleted: note.isDeleted,
    mediaPaths: payload.mediaPaths,
  }
  transport.files.set(`notes/${note.id}.json`, Buffer.from(JSON.stringify(payload)))
  transport.files.set('sync_index.json', Buffer.from(JSON.stringify(index)))
  return hash
}

function expectGuardrailCode(code: GuardrailError['code']) {
  return (err: unknown) => err instanceof GuardrailError && err.code === code
}

describe('KoriNoteService: all 20 operations & 5 safety guardrails', () => {
  it('supports create -> read -> search -> append -> update -> backup restore lifecycle', async () => {
    const transport = new InMemoryStorageTransport()
    const cache = new LocalIncrementalCache(null, 'test')
    const service = new KoriNoteService(makeConfig('safe-write'), transport, cache)

    const workFolder = await service.createFolder({ name: '工作', color: 'blue', isStarred: true })
    const weeklySub = await service.createFolder({
      name: '周报',
      parentId: workFolder.folder.id,
    })

    await assert.rejects(
      () => service.createFolder({ name: '三级禁止', parentId: weeklySub.folder.id }),
      expectGuardrailCode('VALIDATION_ERROR')
    )

    const created = await service.createNote({
      title: '2026年12月项目总结',
      content:
        '# 目标\n\n完成了 KoriNote MCP Server 的架构设计与协议对齐。\n\n- [x] GitHub 同步协议\n- [ ] WebDAV 同步协议',
      folderId: weeklySub.folder.id,
      isPinned: true,
    })
    assert.equal(created.note.folderPath, '工作 / 周报')
    assert.equal(created.note.noteType, 'RICH_TEXT')

    const listed = await service.listNotes({
      folderId: workFolder.folder.id,
      includeSubfolders: true,
    })
    assert.equal(listed.total, 1)
    assert.equal(listed.notes[0].id, created.note.id)

    const searched = await service.searchNotes({ query: '架构设计 协议' })
    assert.equal(searched.total, 1)
    assert.ok(searched.hits[0].snippet.includes('架构设计'))

    const appended = await service.appendNote({
      noteId: created.note.id,
      content: '## 下周计划\n\n继续完善自动化测试与文档说明。',
      expectedHash: created.note.hash,
    })
    assert.match(appended.backupPath, /^\.mcp_backups\//)

    const readAfterAppend = await service.readNote({ noteId: created.note.id })
    assert.ok(readAfterAppend.content.includes('下周计划'))
    assert.equal(readAfterAppend.hash, appended.newHash)

    const updated = await service.updateNote({
      noteId: created.note.id,
      expectedHash: readAfterAppend.hash,
      content: `${readAfterAppend.content}\n\n补充：已通过所有单元测试。`,
    })
    assert.notEqual(updated.newHash, readAfterAppend.hash)

    const backups = await service.listNoteBackups({ noteId: created.note.id })
    assert.equal(backups.total, 2)
    const preAppend = backups.backups.find((b) => b.reason === 'pre-append')!
    assert.ok(preAppend)

    const restored = await service.restoreNoteBackup({ backupPath: preAppend.relativePath })
    assert.match(restored.previousStateBackupPath ?? '', /^\.mcp_backups\//)
    const readAfterRestore = await service.readNote({ noteId: created.note.id })
    assert.ok(!readAfterRestore.content.includes('下周计划'))
    assert.ok(readAfterRestore.content.includes('架构设计'))

    const status = await service.getSyncStatus()
    assert.equal(status.counts.activeNotes, 1)
    assert.equal(status.counts.folders, 2)
    assert.ok(status.cache.hits > 0)
  })

  it('Layer 3 & 4: blocks >30% shrink, dropped media placeholders, Drawing overwrites, and stale hashes', async () => {
    const transport = new InMemoryStorageTransport()
    const longParagraph =
      '这是一段很长的笔记正文内容，用来测试防误删截断保护机制是否能够准确拦截大幅度删减。'.repeat(3)
    const richNote: NoteEntity = {
      id: 'rich-media-1',
      title: '带图笔记',
      content: `<p>${longParagraph}</p><img src="https://appassets.androidplatform.net/files/rich-media-1/pic.jpg" alt="照片" data-scale="100">`,
      createdAt: '2026-12-15T00:00:00Z',
      updatedAt: '2026-12-15T00:00:00Z',
      isPinned: false,
      isDeleted: false,
      folderId: null,
      noteType: 'RICH_TEXT',
      isTemplate: false,
    }
    const initialHash = seedRichNoteWithMedia(transport, richNote)
    const safeService = new KoriNoteService(makeConfig('safe-write'), transport)

    const read = await safeService.readNote({ noteId: 'rich-media-1' })
    assert.ok(read.content.includes('[[kori-image:0]]'))

    await assert.rejects(
      () =>
        safeService.updateNote({
          noteId: 'rich-media-1',
          expectedHash: 'wrong-stale-hash',
          title: '改标题',
        }),
      expectGuardrailCode('CONFLICT')
    )

    await assert.rejects(
      () =>
        safeService.updateNote({
          noteId: 'rich-media-1',
          expectedHash: initialHash,
          content: longParagraph + ' 补充一句但不包含图片占位符',
        }),
      expectGuardrailCode('DESTRUCTIVE_EDIT_BLOCKED')
    )

    await assert.rejects(
      () =>
        safeService.updateNote({
          noteId: 'rich-media-1',
          expectedHash: initialHash,
          content: '太短了\n\n[[kori-image:0]]',
        }),
      expectGuardrailCode('DESTRUCTIVE_EDIT_BLOCKED')
    )

    await assert.rejects(
      () =>
        safeService.updateNote({
          noteId: 'rich-media-1',
          expectedHash: initialHash,
          content: '太短了\n\n[[kori-image:0]]',
          confirmDestructive: true,
        }),
      expectGuardrailCode('PERMISSION_DENIED')
    )

    const okEdit = await safeService.updateNote({
      noteId: 'rich-media-1',
      expectedHash: initialHash,
      content: `${longParagraph}\n\n新增的一段笔记。\n\n[[kori-image:0]]`,
    })
    const reread = await safeService.readNote({ noteId: 'rich-media-1', includeRawHtml: true })
    assert.ok(
      reread.rawHtml?.includes('https://appassets.androidplatform.net/files/rich-media-1/pic.jpg')
    )
    assert.ok(reread.rawHtml?.includes('data-scale="100"'))

    const fullService = new KoriNoteService(makeConfig('full'), transport)
    const confirmedShrink = await fullService.updateNote({
      noteId: 'rich-media-1',
      expectedHash: okEdit.newHash,
      content: '精简后的摘要。\n\n[[kori-image:0]]',
      confirmDestructive: true,
    })
    assert.match(confirmedShrink.backupPath, /^\.mcp_backups\//)

    const drawTransport = new InMemoryStorageTransport()
    const drawHash = seedRichNoteWithMedia(drawTransport, {
      id: 'draw-1',
      title: '手绘草图',
      content: '',
      createdAt: '2026-12-15T00:00:00Z',
      updatedAt: '2026-12-15T00:00:00Z',
      isPinned: false,
      isDeleted: false,
      folderId: null,
      noteType: 'Drawing',
      isTemplate: false,
    })
    const drawService = new KoriNoteService(makeConfig('full'), drawTransport)
    await assert.rejects(
      () =>
        drawService.updateNote({
          noteId: 'draw-1',
          expectedHash: drawHash,
          content: 'attempt overwrite',
        }),
      expectGuardrailCode('DRAWING_PROTECTED')
    )
    const drawRenamed = await drawService.updateNote({
      noteId: 'draw-1',
      expectedHash: drawHash,
      title: '手绘草图 v2',
    })
    assert.equal(drawRenamed.title, '手绘草图 v2')
  })

  it('Layer 1 & 5: enforces permission levels, dry-run batch organize, soft-trash only, and native todos', async () => {
    const transport = new InMemoryStorageTransport()
    const readOnly = new KoriNoteService(makeConfig('read-only'), transport)
    const safeWrite = new KoriNoteService(makeConfig('safe-write'), transport)
    const full = new KoriNoteService(makeConfig('full'), transport)

    await assert.rejects(
      () => readOnly.createNote({ title: 'nope' }),
      expectGuardrailCode('PERMISSION_DENIED')
    )
    await assert.rejects(
      () => readOnly.createTodo({ title: 'nope' }),
      expectGuardrailCode('PERMISSION_DENIED')
    )

    const folder = await safeWrite.createFolder({ name: '归档' })
    const n1 = await safeWrite.createNote({ title: '笔记A', content: '内容A' })
    const n2 = await safeWrite.createNote({ title: '笔记B', content: '内容B' })

    await assert.rejects(
      () => safeWrite.trashNote({ noteId: n1.note.id }),
      expectGuardrailCode('PERMISSION_DENIED')
    )

    const commitsBefore = transport.commitCount
    const preview = await safeWrite.batchOrganizeNotes({
      operations: [
        { noteId: n1.note.id, folderId: folder.folder.id, isPinned: true },
        { noteId: n2.note.id, folderId: folder.folder.id },
      ],
    })
    assert.equal(preview.dryRun, true)
    assert.equal(preview.affectedCount, 2)
    assert.equal(transport.commitCount, commitsBefore)

    const executed = await safeWrite.batchOrganizeNotes({
      operations: [
        { noteId: n1.note.id, folderId: folder.folder.id, isPinned: true },
        { noteId: n2.note.id, folderId: folder.folder.id },
      ],
      dryRun: false,
    })
    assert.equal(executed.dryRun, false)
    assert.equal(executed.affectedCount, 2)
    assert.equal(executed.backupPaths?.length, 2)
    assert.equal(transport.commitCount, commitsBefore + 1)

    const trashed = await full.trashNote({ noteId: n1.note.id })
    assert.equal(trashed.isDeleted, true)
    assert.equal(transport.files.has(`notes/${n1.note.id}.json`), true)

    const trashList = await readOnly.listNotes({ onlyDeleted: true })
    assert.equal(trashList.total, 1)

    const restored = await safeWrite.restoreNote({ noteId: n1.note.id })
    assert.equal(restored.isDeleted, false)

    const todo = await safeWrite.createTodo({
      title: '发布 MCP Server',
      note: '检查文档与单测',
      dueDate: '2026-12-20',
      isPinned: true,
      subtasks: ['跑单测', '写 README'],
    })
    assert.equal(todo.todo.totalSubtasks, 2)

    const toggledSub = await safeWrite.toggleTodo({
      todoId: todo.todo.id,
      subtaskIndex: 0,
    })
    assert.equal(toggledSub.todo.completedSubtasks, 1)

    const toggledParent = await safeWrite.toggleTodo({ todoId: todo.todo.id })
    assert.equal(toggledParent.todo.isCompleted, true)
    assert.ok(toggledParent.todo.completedAt)

    await assert.rejects(
      () => safeWrite.deleteTodo({ todoId: todo.todo.id }),
      expectGuardrailCode('PERMISSION_DENIED')
    )
    const deletedTodo = await full.deleteTodo({ todoId: todo.todo.id })
    assert.match(deletedTodo.backupPath, /^\.mcp_backups\/todos\//)

    const remainingTodos = await readOnly.listTodos()
    assert.equal(remainingTodos.total, 0)
  })

  it('supports excludeFromAll on folders with parent inheritance and optional filtering in listNotes', async () => {
    const transport = new InMemoryStorageTransport()
    const service = new KoriNoteService(makeConfig('safe-write'), transport)

    const aiRoot = await service.createFolder({ name: 'AI 产出', excludeFromAll: true })
    assert.equal(aiRoot.folder.excludeFromAll, true)

    const aiChild = await service.createFolder({ name: '论文摘要', parentId: aiRoot.folder.id })
    assert.equal(aiChild.folder.excludeFromAll, false)

    const normal = await service.createFolder({ name: '个人笔记' })
    const normalHiddenChild = await service.createFolder({
      name: 'AI 草稿',
      parentId: normal.folder.id,
      excludeFromAll: true,
    })

    await service.createNote({ title: 'AI 汇总', content: 'ai', folderId: aiRoot.folder.id })
    await service.createNote({ title: '子目录 AI', content: 'ai sub', folderId: aiChild.folder.id })
    await service.createNote({ title: '个人记录', content: 'mine', folderId: normal.folder.id })
    await service.createNote({ title: '草稿笔记', content: 'draft', folderId: normalHiddenChild.folder.id })
    await service.createNote({ title: '未分类笔记', content: 'uncat' })

    const folderTree = await service.listFolders()
    const aiNode = folderTree.tree.find((f) => f.id === aiRoot.folder.id)!
    assert.equal(aiNode.excludeFromAll, true)
    assert.equal(aiNode.effectiveExcludeFromAll, true)
    assert.equal(aiNode.children[0].excludeFromAll, false)
    assert.equal(aiNode.children[0].effectiveExcludeFromAll, true)

    // Default listNotes includes everything
    const allNotes = await service.listNotes()
    assert.equal(allNotes.total, 5)

    // excludeHiddenFolders filters out aiRoot, inherited aiChild, and normalHiddenChild
    const visibleNotes = await service.listNotes({ excludeHiddenFolders: true })
    assert.equal(visibleNotes.total, 2)
    assert.deepEqual(
      visibleNotes.notes.map((n) => n.title).sort(),
      ['个人记录', '未分类笔记']
    )

    // Explicit folderId still returns notes inside a hidden folder even if excludeHiddenFolders=true
    const aiFolderNotes = await service.listNotes({
      folderId: aiRoot.folder.id,
      excludeHiddenFolders: true,
    })
    assert.equal(aiFolderNotes.total, 2)

    // Unhiding parent via renameFolder updates both parent and inherited child visibility
    const unhidden = await service.renameFolder({ folderId: aiRoot.folder.id, excludeFromAll: false })
    assert.equal(unhidden.folder.excludeFromAll, false)
    const visibleAfterUnhide = await service.listNotes({ excludeHiddenFolders: true })
    assert.equal(visibleAfterUnhide.total, 4)
  })
})
