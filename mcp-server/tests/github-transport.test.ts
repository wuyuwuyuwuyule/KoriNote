import assert from 'node:assert/strict'
import { createHash } from 'node:crypto'
import { describe, it } from 'node:test'
import type { GitHubConfig } from '../src/config.js'
import { GitHubStorageTransport } from '../src/transport/github-transport.js'
import { CloudStorageError } from '../src/transport/storage-transport.js'

interface MockRepoState {
  isEmpty: boolean
  isPrivate: boolean
  canPush: boolean
  headCommitSha: string
  commits: Map<string, { treeSha: string; message: string; parents: string[] }>
  trees: Map<string, Map<string, { sha: string; size: number }>>
  blobs: Map<string, Uint8Array>
  force422OnNextRefPatch: boolean
}

function makeMockGitHubFetch(state: MockRepoState): typeof fetch {
  let seq = 1
  const nextSha = (prefix: string) =>
    createHash('sha1').update(`${prefix}-${seq++}`).digest('hex')

  return async (input, init) => {
    const url = new URL(typeof input === 'string' ? input : input.toString())
    const method = (init?.method ?? 'GET').toUpperCase()
    const path = url.pathname

    const jsonResp = (data: unknown, status = 200) =>
      new Response(JSON.stringify(data), {
        status,
        headers: { 'Content-Type': 'application/json' },
      })

    if (path === '/repos/alice/KoriNote-Sync' && method === 'GET') {
      return jsonResp({
        private: state.isPrivate,
        default_branch: 'main',
        size: state.isEmpty ? 0 : 42,
        permissions: { push: state.canPush },
      })
    }

    if (path === '/repos/alice/KoriNote-Sync/git/ref/heads/main' && method === 'GET') {
      if (state.isEmpty) return jsonResp({ message: 'Git Repository is empty.' }, 409)
      return jsonResp({ object: { sha: state.headCommitSha } })
    }

    if (path.startsWith('/repos/alice/KoriNote-Sync/contents/') && method === 'PUT') {
      const repoPath = decodeURIComponent(path.replace('/repos/alice/KoriNote-Sync/contents/', ''))
      const body = JSON.parse(String(init?.body ?? '{}')) as { content: string; message: string }
      const bytes = Buffer.from(body.content, 'base64')
      const blobSha = nextSha('blob')
      state.blobs.set(blobSha, new Uint8Array(bytes))
      const treeSha = nextSha('tree')
      const treeMap = new Map([[repoPath, { sha: blobSha, size: bytes.length }]])
      state.trees.set(treeSha, treeMap)
      const commitSha = nextSha('commit')
      state.commits.set(commitSha, { treeSha, message: body.message, parents: [] })
      state.headCommitSha = commitSha
      state.isEmpty = false
      return jsonResp({
        content: { sha: blobSha, size: bytes.length },
        commit: { sha: commitSha, tree: { sha: treeSha } },
      })
    }

    const commitMatch = /^\/repos\/alice\/KoriNote-Sync\/git\/commits\/([^/]+)$/.exec(path)
    if (commitMatch && method === 'GET') {
      const commit = state.commits.get(commitMatch[1])
      if (!commit) return jsonResp({ message: 'Not Found' }, 404)
      return jsonResp({ sha: commitMatch[1], tree: { sha: commit.treeSha } })
    }

    const treeMatch = /^\/repos\/alice\/KoriNote-Sync\/git\/trees\/([^/]+)$/.exec(path)
    if (treeMatch && method === 'GET') {
      const tree = state.trees.get(treeMatch[1])
      if (!tree) return jsonResp({ message: 'Not Found' }, 404)
      return jsonResp({
        truncated: false,
        tree: Array.from(tree.entries()).map(([p, meta]) => ({
          path: p,
          type: 'blob',
          sha: meta.sha,
          size: meta.size,
        })),
      })
    }

    const blobMatch = /^\/repos\/alice\/KoriNote-Sync\/git\/blobs\/([^/]+)$/.exec(path)
    if (blobMatch && method === 'GET') {
      const bytes = state.blobs.get(blobMatch[1])
      if (!bytes) return jsonResp({ message: 'Not Found' }, 404)
      return new Response(Buffer.from(bytes), { status: 200 })
    }

    if (path === '/repos/alice/KoriNote-Sync/git/blobs' && method === 'POST') {
      const body = JSON.parse(String(init?.body ?? '{}')) as { content: string }
      const bytes = new Uint8Array(Buffer.from(body.content, 'base64'))
      const sha = nextSha('blob')
      state.blobs.set(sha, bytes)
      return jsonResp({ sha }, 201)
    }

    if (path === '/repos/alice/KoriNote-Sync/git/trees' && method === 'POST') {
      const body = JSON.parse(String(init?.body ?? '{}')) as {
        base_tree: string
        tree: Array<{ path: string; sha: string | null }>
      }
      const base = new Map(state.trees.get(body.base_tree) ?? [])
      for (const item of body.tree) {
        if (item.sha === null) {
          base.delete(item.path)
        } else {
          base.set(item.path, {
            sha: item.sha,
            size: state.blobs.get(item.sha)?.byteLength ?? 0,
          })
        }
      }
      const sha = nextSha('tree')
      state.trees.set(sha, base)
      return jsonResp({ sha }, 201)
    }

    if (path === '/repos/alice/KoriNote-Sync/git/commits' && method === 'POST') {
      const body = JSON.parse(String(init?.body ?? '{}')) as {
        message: string
        tree: string
        parents: string[]
      }
      const sha = nextSha('commit')
      state.commits.set(sha, {
        treeSha: body.tree,
        message: body.message,
        parents: body.parents,
      })
      return jsonResp({ sha }, 201)
    }

    if (path === '/repos/alice/KoriNote-Sync/git/refs/heads/main' && method === 'PATCH') {
      const body = JSON.parse(String(init?.body ?? '{}')) as { sha: string; force: boolean }
      assert.equal(body.force, false)
      if (state.force422OnNextRefPatch) {
        state.force422OnNextRefPatch = false
        return jsonResp({ message: 'Update is not a fast forward' }, 422)
      }
      state.headCommitSha = body.sha
      return jsonResp({ object: { sha: body.sha } })
    }

    if (path === '/repos/alice/KoriNote-Sync/commits' && method === 'GET') {
      return jsonResp(
        Array.from(state.commits.entries())
          .reverse()
          .map(([sha, c]) => ({
            sha,
            commit: {
              message: c.message,
              author: { name: 'KoriNote', date: '2026-12-19T00:00:00Z' },
            },
          }))
      )
    }

    return jsonResp({ message: `Unhandled mock route: ${method} ${path}` }, 404)
  }
}

