import { McpServer } from '@modelcontextprotocol/sdk/server/mcp.js'
import { z } from 'zod'
import { GuardrailError, type KoriNoteService } from '../store/korinote-service.js'
import { CloudStorageError } from '../transport/storage-transport.js'

const NOTE_TYPE_ENUM = z.enum([
  'RICH_TEXT',
  'MARKDOWN',
  'PLAIN_TEXT',
  'TODO',
  'Drawing',
])

const CONTENT_FORMAT_ENUM = z.enum(['markdown', 'html', 'plain'])

const SUBTASK_INPUT_SCHEMA = z.union([
  z.string().min(1),
  z.object({
    id: z.string().optional(),
    title: z.string().min(1),
    isCompleted: z.boolean().optional(),
  }),
])

function formatSuccess(data: unknown) {
  return {
    content: [
      {
        type: 'text' as const,
        text: JSON.stringify(data, null, 2),
      },
    ],
  }
}

function formatError(err: unknown) {
  if (err instanceof GuardrailError) {
    return {
      isError: true as const,
      content: [
        {
          type: 'text' as const,
          text: JSON.stringify(
            {
              error: err.code,
              message: err.message,
              ...(err.details ? { details: err.details } : {}),
            },
            null,
            2
          ),
        },
      ],
    }
  }
  if (err instanceof CloudStorageError) {
    return {
      isError: true as const,
      content: [
        {
          type: 'text' as const,
          text: JSON.stringify(
            {
              error: err.isConflict
                ? 'REMOTE_CONFLICT'
                : err.isRateLimited
                  ? 'RATE_LIMITED'
                  : 'CLOUD_STORAGE_ERROR',
              statusCode: err.statusCode,
              retryAfterSeconds: err.retryAfterSeconds,
              message: err.message,
            },
            null,
            2
          ),
        },
      ],
    }
  }
  const message = err instanceof Error ? err.message : String(err)
  return {
    isError: true as const,
    content: [
      {
        type: 'text' as const,
        text: JSON.stringify({ error: 'INTERNAL_ERROR', message }, null, 2),
      },
    ],
  }
}

async function runTool<T>(fn: () => Promise<T>) {
  try {
    const result = await fn()
    return formatSuccess(result)
  } catch (err) {
    return formatError(err)
  }
}

