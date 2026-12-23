import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { describe, it } from 'node:test'
import { loadConfigFromEnv, normalizeGitHubRepository } from '../src/config.js'
import {
  buildFolderTree,
  canAssignParentFolder,
  computeExcludedFolderIds,
  FOLDER_COLOR_PRESETS,
  formatFolderPath,
  resolveFolderColorValue,
  sanitizeTwoLevelFolders,
} from '../src/protocol/folder-hierarchy.js'
import {
  computeFolderHash,
  computeNoteHash,
  computeTodoHash,
} from '../src/protocol/hash.js'
import { extractBackupMediaRelativePaths } from '../src/protocol/media.js'
import {
  decodeTodoSubTasks,
  DEFAULT_FOLDER_COLOR,
  encodeTodoSubTasks,
  type FolderEntity,
  type NoteEntity,
  type TodoEntity,
} from '../src/protocol/types.js'

function sha256(str: string): string {
  return createHash('sha256').update(Buffer.from(str, 'utf8')).digest('hex')
}

describe('KoriNote CloudSync protocol compatibility', () => {
  it('computes exact CloudSyncEngine.computeNoteHash SHA-256', () => {
    const note: NoteEntity = {
      id: 'note-1',
      title: '测试标题',
      content: '<p>Hello <strong>KoriNote</strong></p>',
      createdAt: '2026-12-15T01:00:00Z',
      updatedAt: '2026-12-15T02:00:00Z',
      isPinned: true,
      isDeleted: false,
      folderId: 'folder-1',
      noteType: 'RICH_TEXT',
      isTemplate: false,
    }
    const expected = sha256(
      [
        'note-1',
        '测试标题',
        '<p>Hello <strong>KoriNote</strong></p>',
        '2026-12-15T01:00:00Z',
        'true',
        'false',
        'folder-1',
        'RICH_TEXT',
        'false',
      ].join('\u0000')
    )
    assert.equal(computeNoteHash(note), expected)
    // Changing only updatedAt must NOT change the hash (exact Kotlin behavior)
    assert.equal(computeNoteHash({ ...note, updatedAt: '2026-12-19T10:00:00Z' }), expected)
  })

  it('computes exact CloudSyncEngine.computeFolderHash with backward-compatible parentId', () => {
    const topFolder: FolderEntity = {
      id: 'f-top',
      name: '工作',
      createdAt: '2026-12-10T00:00:00Z',
      colorValue: DEFAULT_FOLDER_COLOR,
      isStarred: false,
      sortOrder: 0,
      parentId: null,
    }
    const expectedTop = sha256(
      ['f-top', '工作', '2026-12-10T00:00:00Z', '16', 'false', '0'].join('\u0000')
    )
    assert.equal(computeFolderHash(topFolder), expectedTop)

    const subFolder: FolderEntity = {
      ...topFolder,
      id: 'f-sub',
      name: '周报',
      parentId: 'f-top',
    }
    const expectedSub = sha256(
      ['f-sub', '周报', '2026-12-10T00:00:00Z', '16', 'false', '0', 'f-top'].join('\u0000')
    )
    assert.equal(computeFolderHash(subFolder), expectedSub)

    // excludeFromAll=false keeps identical hash (zero full re-sync)
    assert.equal(computeFolderHash({ ...topFolder, excludeFromAll: false }), expectedTop)
    assert.equal(computeFolderHash({ ...subFolder, excludeFromAll: false }), expectedSub)

    // excludeFromAll=true appends canonical marker matching CloudSyncEngine.computeFolderHash()
    const excludedTop: FolderEntity = { ...topFolder, excludeFromAll: true }
    assert.equal(
      computeFolderHash(excludedTop),
      sha256(['f-top', '工作', '2026-12-10T00:00:00Z', '16', 'false', '0', 'excludeFromAll:true'].join('\u0000'))
    )
    const excludedSub: FolderEntity = { ...subFolder, excludeFromAll: true }
    assert.equal(
      computeFolderHash(excludedSub),
      sha256(['f-sub', '周报', '2026-12-10T00:00:00Z', '16', 'false', '0', 'f-top', 'excludeFromAll:true'].join('\u0000'))
    )
  })

  it('computes exact CloudSyncEngine.computeTodoHash', () => {
    const todo: TodoEntity = {
      id: 'todo-1',
      title: '取快递',
      note: '丰巢 3 号柜',
      isCompleted: false,
      isPinned: true,
      dueDate: '2026-12-20',
      subtasksJson: '[{"id":"s1","title":"带手机","isCompleted":false}]',
      sortOrder: 0,
      createdAt: '2026-12-15T01:00:00Z',
      updatedAt: '2026-12-15T02:00:00Z',
      completedAt: null,
    }
    const expected = sha256(
      [
        'todo-1',
        '取快递',
        '丰巢 3 号柜',
        'false',
        'true',
        '2026-12-20',
        '[{"id":"s1","title":"带手机","isCompleted":false}]',
        '0',
        '2026-12-15T01:00:00Z',
        '',
      ].join('\u0000')
    )
    assert.equal(computeTodoHash(todo), expected)
  })

  it('extracts media relative paths matching BackupData.kt', () => {
    const note: NoteEntity = {
      id: 'n-media',
      title: 'Media',
      content: [
        '<img src="https://appassets.androidplatform.net/files/n-media/photo%201.jpg" data-scale="100">',
        '<div data-file-attachment="true" data-src="/files/n-media/report.pdf" data-name="report.pdf"></div>',
        '<img src="/files/../../etc/passwd">',
        '![img](/files/n-media/inline.png)',
      ].join('\n'),
      createdAt: '2026-12-15T00:00:00Z',
      updatedAt: '2026-12-15T00:00:00Z',
      isPinned: false,
      isDeleted: false,
      folderId: null,
      noteType: 'RICH_TEXT',
      isTemplate: false,
    }
    assert.deepEqual(extractBackupMediaRelativePaths(note), [
      'n-media/photo 1.jpg',
      'n-media/report.pdf',
      'n-media/inline.png',
    ])

    const drawing: NoteEntity = { ...note, id: 'draw-1', content: '', noteType: 'Drawing' }
    assert.deepEqual(extractBackupMediaRelativePaths(drawing), ['draw-1/ink.png'])
  })

  it('enforces strict 2-level folder hierarchy rules', () => {
    const folders: FolderEntity[] = [
      { id: 'p1', name: '游戏', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 0, parentId: null },
      { id: 'c1', name: 'RPG', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 1, parentId: 'p1' },
      { id: 'p2', name: '学习', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 2, parentId: null },
    ]

    assert.equal(canAssignParentFolder('', 'p1', folders), true)
    assert.equal(canAssignParentFolder('', 'c1', folders), false)
    assert.equal(canAssignParentFolder('p1', 'p2', folders), false)
    assert.equal(canAssignParentFolder('p2', 'p1', folders), true)
    assert.equal(canAssignParentFolder('p2', 'p2', folders), false)

    assert.equal(formatFolderPath('c1', folders), '游戏 / RPG')
    assert.equal(formatFolderPath('p1', folders), '游戏')
    assert.equal(formatFolderPath(null, folders), '未分类')

    const broken: FolderEntity[] = [
      ...folders,
      { id: 'g1', name: '3级非法', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 3, parentId: 'c1' },
    ]
    const sanitized = sanitizeTwoLevelFolders(broken)
    assert.equal(sanitized.find((f) => f.id === 'g1')?.parentId, null)

    const tree = buildFolderTree(folders, new Map([['p1', 2], ['c1', 3], ['p2', 1]]))
    const gameNode = tree.find((t) => t.id === 'p1')!
    assert.equal(gameNode.directNoteCount, 2)
    assert.equal(gameNode.totalNoteCount, 5)
    assert.equal(gameNode.children.length, 1)

    const hiddenFolders: FolderEntity[] = [
      { id: 'ai', name: 'AI', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 0, parentId: null, excludeFromAll: true },
      { id: 'ai-sub', name: 'AI Logs', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 1, parentId: 'ai', excludeFromAll: false },
      { id: 'work', name: 'Work', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 2, parentId: null, excludeFromAll: false },
      { id: 'work-ai', name: 'AI Drafts', createdAt: '', colorValue: 16, isStarred: false, sortOrder: 3, parentId: 'work', excludeFromAll: true },
    ]
    const excluded = computeExcludedFolderIds(hiddenFolders)
    assert.deepEqual([...excluded].sort(), ['ai', 'ai-sub', 'work-ai'])
    const hiddenTree = buildFolderTree(hiddenFolders, new Map())
    const aiNode = hiddenTree.find((t) => t.id === 'ai')!
    assert.equal(aiNode.excludeFromAll, true)
    assert.equal(aiNode.effectiveExcludeFromAll, true)
    assert.equal(aiNode.children[0].excludeFromAll, false)
    assert.equal(aiNode.children[0].effectiveExcludeFromAll, true)
    const workNode = hiddenTree.find((t) => t.id === 'work')!
    assert.equal(workNode.effectiveExcludeFromAll, false)
    assert.equal(workNode.children[0].effectiveExcludeFromAll, true)
  })

  it('resolves folder colors and todo subtasks round-trip', () => {
    assert.equal(resolveFolderColorValue('blue'), FOLDER_COLOR_PRESETS.blue)
    assert.equal(resolveFolderColorValue('#D81B60'), FOLDER_COLOR_PRESETS.red)
    assert.equal(resolveFolderColorValue(undefined), DEFAULT_FOLDER_COLOR)

    const subs = [
      { id: 's1', title: '买牛奶', isCompleted: false },
      { id: 's2', title: '买鸡蛋', isCompleted: true },
    ]
    assert.deepEqual(decodeTodoSubTasks(encodeTodoSubTasks(subs)), subs)
    assert.deepEqual(decodeTodoSubTasks('bad-json'), [])
  })

  it('normalizes GitHub config matching CloudSyncModelsTest.kt', () => {
    assert.deepEqual(normalizeGitHubRepository('https://github.com/alice/kori-notes.git'), {
      repository: 'alice/kori-notes',
      owner: 'alice',
      repoName: 'kori-notes',
    })
    const cfg = loadConfigFromEnv({
      KORINOTE_PROVIDER: 'github',
      KORINOTE_GITHUB_REPO: 'github.com/bob/KoriNote-Sync/',
      KORINOTE_GITHUB_TOKEN: 'github_pat_123',
      KORINOTE_GITHUB_REMOTE_DIR: '',
    })
    assert.equal(cfg.github?.repository, 'bob/KoriNote-Sync')
    assert.equal(cfg.github?.remoteDir, '')
    assert.equal(cfg.permissionLevel, 'safe-write')
  })
})
