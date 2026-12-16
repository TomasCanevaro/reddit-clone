import { test } from 'node:test'
import assert from 'node:assert/strict'
import { clearDraft, DRAFT_KEY, loadDraft, preselectCommunity, saveDraft } from '../src/posts/draft.ts'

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
  const draft = { title: 'My unfinished post', body: 'Paragraph one.\n\nParagraph two.', communityName: 'learnjava' }
  assert.equal(saveDraft(draft, storage), true)
  assert.deepEqual(loadDraft(storage), draft)
})

test('clears the published draft so returning to submit starts empty', () => {
  const storage = memoryStorage()
  const draft = { title: 'Published', body: 'Done.', communityName: 'learnjava' }
  saveDraft(draft, storage)
  assert.equal(clearDraft(draft, storage), true)
  assert.deepEqual(loadDraft(storage), { title: '', body: '', communityName: '' })
})

test('a late response cannot clear a different draft started meanwhile', () => {
  const storage = memoryStorage()
  const original = { title: 'First draft', body: 'In flight.', communityName: 'learnjava' }
  const newer = { title: 'Second draft', body: 'Keep this one.', communityName: 'learnjava' }
  saveDraft(newer, storage)
  assert.equal(clearDraft(original, storage), false)
  assert.deepEqual(loadDraft(storage), newer)
})

test('corrupt or oversized storage does not break the editor', () => {
  const storage = memoryStorage()
  for (const value of ['{', 'null', '{"title":42,"body":"x"}', JSON.stringify({ title: 'a'.repeat(301), body: '', communityName: 'learnjava' })]) {
    storage.setItem(DRAFT_KEY, value)
    assert.deepEqual(loadDraft(storage), { title: '', body: '', communityName: '' })
  }
})

test('blocked storage falls back to an in-memory editor without throwing', () => {
  const storage = {
    getItem() { throw new Error('Blocked') },
    setItem() { throw new Error('Blocked') },
    removeItem() { throw new Error('Blocked') },
  }
  assert.deepEqual(loadDraft(storage), { title: '', body: '', communityName: '' })
  assert.equal(saveDraft({ title: 'Draft', body: '', communityName: 'learnjava' }, storage), false)
  assert.equal(clearDraft(undefined, storage), false)
})


test('upgrades an older draft without losing its title or body', () => {
  const storage = memoryStorage()
  storage.setItem(DRAFT_KEY, JSON.stringify({ title: 'Older draft', body: 'Keep this text.' }))
  assert.deepEqual(loadDraft(storage), { title: 'Older draft', body: 'Keep this text.', communityName: '' })
})

test('changing only the selected community preserves a newer draft', () => {
  const storage = memoryStorage()
  const previous = { title: 'Draft', body: 'Text', communityName: 'learnjava' }
  const newer = { ...previous, communityName: 'learnreact' }
  saveDraft(newer, storage)
  assert.equal(clearDraft(previous, storage), false)
  assert.deepEqual(loadDraft(storage), newer)
})


test('community Create post preselects the destination without losing draft text', () => {
  const draft = { title: 'Unfinished title', body: 'Keep these paragraphs.', communityName: 'previous' }
  assert.deepEqual(preselectCommunity(draft, 'LearnJava'), { ...draft, communityName: 'learnjava' })
})

test('invalid or absent preselection leaves the saved draft alone', () => {
  const draft = { title: 'Title', body: 'Body', communityName: 'learnjava' }
  for (const value of [null, '', '../../outside', 'a'.repeat(22)]) {
    assert.deepEqual(preselectCommunity(draft, value), draft)
  }
})
