import { AuthError, csrfPost } from '../auth/api.ts'

export type Post = {
  id: number
  title: string
  body: string
  createdAt: string
  author: { id: number; username: string } | null
  community: { id: number; name: string } | null
}

function isPost(value: unknown): value is Post {
  if (typeof value !== 'object' || value === null) return false
  return 'id' in value && typeof value.id === 'number' &&
    'title' in value && typeof value.title === 'string' &&
    'body' in value && typeof value.body === 'string' &&
    'createdAt' in value && typeof value.createdAt === 'string' &&
    !Number.isNaN(Date.parse(value.createdAt)) &&
    'author' in value && (value.author === null ||
      (typeof value.author === 'object' && value.author !== null &&
        'id' in value.author && typeof value.author.id === 'number' &&
        'username' in value.author && typeof value.author.username === 'string')) &&
    'community' in value && (value.community === null ||
      (typeof value.community === 'object' && value.community !== null &&
        'id' in value.community && typeof value.community.id === 'number' &&
        'name' in value.community && typeof value.community.name === 'string'))
}

export async function fetchPosts(signal: AbortSignal): Promise<Post[]> {
  const response = await fetch('/api/posts', { signal, cache: 'no-store' })
  if (!response.ok) throw new Error('Posts request failed')
  const data: unknown = await response.json()
  if (!Array.isArray(data) || !data.every(isPost)) {
    throw new Error('Unexpected posts response')
  }
  return data
}

export async function fetchCommunityPosts(name: string, signal: AbortSignal): Promise<Post[] | null> {
  const response = await fetch(`/api/communities/${encodeURIComponent(name)}/posts`, { signal, cache: 'no-store' })
  if (response.status === 404) return null
  if (!response.ok) throw new Error('Community posts unavailable')
  const data: unknown = await response.json()
  if (!Array.isArray(data) || !data.every(isPost)) throw new Error('Unexpected community posts response')
  return data
}

export async function fetchPost(id: string, signal: AbortSignal): Promise<Post | null> {
  const response = await fetch(`/api/posts/${encodeURIComponent(id)}`, { signal, cache: 'no-store' })
  if (response.status === 404) return null
  if (!response.ok) throw new Error('Post request failed')
  const data: unknown = await response.json()
  if (!isPost(data)) throw new Error('Unexpected post response')
  return data
}


export class PostError extends Error {
  status: number
  fields: Record<string, string>

  constructor(message: string, status: number, fields: Record<string, string> = {}) {
    super(message)
    this.name = 'PostError'
    this.status = status
    this.fields = fields
  }
}

export async function createPost(title: string, body: string, communityId: number): Promise<Post> {
  let response: Response
  try {
    response = await csrfPost('/api/posts', {
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ title, body, communityId }),
    })
  } catch (error) {
    if (error instanceof AuthError) throw new PostError(error.message, error.status)
    throw new PostError('Couldn’t confirm publication. Check the feed before trying again. Your draft is still here.', 0)
  }
  if (!response.ok) {
    const fields: Record<string, string> = {}
    if (response.status === 400) {
      const problem: unknown = await response.json().catch(() => null)
      if (problem && typeof problem === 'object' && 'errors' in problem &&
        problem.errors && typeof problem.errors === 'object') {
        for (const field of ['title', 'body', 'communityId']) {
          const message = (problem.errors as Record<string, unknown>)[field]
          if (typeof message === 'string') fields[field] = message
        }
      }
    }
    const messages: Record<number, string> = {
      400: 'Check the post fields and try again.',
      401: 'Your session has expired. Log in again to publish your draft.',
      403: 'Your session changed. Please try again.',
    }
    throw new PostError(messages[response.status] ??
      'Couldn’t confirm publication. Check the feed before trying again. Your draft is still here.', response.status, fields)
  }
  const post: unknown = await response.json().catch(() => null)
  if (!isPost(post)) {
    throw new PostError('Couldn’t confirm publication. Check the feed before trying again. Your draft is still here.', 0)
  }
  return post
}