export function createKoriNoteMcpServer(service: KoriNoteService): McpServer {
  const server = new McpServer({
    name: 'korinote-mcp-server',
    version: '1.0.0',
  })

  // =========================================================================
  // NOTES (9 tools)
  // =========================================================================

  server.tool(
    'list_notes',
    'List KoriNote notes with lightweight previews, folder paths, media counts, and SHA-256 hashes. Supports filtering by folder (including subfolders), pinned, trash, noteType, and sorting.',
    {
      folderId: z
        .string()
        .nullable()
        .optional()
        .describe('Filter by folder ID. Pass "__uncategorized__" for notes without a folder.'),
      includeSubfolders: z
        .boolean()
        .optional()
        .describe('When filtering by a parent folderId, also include notes in its subfolders (default: true).'),
      excludeHiddenFolders: z
        .boolean()
        .optional()
        .describe('When listing all notes (without folderId), skip notes in folders marked excludeFromAll or under an excluded parent (default: false).'),
      includeDeleted: z
        .boolean()
        .optional()
        .describe('Include notes in Trash (default: false).'),
      onlyDeleted: z
        .boolean()
        .optional()
        .describe('Only list notes currently in Trash (default: false).'),
      includeTemplates: z
        .boolean()
        .optional()
        .describe('Include template notes (default: false).'),
      onlyPinned: z
        .boolean()
        .optional()
        .describe('Only list pinned notes (default: false).'),
      noteType: NOTE_TYPE_ENUM.optional().describe('Filter by note type.'),
      sortBy: z
        .enum(['updatedAt', 'createdAt', 'title'])
        .optional()
        .describe('Sort field (pinned notes always appear first; default: updatedAt).'),
      limit: z.number().int().min(1).max(200).optional().describe('Max notes to return (default: 50).'),
      offset: z.number().int().min(0).optional().describe('Pagination offset (default: 0).'),
    },
    async (args) => runTool(() => service.listNotes(args))
  )

  server.tool(
    'search_notes',
    'Search KoriNote notes by keyword(s) across title and plain text content, returning ranked matches with contextual snippets and SHA-256 hashes.',
    {
      query: z.string().min(1).describe('Search keyword(s); multiple space-separated words must all match.'),
      folderId: z.string().optional().describe('Restrict search to a specific folder ID.'),
      includeSubfolders: z
        .boolean()
        .optional()
        .describe('Include subfolders when folderId is set (default: true).'),
      includeDeleted: z.boolean().optional().describe('Also search Trash (default: false).'),
      limit: z.number().int().min(1).max(100).optional().describe('Max hits to return (default: 20).'),
    },
    async (args) => runTool(() => service.searchNotes(args))
  )

  server.tool(
    'read_note',
    'Read a single KoriNote note in full. Converts RICH_TEXT TipTap HTML to clean Markdown while protecting embedded images and attachments with [[kori-image:N]] / [[kori-attachment:N]] placeholders. Always call this before update_note to obtain the current hash and preserve media placeholders.',
    {
      noteId: z.string().min(1).describe('UUID of the note to read.'),
      includeRawHtml: z
        .boolean()
        .optional()
        .describe('Include raw TipTap HTML for debugging/inspection (default: false).'),
    },
    async (args) => runTool(() => service.readNote(args))
  )

  server.tool(
    'create_note',
    'Create a new KoriNote note and sync it to the cloud. Defaults to RICH_TEXT and converts Markdown into KoriNote TipTap-compatible HTML.',
    {
      title: z.string().describe('Note title.'),
      content: z
        .string()
        .optional()
        .describe('Note body (Markdown by default, or html/plain based on contentFormat).'),
      contentFormat: CONTENT_FORMAT_ENUM.optional().describe(
        'Input format for RICH_TEXT notes: markdown (default), html, or plain.'
      ),
      noteType: z
        .enum(['RICH_TEXT', 'MARKDOWN', 'PLAIN_TEXT', 'TODO'])
        .optional()
        .describe('Note type (default: RICH_TEXT).'),
      folderId: z.string().nullable().optional().describe('Optional folder ID.'),
      isPinned: z.boolean().optional().describe('Pin note to top (default: false).'),
    },
    async (args) => runTool(() => service.createNote(args))
  )

  server.tool(
    'append_note',
    'Safely append Markdown/text to the end of an existing note without touching earlier content or embedded media. Automatically saves a pre-edit snapshot to .mcp_backups/.',
    {
      noteId: z.string().min(1).describe('UUID of the target note.'),
      content: z.string().min(1).describe('Content to append.'),
      contentFormat: CONTENT_FORMAT_ENUM.optional().describe(
        'Format of appended content for RICH_TEXT notes: markdown (default), html, or plain.'
      ),
      expectedHash: z
        .string()
        .optional()
        .describe('Optional SHA-256 hash from read_note for optimistic concurrency check.'),
      separator: z
        .string()
        .optional()
        .describe('Separator for non-RICH_TEXT notes (default: "\\n\\n").'),
    },
    async (args) => runTool(() => service.appendNote(args))
  )

  server.tool(
    'update_note',
    'Update an existing note (title, content, folderId, or isPinned). Protected by 5 safety layers: requires expectedHash from read_note, restores [[kori-image:N]]/[[kori-attachment:N]] placeholders, saves automatic pre-edit backup in .mcp_backups/, and blocks edits that shrink text >30% or drop media unless confirmDestructive=true (in full permission mode).',
    {
      noteId: z.string().min(1).describe('UUID of the note to update.'),
      expectedHash: z
        .string()
        .min(1)
        .describe('Required SHA-256 hash from read_note to prevent overwriting concurrent phone edits.'),
      title: z.string().optional().describe('New title (omit to keep current).'),
      content: z
        .string()
        .optional()
        .describe('New full content (preserve all [[kori-image:N]] / [[kori-attachment:N]] placeholders!).'),
      contentFormat: CONTENT_FORMAT_ENUM.optional().describe(
        'Format of content for RICH_TEXT notes: markdown (default), html, or plain.'
      ),
      folderId: z
        .string()
        .nullable()
        .optional()
        .describe('New folder ID, or null/"" to move to uncategorized.'),
      isPinned: z.boolean().optional().describe('Set pinned state.'),
      confirmDestructive: z
        .boolean()
        .optional()
        .describe('Explicitly confirm an intentional >30% shrink or media removal (requires permission level "full").'),
    },
    async (args) => runTool(() => service.updateNote(args))
  )

  server.tool(
    'batch_organize_notes',
    'Organize multiple notes at once (move folders, pin/unpin, or move to trash). Runs in dryRun=true preview mode by default so you can verify all changes before calling again with dryRun=false.',
    {
      operations: z
        .array(
          z.object({
            noteId: z.string().min(1),
            folderId: z.string().nullable().optional(),
            isPinned: z.boolean().optional(),
            trash: z.boolean().optional(),
            expectedHash: z.string().optional(),
          })
        )
        .min(1)
        .max(100)
        .describe('List of per-note organize operations.'),
      dryRun: z
        .boolean()
        .optional()
        .describe('Preview changes without writing (default: true). Set false only after confirmation.'),
    },
    async (args) => runTool(() => service.batchOrganizeNotes(args))
  )

  server.tool(
    'trash_note',
    'Move a note to KoriNote Trash (soft delete only; permanent deletion is disabled). Automatically saves a backup snapshot in .mcp_backups/. Requires permission level "full".',
    {
      noteId: z.string().min(1).describe('UUID of the note to move to Trash.'),
      expectedHash: z.string().optional().describe('Optional SHA-256 hash for optimistic concurrency check.'),
    },
    async (args) => runTool(() => service.trashNote(args))
  )

  server.tool(
    'restore_note',
    'Restore a note from KoriNote Trash back to active notes.',
    {
      noteId: z.string().min(1).describe('UUID of the trashed note to restore.'),
      folderId: z
        .string()
        .nullable()
        .optional()
        .describe('Optional folder ID to move the restored note into.'),
    },
    async (args) => runTool(() => service.restoreNote(args))
  )

  // =========================================================================
  // FOLDERS (3 tools — strict 2-level hierarchy)
  // =========================================================================

  server.tool(
    'list_folders',
    'List all KoriNote folders as a strict 2-level hierarchy tree with direct and total active note counts.',
    {},
    async () => runTool(() => service.listFolders())
  )

  server.tool(
    'create_folder',
    'Create a top-level folder or a second-level subfolder (strictly enforces KoriNote max 2-level folder limit).',
    {
      name: z.string().min(1).describe('Folder name.'),
      parentId: z
        .string()
        .nullable()
        .optional()
        .describe('Optional top-level parent folder ID to create a subfolder.'),
      color: z
        .union([z.string(), z.number()])
        .optional()
        .describe('Preset name (default, red, orange, yellow, green, cyan, blue, purple), #RRGGBB hex, or integer colorValue.'),
      isStarred: z.boolean().optional().describe('Pin/star folder (default: false).'),
      excludeFromAll: z
        .boolean()
        .optional()
        .describe('Hide notes in this folder (and its subfolders) from the KoriNote "All" view and widget (default: false).'),
      sortOrder: z.number().int().optional().describe('Optional custom sort order.'),
    },
    async (args) => runTool(() => service.createFolder(args))
  )

  server.tool(
    'rename_folder',
    'Rename a folder or update its parent folder (within 2-level limit), color, star state, excludeFromAll flag, or sort order.',
    {
      folderId: z.string().min(1).describe('UUID of the folder to update.'),
      name: z.string().min(1).optional().describe('New folder name.'),
      parentId: z
        .string()
        .nullable()
        .optional()
        .describe('New top-level parent folder ID, or null to promote to top-level.'),
      color: z
        .union([z.string(), z.number()])
        .optional()
        .describe('Preset name, #RRGGBB hex, or integer colorValue.'),
      isStarred: z.boolean().optional().describe('Pin/star folder.'),
      excludeFromAll: z
        .boolean()
        .optional()
        .describe('Hide notes in this folder (and its subfolders) from the KoriNote "All" view and widget.'),
      sortOrder: z.number().int().optional().describe('Custom sort order.'),
    },
    async (args) => runTool(() => service.renameFolder(args))
  )

  // =========================================================================
  // NATIVE TO-DO (5 tools)
  // =========================================================================

  server.tool(
    'list_todos',
    'List KoriNote native To-Do items with decoded subtasks, due date urgency (overdue/today/upcoming), and SHA-256 hashes.',
    {
      status: z.enum(['all', 'active', 'completed']).optional().describe('Filter by completion state (default: all).'),
      dueFilter: z
        .enum(['all', 'overdue', 'today', 'upcoming', 'no_due_date'])
        .optional()
        .describe('Filter by due date urgency (default: all).'),
      onlyPinned: z.boolean().optional().describe('Only return pinned todos (default: false).'),
    },
    async (args) => runTool(() => service.listTodos(args))
  )

  server.tool(
    'create_todo',
    'Create a new KoriNote native To-Do item with optional note, dueDate (YYYY-MM-DD), pin state, and subtasks.',
    {
      title: z.string().min(1).describe('Todo title.'),
      note: z.string().optional().describe('Optional detail note/memo.'),
      dueDate: z.string().nullable().optional().describe('Optional due date in YYYY-MM-DD format.'),
      isPinned: z.boolean().optional().describe('Pin todo to top (default: false).'),
      subtasks: z
        .array(SUBTASK_INPUT_SCHEMA)
        .optional()
        .describe('Optional subtasks (list of strings or { title, isCompleted }).'),
    },
    async (args) => runTool(() => service.createTodo(args))
  )

  server.tool(
    'update_todo',
    'Update an existing KoriNote native To-Do item (title, note, dueDate, isPinned, isCompleted, or subtasks).',
    {
      todoId: z.string().min(1).describe('UUID of the todo item.'),
      expectedHash: z.string().optional().describe('Optional SHA-256 hash for optimistic concurrency check.'),
      title: z.string().min(1).optional().describe('New title.'),
      note: z.string().optional().describe('New detail note.'),
      dueDate: z.string().nullable().optional().describe('New due date (YYYY-MM-DD) or null to clear.'),
      isPinned: z.boolean().optional().describe('Set pinned state.'),
      isCompleted: z.boolean().optional().describe('Set completion state.'),
      subtasks: z.array(SUBTASK_INPUT_SCHEMA).optional().describe('Replace subtasks array.'),
    },
    async (args) => runTool(() => service.updateTodo(args))
  )

  server.tool(
    'toggle_todo',
    'Quickly toggle completion of a KoriNote To-Do item or one of its subtasks (by subtaskId or 0-based subtaskIndex).',
    {
      todoId: z.string().min(1).describe('UUID of the todo item.'),
      subtaskId: z.string().optional().describe('Optional subtask UUID to toggle instead of the parent todo.'),
      subtaskIndex: z
        .number()
        .int()
        .min(0)
        .optional()
        .describe('Optional 0-based subtask index to toggle instead of the parent todo.'),
      isCompleted: z.boolean().optional().describe('Explicit target state (omit to flip current state).'),
      expectedHash: z.string().optional().describe('Optional SHA-256 hash for optimistic concurrency check.'),
    },
    async (args) => runTool(() => service.toggleTodo(args))
  )

  server.tool(
    'delete_todo',
    'Delete a KoriNote native To-Do item using KoriNote tombstone sync protocol (saves a pre-delete backup in .mcp_backups/todos/). Requires permission level "full".',
    {
      todoId: z.string().min(1).describe('UUID of the todo item to delete.'),
      expectedHash: z.string().optional().describe('Optional SHA-256 hash for optimistic concurrency check.'),
    },
    async (args) => runTool(() => service.deleteTodo(args))
  )

  // =========================================================================
  // BACKUPS & STATUS (3 tools)
  // =========================================================================

  server.tool(
    'list_note_backups',
    'List automatic pre-edit snapshots saved under .mcp_backups/ (filterable by noteId) plus recent GitHub commit history when using GitHub backend.',
    {
      noteId: z.string().optional().describe('Optional note UUID to filter backups.'),
      includeRecentCommits: z
        .boolean()
        .optional()
        .describe('Include recent GitHub commits if available (default: true).'),
      limit: z.number().int().min(1).max(100).optional().describe('Max backups to list (default: 20).'),
    },
    async (args) => runTool(() => service.listNoteBackups(args))
  )

  server.tool(
    'restore_note_backup',
    'Restore a note from a snapshot in .mcp_backups/. Automatically snapshots the current state before restoring so even restore is reversible.',
    {
      backupPath: z
        .string()
        .min(1)
        .describe('Relative backup path returned by list_note_backups (e.g. ".mcp_backups/<noteId>/<timestamp>_<hash>.json").'),
      expectedCurrentHash: z
        .string()
        .optional()
        .describe('Optional current note SHA-256 hash check before restoring.'),
    },
    async (args) => runTool(() => service.restoreNoteBackup(args))
  )

  server.tool(
    'get_sync_status',
    'Check KoriNote cloud sync status, backend connectivity, permission level, guardrail settings, sync_index.json revision, entity counts, and local incremental cache stats.',
    {
      checkConnection: z
        .boolean()
        .optional()
        .describe('Run live backend connectivity check (default: true).'),
    },
    async (args) => runTool(() => service.getSyncStatus(args))
  )

  return server
}
