import { afterEach, mock, test } from 'node:test'
import assert from 'node:assert/strict'
import { createPost, fetchPost, fetchCommunityPosts, PostError } from '../src/posts/api.ts'

const post = { id: 61, title: 'Example', body: 'Full body', createdAt: '2026-01-03T10:00:00Z', author: null, community: null }
afterEach(() => mock.restoreAll())

test('fetches a post by its route ID and forwards the abort signal', async () => {
  const signal = new AbortController().signal
  const request = mock.method(globalThis, 'fetch', async () => Response.json(post))
  assert.deepEqual(await fetchPost('61', signal), post)
  assert.equal(request.mock.calls[0].arguments[0], '/api/posts/61')
  assert.equal(request.mock.calls[0].arguments[1].signal, signal)
})

test('handles an empty 404 response as a missing post', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 404 }))
  assert.equal(await fetchPost('0', new AbortController().signal), null)
})

test('keeps server failures distinct from missing posts', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 500 }))
  await assert.rejects(fetchPost('61', new AbortController().signal), /request failed/)
})

test('rejects malformed post data instead of rendering it', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json({ ...post, createdAt: 'invalid' }))
  await assert.rejects(fetchPost('61', new AbortController().signal), /Unexpected post response/)
})


test('fetches public author metadata for an authored post', async () => {
  const authored = { ...post, author: { id: 7, username: 'ExampleUser' } }
  mock.method(globalThis, 'fetch', async () => Response.json(authored))
  assert.deepEqual(await fetchPost('61', new AbortController().signal), authored)
})

test('rejects malformed author metadata', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json({ ...post, author: { id: 7, username: 42 } }))
  await assert.rejects(fetchPost('61', new AbortController().signal), /Unexpected post response/)
})

test('publishes JSON content with CSRF and cookies, without choosing an author', async () => {
  const authored = { ...post, author: { id: 7, username: 'ExampleUser' } }
  const request = mock.method(globalThis, 'fetch', async (path: string, options: RequestInit) => {
    assert.equal(options.credentials, 'same-origin')
    if (path === '/api/auth/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fresh-token' })
    assert.equal(path, '/api/posts')
    assert.equal(options.method, 'POST')
    assert.equal(new Headers(options.headers).get('X-CSRF-TOKEN'), 'fresh-token')
    assert.equal(new Headers(options.headers).get('Content-Type'), 'application/json')
    assert.deepEqual(JSON.parse(options.body as string), { title: 'Example', body: 'Full body', communityId: 7 })
    return Response.json(authored, { status: 201 })
  })
  assert.deepEqual(await createPost('Example', 'Full body', 7), authored)
  assert.equal(request.mock.calls.length, 2)
})

test('expired login returns a distinct post error without repeating the publication', async () => {
  const request = mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fresh-token' })
    : new Response(null, { status: 401 }))
  await assert.rejects(createPost('Example', '', 7), (error) => error instanceof PostError && error.status === 401)
  assert.equal(request.mock.calls.length, 2)
})

test('publication retains only title and body validation errors', async () => {
  mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fresh-token' })
    : Response.json({ errors: { title: 'Title is required.', body: 'Too long.', communityId: 'Choose a community.', authorId: 'Private detail' } }, { status: 400 }))
  await assert.rejects(createPost('', '', 7), (error) => {
    assert.ok(error instanceof PostError)
    assert.equal(error.status, 400)
    assert.deepEqual(error.fields, { title: 'Title is required.', body: 'Too long.', communityId: 'Choose a community.' })
    return true
  })
})

test('does not retry a publication after a network failure with an unknown outcome', async () => {
  const request = mock.method(globalThis, 'fetch', async (path: string) => {
    if (path === '/api/auth/csrf') return Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fresh-token' })
    throw new TypeError('Network disconnected')
  })
  await assert.rejects(createPost('Example', '', 7), /Check the feed before trying again/)
  assert.equal(request.mock.calls.length, 2)
})

test('does not retry a server error that could have occurred after publishing', async () => {
  const request = mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fresh-token' })
    : new Response(null, { status: 500 }))
  await assert.rejects(createPost('Example', '', 7), /Check the feed before trying again/)
  assert.equal(request.mock.calls.length, 2)
})

test('reports an uncertain outcome if the created-post response is malformed', async () => {
  mock.method(globalThis, 'fetch', async (path: string) => path === '/api/auth/csrf'
    ? Response.json({ headerName: 'X-CSRF-TOKEN', token: 'fresh-token' })
    : Response.json({ id: 61 }, { status: 201 }))
  await assert.rejects(createPost('Example', '', 7), /Check the feed before trying again/)
})


test('post responses include a community or null for older posts', async () => {
  const assigned = { ...post, community: { id: 7, name: 'learnjava' } }
  mock.method(globalThis, 'fetch', async () => Response.json(assigned))
  assert.deepEqual(await fetchPost('61', new AbortController().signal), assigned)
})

test('rejects malformed community metadata', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json({ ...post, community: { id: 7, name: 42 } }))
  await assert.rejects(fetchPost('61', new AbortController().signal), /Unexpected post response/)
})


test('fetches posts from the selected community endpoint', async () => {
  const signal = new AbortController().signal
  const assigned = { ...post, community: { id: 7, name: 'learnjava' } }
  const request = mock.method(globalThis, 'fetch', async () => Response.json([assigned]))
  assert.deepEqual(await fetchCommunityPosts('learnjava', signal), [assigned])
  assert.equal(request.mock.calls[0].arguments[0], '/api/communities/learnjava/posts')
  assert.equal(request.mock.calls[0].arguments[1].signal, signal)
})

test('an existing community can have a valid empty feed', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json([]))
  assert.deepEqual(await fetchCommunityPosts('learnjava', new AbortController().signal), [])
})

test('a missing community feed is distinct from an empty one', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 404 }))
  assert.equal(await fetchCommunityPosts('missing', new AbortController().signal), null)
})

test('community feed failures are not displayed as empty results', async () => {
  mock.method(globalThis, 'fetch', async () => new Response(null, { status: 503 }))
  await assert.rejects(fetchCommunityPosts('learnjava', new AbortController().signal), /unavailable/)
})

test('validates post data returned by a community feed', async () => {
  mock.method(globalThis, 'fetch', async () => Response.json([{ id: 1 }]))
  await assert.rejects(fetchCommunityPosts('learnjava', new AbortController().signal), /Unexpected community posts response/)
})
