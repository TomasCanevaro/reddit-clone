import { AuthError, csrfPost } from '../auth/api.ts'

export type Community = { id: number; name: string; title: string; description: string; createdAt: string }
export type CommunityInput = { name: string; title: string; description: string }

function isCommunity(value: unknown): value is Community {
  return value !== null && typeof value === 'object' &&
    'id' in value && typeof value.id === 'number' &&
    'name' in value && typeof value.name === 'string' &&
    'title' in value && typeof value.title === 'string' &&
    'description' in value && typeof value.description === 'string' &&
    'createdAt' in value && typeof value.createdAt === 'string' && !Number.isNaN(Date.parse(value.createdAt))
}

export class CommunityError extends Error {
  status: number
  fields: Record<string, string>
  constructor(message: string, status: number, fields: Record<string, string> = {}) {
    super(message)
    this.name = 'CommunityError'
    this.status = status
    this.fields = fields
  }
}

export async function fetchCommunities(signal: AbortSignal): Promise<Community[]> {
  const response = await fetch('/api/communities', { signal, credentials: 'same-origin', cache: 'no-store' })
  if (!response.ok) throw new Error('Community directory unavailable')
  const data: unknown = await response.json()
  if (!Array.isArray(data) || !data.every(isCommunity)) throw new Error('Unexpected communities response')
  return data
}

export async function fetchCommunity(name: string, signal: AbortSignal): Promise<Community | null> {
  const response = await fetch(`/api/communities/${encodeURIComponent(name)}`, { signal, cache: 'no-store', credentials: 'same-origin' })
  if (response.status === 404) return null
  if (!response.ok) throw new Error('Community lookup unavailable')
  const data: unknown = await response.json()
  if (!isCommunity(data)) throw new Error('Unexpected community response')
  return data
}

export async function createCommunity(input: CommunityInput): Promise<Community> {
  let response: Response
  const uncertain = 'Couldn’t confirm creation. Check the community directory before trying again. Your draft is still here.'
  try {
    response = await csrfPost('/api/communities', {
      headers: { 'Content-Type': 'application/json' },
      // Only content fields belong in the request; the server chooses the creator.
      body: JSON.stringify({ name: input.name, title: input.title, description: input.description }),
    })
  } catch (error) {
    if (error instanceof AuthError) throw new CommunityError(error.message, error.status)
    throw new CommunityError(uncertain, 0)
  }
  if (!response.ok) {
    const fields: Record<string, string> = {}
    if (response.status === 400) {
      const problem: unknown = await response.json().catch(() => null)
      if (problem && typeof problem === 'object' && 'errors' in problem &&
        problem.errors && typeof problem.errors === 'object') {
        for (const key of ['name', 'title', 'description']) {
          const message = (problem.errors as Record<string, unknown>)[key]
          if (typeof message === 'string') fields[key] = message
        }
      }
    }
    if (response.status === 409) fields.name = 'That community name is already taken.'
    const messages: Record<number, string> = {
      400: 'Check the community fields and try again.',
      401: 'Log in again to create your community. Your draft is still here.',
      403: 'Your session changed. Please try again.',
      409: 'That community name is already taken.',
    }
    throw new CommunityError(messages[response.status] ?? uncertain, response.status, fields)
  }
  const data: unknown = await response.json().catch(() => null)
  if (!isCommunity(data)) throw new CommunityError(uncertain, 0)
  return data
}
