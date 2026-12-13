import { useEffect, useRef, useState, type FormEvent, type ChangeEvent } from 'react'
import { Link } from 'react-router'
import { useAuth } from '../auth/AuthContext'
import { CommunityError, createCommunity, type Community } from './api'
import { clearCommunityDraft, loadCommunityDraft, saveCommunityDraft } from './draft'
import { CommunityCard } from './CommunityCard'

const inputClass = 'mt-2 w-full rounded-xl border border-slate-300 bg-white px-4 py-3 text-base text-slate-900 focus:outline-2 focus:outline-orange-600 disabled:opacity-60 dark:border-slate-600 dark:bg-slate-950 dark:text-slate-100'
const definitions = [
  { key: 'name', label: 'Name', max: 21, hint: '3–21 letters, numbers, or underscores. Stored in lowercase.' },
  { key: 'title', label: 'Display title', max: 100, hint: 'A readable title for your community.' },
  { key: 'description', label: 'Description (optional)', max: 500, hint: 'What is this community about?' },
] as const

export function CreateCommunityPage() {
  const { state, refresh } = useAuth()
  const [draft, setDraft] = useState(() => loadCommunityDraft())
  const [saved, setSaved] = useState(true)
  const [pending, setPending] = useState(false)
  const [expired, setExpired] = useState(false)
  const [created, setCreated] = useState<Community | null>(null)
  const [error, setError] = useState('')
  const [fields, setFields] = useState<Record<string, string>>({})
  const active = useRef(true)
  const completed = useRef(false)
  const submitting = useRef(false)
  const errorRef = useRef<HTMLDivElement>(null)
  const signedIn = state.kind === 'authenticated' && !expired

  useEffect(() => { active.current = true; return () => { active.current = false } }, [])
  useEffect(() => { if (!completed.current) setSaved(saveCommunityDraft(draft)) }, [draft])
  useEffect(() => { if (error) errorRef.current?.focus() }, [error])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!signedIn || submitting.current) return
    setError(''); setFields({})
    if (!draft.title.trim()) {
      setFields({ title: 'Title is required.' }); setError('Check the community fields and try again.'); return
    }
    submitting.current = true
    setPending(true)
    const submitted = { ...draft }
    try {
      const community = await createCommunity(submitted)
      completed.current = true
      clearCommunityDraft(submitted)
      if (active.current) setCreated(community)
    } catch (failure) {
      if (active.current) {
        setError(failure instanceof CommunityError ? failure.message : 'Couldn’t create the community. Your draft is still here.')
        if (failure instanceof CommunityError) {
          setFields(failure.fields)
          if (failure.status === 401) { setExpired(true); refresh() }
        }
      }
    } finally {
      submitting.current = false
      if (active.current) setPending(false)
    }
  }

  if (created) return (
    <section>
      <h1 className="text-3xl font-bold">Community created</h1>
      <p role="status" className="mt-3 mb-6 text-slate-600 dark:text-slate-300">r/{created.name} was created successfully.</p>
      <CommunityCard community={created} />
      <Link to="/communities" className="mt-6 inline-block rounded font-semibold text-orange-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 dark:text-orange-400">Browse communities</Link>
    </section>
  )

  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 dark:border-slate-800 dark:bg-slate-900">
      <h1 className="text-3xl font-bold tracking-tight">Create a community</h1>
      <p className="mt-3 text-slate-600 dark:text-slate-300">Make a home for a shared interest.</p>
      {signedIn && <p className="mt-3 text-sm text-slate-500 dark:text-slate-400">Creating as u/{state.user.username}</p>}
      {state.kind === 'loading' && <p role="status" className="mt-5">Checking your session…</p>}
      {(state.kind === 'anonymous' || expired) && (
        <p className="mt-5 rounded-xl bg-amber-50 p-4 text-amber-900 dark:bg-amber-950 dark:text-amber-200">
          Log in to create a community.{' '}
          <Link to="/login" state={{ returnTo: '/communities/new' }} className="rounded font-semibold underline focus-visible:outline-2 focus-visible:outline-offset-4">Continue to login</Link>
          {!saved && ' Copy your draft before leaving; browser storage is unavailable.'}
        </p>
      )}
      {state.kind === 'error' && <p className="mt-5 text-amber-800 dark:text-amber-200">We couldn’t check your account. <button type="button" onClick={refresh} className="rounded font-semibold underline focus-visible:outline-2 focus-visible:outline-offset-4">Try again</button></p>}
      {error && <div ref={errorRef} tabIndex={-1} role="alert" className="mt-5 rounded-xl bg-red-50 p-4 text-red-800 focus:outline-2 focus:outline-red-600 dark:bg-red-950 dark:text-red-200">{error}</div>}
      <form onSubmit={event => void submit(event)} className="mt-6 space-y-5" aria-busy={pending}>
        {definitions.map(({ key, label, max, hint }) => {
          const attributes = {
            id: `community-${key}`, name: key, value: draft[key], maxLength: max,
            onChange: (event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setDraft({ ...draft, [key]: event.target.value }),
            readOnly: !signedIn, disabled: pending, className: inputClass,
            'aria-invalid': Boolean(fields[key]), 'aria-describedby': `community-${key}-hint community-${key}-error`,
          }
          return (
            <div key={key}>
              <label htmlFor={`community-${key}`} className="font-medium">{label}</label>
              {key === 'description' ? <textarea {...attributes} rows={4} /> : <input {...attributes} required minLength={key === 'name' ? 3 : undefined} pattern={key === 'name' ? '[A-Za-z0-9_]{3,21}' : undefined} autoCapitalize={key === 'name' ? 'none' : undefined} spellCheck={key !== 'name'} />}
              <p id={`community-${key}-hint`} className="mt-2 text-sm text-slate-600 dark:text-slate-300">{hint} {draft[key].length}/{max}</p>
              <p id={`community-${key}-error`} className="mt-2 text-sm text-red-700 dark:text-red-300">{fields[key]}</p>
            </div>
          )
        })}
        <p className="text-sm text-slate-500 dark:text-slate-400">{saved ? 'Draft saved in this tab until the community is created.' : 'Draft is in memory only; browser storage is unavailable.'}</p>
        <div className="flex flex-wrap items-center gap-5">
          <button type="submit" disabled={!signedIn || pending} className="rounded-full bg-orange-700 px-6 py-3 font-semibold text-white hover:bg-orange-800 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-orange-600 disabled:cursor-not-allowed disabled:opacity-60">{pending ? 'Creating…' : 'Create community'}</button>
          <Link to="/communities" className="rounded font-medium text-orange-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 dark:text-orange-400">Back to communities</Link>
        </div>
      </form>
    </section>
  )
}
