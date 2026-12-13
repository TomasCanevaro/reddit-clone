import type { CommunityInput } from './api.ts'
export const COMMUNITY_DRAFT_KEY = 'reddit-clone-community-draft'
type DraftStorage = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>

export function loadCommunityDraft(storage?: DraftStorage): CommunityInput {
  try {
    const value: unknown = JSON.parse((storage ?? globalThis.sessionStorage).getItem(COMMUNITY_DRAFT_KEY) ?? 'null')
    if (value && typeof value === 'object' &&
      'name' in value && typeof value.name === 'string' && value.name.length <= 21 &&
      'title' in value && typeof value.title === 'string' && value.title.length <= 100 &&
      'description' in value && typeof value.description === 'string' && value.description.length <= 500) {
      return { name: value.name, title: value.title, description: value.description }
    }
  } catch { /* Storage is optional. */ }
  return { name: '', title: '', description: '' }
}

export function saveCommunityDraft(draft: CommunityInput, storage?: DraftStorage): boolean {
  try {
    (storage ?? globalThis.sessionStorage).setItem(COMMUNITY_DRAFT_KEY, JSON.stringify(draft))
    return true
  } catch { return false }
}

export function clearCommunityDraft(expected: CommunityInput, storage?: DraftStorage): boolean {
  try {
    const target = storage ?? globalThis.sessionStorage
    const current = loadCommunityDraft(target)
    if (current.name !== expected.name || current.title !== expected.title || current.description !== expected.description) return false
    target.removeItem(COMMUNITY_DRAFT_KEY)
    return true
  } catch { return false }
}
