import { test } from 'node:test'
import assert from 'node:assert/strict'
import { clearDraft, DRAFT_KEY, loadDraft, saveDraft } from '../src/posts/draft.ts'

function memoryStorage() {
  const values = new Map<string, string>()
  return {
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => { values.set(key, value) },
    removeItem: (key: string) => { values.delete(key) },
  }
}

test('restores draft content after leaving the page to log in', () => {
  const storage = memoryStorage()
  const draft = { title: 'My unfinished post', body: 'Paragraph one.\n\nParagraph two.' }
  assert.equal(saveDraft(draft, storage), true)
  assert.deepEqual(loadDraft(storage), draft)
})

test('clears the published draft so returning to submit starts empty', () => {
  const storage = memoryStorage()
  const draft = { title: 'Published', body: 'Done.' }
  saveDraft(draft, storage)
  assert.equal(clearDraft(draft, storage), true)
  assert.deepEqual(loadDraft(storage), { title: '', body: '' })
})

test('a late response cannot clear a different draft started meanwhile', () => {
  const storage = memoryStorage()
  const original = { title: 'First draft', body: 'In flight.' }
  const newer = { title: 'Second draft', body: 'Keep this one.' }
  saveDraft(newer, storage)
  assert.equal(clearDraft(original, storage), false)
  assert.deepEqual(loadDraft(storage), newer)
})

test('corrupt or oversized storage does not break the editor', () => {
  const storage = memoryStorage()
  for (const value of ['{', 'null', '{"title":42,"body":"x"}', JSON.stringify({ title: 'a'.repeat(301), body: '' })]) {
    storage.setItem(DRAFT_KEY, value)
    assert.deepEqual(loadDraft(storage), { title: '', body: '' })
  }
})

test('blocked storage falls back to an in-memory editor without throwing', () => {
  const storage = {
    getItem() { throw new Error('Blocked') },
    setItem() { throw new Error('Blocked') },
    removeItem() { throw new Error('Blocked') },
  }
  assert.deepEqual(loadDraft(storage), { title: '', body: '' })
  assert.equal(saveDraft({ title: 'Draft', body: '' }, storage), false)
  assert.equal(clearDraft(undefined, storage), false)
})
