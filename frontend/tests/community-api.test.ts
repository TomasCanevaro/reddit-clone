import { afterEach, mock, test } from 'node:test'
import assert from 'node:assert/strict'
import { CommunityError, createCommunity, fetchCommunities, fetchCommunity } from '../src/communities/api.ts'
import { clearCommunityDraft, COMMUNITY_DRAFT_KEY, loadCommunityDraft, saveCommunityDraft } from '../src/communities/draft.ts'
import { DRAFT_KEY } from '../src/posts/draft.ts'

const community = { id: 4, name: 'learnjava', title: 'Learning Java', description: 'Ask questions.', createdAt: '2026-12-13T10:00:00Z' }
const input = { name: 'LearnJava', title: 'Learning Java', description: 'Ask questions.' }
const csrf = { headerName: 'X-CSRF-TOKEN', token: 'test-token' }
afterEach(() => mock.restoreAll())

test('directory validates and returns community metadata with cancellation support', async () => {
  const signal = new AbortController().signal
  const request = mock.method(globalThis, 'fetch', async () => Response.json([community]))
  assert.deepEqual(await fetchCommunities(signal), [community])
  assert.equal(request.mock.calls[0].arguments[0], '/api/communities')
  assert.equal(request.mock.calls[0].arguments[1].signal, signal)
})

test('an empty community directory is valid', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json([]))
  assert.deepEqual(await fetchCommunities(new AbortController().signal), [])
})

test('rejects invalid directory data', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json([{ ...community, title: 123 }]))
  await assert.rejects(fetchCommunities(new AbortController().signal), /Unexpected communities response/)
})

test('directory errors are not displayed as an empty list', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 503 }))
  await assert.rejects(fetchCommunities(new AbortController().signal), /unavailable/)
})

test('creates with JSON, cookies and CSRF, never a client-selected creator', async () => {
  mock.method(globalThis, 'fetch', async (path: string, options: RequestInit) => {
    assert.equal(options.credentials, 'same-origin')
    if (path === '/api/auth/csrf') return Response.json(csrf)
    assert.equal(path, '/api/communities')
    assert.equal(options.method, 'POST')
    assert.equal(new Headers(options.headers).get('X-CSRF-TOKEN'), csrf.token)
    assert.deepEqual(JSON.parse(options.body as string), input)
    return Response.json(community, { status: 201 })
  })
  assert.deepEqual(await createCommunity({ ...input, createdBy: 999 } as typeof input), community)
})

test('duplicate names produce an inline name error', async () => {
  mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json(csrf) : new Response(null, { status: 409 }))
  await assert.rejects(createCommunity(input), (error) => {
    assert.ok(error instanceof CommunityError)
    assert.equal(error.status, 409)
    assert.equal(error.fields.name, 'That community name is already taken.')
    return true
  })
})

test('keeps only recognized server field errors', async () => {
  mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json(csrf) : Response.json({ errors: { name: 'Invalid name', title: 'Required', internal: 'Private' } }, { status: 400 }))
  await assert.rejects(createCommunity(input), (error) => {
    assert.ok(error instanceof CommunityError)
    assert.deepEqual(error.fields, { name: 'Invalid name', title: 'Required' })
    return true
  })
})

test('identifies expired login without resubmitting', async () => {
  const request = mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json(csrf) : new Response(null, { status: 401 }))
  await assert.rejects(createCommunity(input), (error) => error instanceof CommunityError && error.status === 401)
  assert.equal(request.mock.calls.length, 2)
})

test('does not automatically repeat an uncertain creation request', async () => {
  const request = mock.method(globalThis, 'fetch', async (path: string) => {
    if (path === '/api/auth/csrf') return Response.json(csrf)
    throw new TypeError('Network interrupted')
  })
  await assert.rejects(createCommunity(input), /Check the community directory/)
  assert.equal(request.mock.calls.length, 2)
})

function storage() {
  const data = new Map<string, string>()
  return { getItem: (key: string) => data.get(key) ?? null,
    setItem: (key: string, value: string) => { data.set(key, value) },
    removeItem: (key: string) => { data.delete(key) } }
}

test('community drafts survive login navigation without overwriting post drafts', () => {
  const target = storage()
  target.setItem(DRAFT_KEY, 'post draft')
  assert.notEqual(COMMUNITY_DRAFT_KEY, DRAFT_KEY)
  assert.equal(saveCommunityDraft(input, target), true)
  assert.deepEqual(loadCommunityDraft(target), input)
  assert.equal(clearCommunityDraft(input, target), true)
  assert.equal(target.getItem(DRAFT_KEY), 'post draft')
  assert.deepEqual(loadCommunityDraft(target), { name: '', title: '', description: '' })
})

test('an older request cannot clear a newer community draft', () => {
  const target = storage()
  const newer = { ...input, name: 'learnreact' }
  saveCommunityDraft(newer, target)
  assert.equal(clearCommunityDraft(input, target), false)
  assert.deepEqual(loadCommunityDraft(target), newer)
})

test('corrupt community storage falls back to an empty form', () => {
  const target = storage()
  target.setItem(COMMUNITY_DRAFT_KEY, '{')
  assert.deepEqual(loadCommunityDraft(target), { name: '', title: '', description: '' })
})


test('exact community lookup works independently of the first directory page', async () => {
  const request = mock.method(globalThis, 'fetch', async () => Response.json(community))
  assert.deepEqual(await fetchCommunity('LearnJava', new AbortController().signal), community)
  assert.equal(request.mock.calls.length, 1)
  assert.equal(request.mock.calls[0].arguments[0], '/api/communities/LearnJava')
})

test('community lookup distinguishes missing communities from outages', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 404 }))
  assert.equal(await fetchCommunity('missing', new AbortController().signal), null)
  mock.restoreAll()
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 503 }))
  await assert.rejects(fetchCommunity('learnjava', new AbortController().signal), /lookup unavailable/)
})