describe('GitHubStorageTransport (Git Data API atomic commits)', () => {
  const config: GitHubConfig = {
    repository: 'alice/KoriNote-Sync',
    owner: 'alice',
    repoName: 'KoriNote-Sync',
    branch: 'main',
    remoteDir: 'KoriNote',
    token: 'github_pat_test',
    displayTarget: 'alice/KoriNote-Sync (main) · KoriNote',
  }

  it('auto-initializes empty repo and commits multiple files atomically', async () => {
    const state: MockRepoState = {
      isEmpty: true,
      isPrivate: true,
      canPush: true,
      headCommitSha: '',
      commits: new Map(),
      trees: new Map(),
      blobs: new Map(),
      force422OnNextRefPatch: false,
    }
    const transport = new GitHubStorageTransport(config, makeMockGitHubFetch(state))

    const connMsg = await transport.testConnection()
    assert.ok(connMsg.includes('empty GitHub repo'))

    assert.equal(await transport.getBytes('sync_index.json'), null)

    const commitRes = await transport.commitBatch({
      writes: [
        { relativePath: 'notes/n1.json', bytes: Buffer.from('{"note":{"id":"n1"}}') },
        { relativePath: 'sync_index.json', bytes: Buffer.from('{"revision":1}') },
      ],
      commitMessage: 'KoriNote MCP #1: create note',
    })
    assert.ok(commitRes.commitSha)
    assert.equal(state.isEmpty, false)

    const idxBytes = await transport.getBytes('sync_index.json')
    assert.equal(Buffer.from(idxBytes!).toString('utf8'), '{"revision":1}')

    const files = await transport.listFiles('notes')
    assert.deepEqual(files, ['notes/n1.json'])

    const commits = await transport.listRecentCommits(5)
    assert.equal(commits[0].message, 'KoriNote MCP #1: create note')
  })

  it('rejects non-fast-forward concurrent commit with CloudStorageError(isConflict=true)', async () => {
    const state: MockRepoState = {
      isEmpty: true,
      isPrivate: true,
      canPush: true,
      headCommitSha: '',
      commits: new Map(),
      trees: new Map(),
      blobs: new Map(),
      force422OnNextRefPatch: false,
    }
    const transport = new GitHubStorageTransport(config, makeMockGitHubFetch(state))

    const first = await transport.commitBatch({
      writes: [{ relativePath: 'sync_index.json', bytes: Buffer.from('{"revision":1}') }],
      commitMessage: 'init',
    })

    state.force422OnNextRefPatch = true
    await assert.rejects(
      () =>
        transport.commitBatch({
          writes: [{ relativePath: 'sync_index.json', bytes: Buffer.from('{"revision":2}') }],
          commitMessage: 'conflict write',
        }),
      (err: unknown) =>
        err instanceof CloudStorageError && err.isConflict && err.statusCode === 422
    )

    await assert.rejects(
      () =>
        transport.commitBatch({
          writes: [{ relativePath: 'sync_index.json', bytes: Buffer.from('{"revision":2}') }],
          commitMessage: 'stale ref write',
          expectedBaseRefSha: 'stale-sha-' + first.commitSha,
        }),
      (err: unknown) => err instanceof CloudStorageError && err.isConflict
    )
  })
})
