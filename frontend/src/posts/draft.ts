export type PostDraft = { title: string; body: string; communityName: string }
export const DRAFT_KEY = 'reddit-clone-post-draft'
type DraftStorage = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>

export function loadDraft(storage?: DraftStorage): PostDraft {
  try {
    const value: unknown = JSON.parse((storage ?? globalThis.sessionStorage).getItem(DRAFT_KEY) ?? 'null')
    if (value && typeof value === 'object' &&
      'title' in value && typeof value.title === 'string' && value.title.length <= 300 &&
      'body' in value && typeof value.body === 'string' && value.body.length <= 40_000) {
      return { title: value.title, body: value.body,
        communityName: 'communityName' in value && typeof value.communityName === 'string' && value.communityName.length <= 21 ? value.communityName : '' }
    }
  } catch {
    // A draft is optional; blocked storage must not prevent writing a post.
  }
  return { title: '', body: '', communityName: '' }
}

export function saveDraft(draft: PostDraft, storage?: DraftStorage): boolean {
  try {
    (storage ?? globalThis.sessionStorage).setItem(DRAFT_KEY, JSON.stringify(draft))
    return true
  } catch {
    return false
  }
}

export function clearDraft(expected?: PostDraft, storage?: DraftStorage): boolean {
  try {
    const target = storage ?? globalThis.sessionStorage
    if (expected) {
      const current = loadDraft(target)
      // A completed request must not erase a different draft started meanwhile.
      if (current.title !== expected.title || current.body !== expected.body || current.communityName !== expected.communityName) return false
    }
    target.removeItem(DRAFT_KEY)
    return true
  } catch {
    return false
  }
}


export function preselectCommunity(draft: PostDraft, requestedName: string | null): PostDraft {
  if (!requestedName || !/^[A-Za-z0-9_]{3,21}$/.test(requestedName)) return draft
  return { ...draft, communityName: requestedName.toLowerCase() }
}
