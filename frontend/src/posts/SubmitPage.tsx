import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { useAuth } from '../auth/AuthContext'
import { fetchCommunities, fetchCommunity, type Community } from '../communities/api'
import { createPost, PostError } from './api'
import { clearDraft, loadDraft, preselectCommunity, saveDraft } from './draft'

const inputClass = 'mt-2 w-full rounded-xl border border-slate-300 bg-white px-4 py-3 text-base text-slate-900 focus:border-orange-600 focus:outline-2 focus:outline-orange-600 disabled:opacity-60 dark:border-slate-600 dark:bg-slate-950 dark:text-slate-100'

export function SubmitPage() {
  const { state, refresh } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [draft, setDraft] = useState(() => preselectCommunity(loadDraft(), searchParams.get('community')))
  const [saved, setSaved] = useState(true)
  const [pending, setPending] = useState(false)
  const [expired, setExpired] = useState(false)
  const [error, setError] = useState('')
  const [communities, setCommunities] = useState<Community[]>([])
  const [communityStatus, setCommunityStatus] = useState<'loading' | 'loaded' | 'error'>('loading')
  const [communityAttempt, setCommunityAttempt] = useState(0)
  const [fields, setFields] = useState<Record<string, string>>({})
  const active = useRef(true)
  const published = useRef(false)
  const submitting = useRef(false)
  const errorRef = useRef<HTMLDivElement>(null)
  const signedIn = state.kind === 'authenticated' && !expired

  useEffect(() => {
    active.current = true
    return () => { active.current = false }
  }, [])

  useEffect(() => {
    const controller = new AbortController()
    const timeout = window.setTimeout(() => controller.abort(), 12_000)
    let current = true
    fetchCommunities(controller.signal).then(values => {
      if (current) { setCommunities(values); setCommunityStatus('loaded') }
    }).catch(() => { if (current) setCommunityStatus('error') })
      .finally(() => window.clearTimeout(timeout))
    return () => { current = false; controller.abort(); window.clearTimeout(timeout) }
  }, [communityAttempt])

  useEffect(() => {
    if (!published.current) setSaved(saveDraft(draft))
  }, [draft])

  useEffect(() => {
    if (error) errorRef.current?.focus()
  }, [error])

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!signedIn || submitting.current) return
    setError('')
    setFields({})
    if (!draft.communityName.trim()) {
      setFields({ communityId: 'Choose a community.' })
      setError('Check the post fields and try again.')
      return
    }
    if (!draft.title.trim()) {
      setFields({ title: 'Title is required.' })
      setError('Check the post fields and try again.')
      return
    }
    submitting.current = true
    setPending(true)
    const submittedDraft = { ...draft }
    try {
      let community: Community | null
      try {
        community = await fetchCommunity(submittedDraft.communityName, AbortSignal.timeout(12_000))
      } catch {
        throw new PostError('Couldn’t check the community. Please try again; your draft is still here.', 503)
      }
      if (!community) throw new PostError('Choose an existing community.', 400, { communityId: 'That community could not be found.' })
      const post = await createPost(submittedDraft.title, submittedDraft.body, community.id)
      published.current = true
      clearDraft(submittedDraft)
      if (active.current) navigate(`/posts/${post.id}`, { replace: true })
    } catch (failure) {
      if (active.current) {
        setError(failure instanceof PostError ? failure.message : 'Couldn’t publish this post. Your draft is still here.')
        if (failure instanceof PostError) {
          setFields(failure.fields)
          if (failure.status === 401) {
            setExpired(true)
            refresh()
          }
        }
      }
    } finally {
      submitting.current = false
      if (active.current) setPending(false)
    }
  }

  function discard() {
    clearDraft()
    setDraft({ title: '', body: '', communityName: '' })
    setError('')
    setFields({})
  }

  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 dark:border-slate-800 dark:bg-slate-900">
      <h1 className="text-3xl font-bold tracking-tight">Create a post</h1>
      <p className="mt-3 text-slate-600 dark:text-slate-300">
        {signedIn ? `Posting as u/${state.user.username}` : 'Share a question, an idea, or something you’ve learned.'}
      </p>
      {state.kind === 'loading' && <p role="status" className="mt-5">Checking your session…</p>}
      {(state.kind === 'anonymous' || expired) && (
        <p className="mt-5 rounded-xl bg-amber-50 p-4 text-amber-900 dark:bg-amber-950 dark:text-amber-200">
          Log in to publish.{' '}
          <Link to="/login" state={{ returnTo: '/submit' }} className="rounded font-semibold underline focus-visible:outline-2 focus-visible:outline-offset-4">
            Continue to login
          </Link>
          {!saved && ' Copy your draft before leaving; browser storage is unavailable.'}
        </p>
      )}
      {state.kind === 'error' && (
        <p className="mt-5 text-amber-800 dark:text-amber-200">
          We couldn’t check your account.{' '}
          <button type="button" onClick={refresh} className="rounded font-semibold underline focus-visible:outline-2 focus-visible:outline-offset-4">Try again</button>
        </p>
      )}
      {error && (
        <div ref={errorRef} tabIndex={-1} role="alert" className="mt-5 rounded-xl bg-red-50 p-4 text-red-800 focus:outline-2 focus:outline-red-600 dark:bg-red-950 dark:text-red-200">{error}</div>
      )}
      <form onSubmit={(event) => void submit(event)} className="mt-6 space-y-5" aria-busy={pending}>
        <div>
          <label htmlFor="post-community" className="font-medium">Community</label>
          <input id="post-community" name="communityName" list="community-suggestions" required minLength={3} maxLength={21}
            pattern="[A-Za-z0-9_]{3,21}" autoCapitalize="none" spellCheck={false}
            value={draft.communityName} onChange={event => setDraft({ ...draft, communityName: event.target.value })}
            disabled={pending} readOnly={!signedIn} aria-invalid={Boolean(fields.communityId)}
            aria-describedby="post-community-hint post-community-error" className={inputClass} />
          <datalist id="community-suggestions">
            {communities.map(community => <option key={community.id} value={community.name}>{community.title}</option>)}
          </datalist>
          <p id="post-community-hint" className="mt-2 text-sm text-slate-600 dark:text-slate-300">Choose a suggestion or enter an exact community name, without r/.</p>
          {communityStatus === 'loading' && <p role="status" className="mt-2 text-sm">Loading suggestions…</p>}
          {communityStatus === 'error' && <p className="mt-2 text-sm text-slate-600 dark:text-slate-300">Suggestions unavailable. You can enter a name or <button type="button" onClick={() => { setCommunityStatus('loading'); setCommunityAttempt(value => value + 1) }} className="rounded underline focus-visible:outline-2">retry</button>.</p>}
          {communityStatus === 'loaded' && communities.length === 0 && <p className="mt-2 text-sm">No communities found. <Link to="/communities/new" className="rounded underline focus-visible:outline-2">Create a community</Link> first.</p>}
          <p id="post-community-error" className="mt-2 text-sm text-red-700 dark:text-red-300">{fields.communityId}</p>
        </div>
        <div>
          <label htmlFor="post-title" className="font-medium">Title</label>
          <input id="post-title" name="title" required maxLength={300} value={draft.title}
            onChange={(event) => setDraft({ ...draft, title: event.target.value })}
            disabled={pending} readOnly={!signedIn}
            aria-invalid={Boolean(fields.title)} aria-describedby="post-title-hint post-title-error" className={inputClass} />
          <p id="post-title-hint" className="mt-2 text-sm text-slate-600 dark:text-slate-300">{draft.title.length}/300 characters</p>
          <p id="post-title-error" className="mt-2 text-sm text-red-700 dark:text-red-300">{fields.title}</p>
        </div>
        <div>
          <label htmlFor="post-body" className="font-medium">Body <span className="font-normal text-slate-500 dark:text-slate-400">(optional)</span></label>
          <textarea id="post-body" name="body" rows={9} maxLength={40_000} value={draft.body}
            onChange={(event) => setDraft({ ...draft, body: event.target.value })}
            disabled={pending} readOnly={!signedIn}
            aria-invalid={Boolean(fields.body)} aria-describedby="post-body-hint post-body-error"
            className={`${inputClass} resize-y`} />
          <p id="post-body-hint" className="mt-2 text-sm text-slate-600 dark:text-slate-300">{draft.body.length.toLocaleString()}/40,000 characters · Plain text, with line breaks preserved.</p>
          <p id="post-body-error" className="mt-2 text-sm text-red-700 dark:text-red-300">{fields.body}</p>
        </div>
        <p className="text-sm text-slate-500 dark:text-slate-400">
          {saved ? 'Draft saved in this tab until you publish or discard it.' : 'Draft is only in memory. Browser storage is unavailable.'}
        </p>
        <div className="flex flex-wrap items-center gap-4">
          <button type="submit" disabled={!signedIn || pending} className="rounded-full bg-orange-700 px-6 py-3 font-semibold text-white hover:bg-orange-800 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-orange-600 disabled:cursor-not-allowed disabled:opacity-60">
            {pending ? 'Publishing…' : 'Publish post'}
          </button>
          <button type="button" disabled={pending || (!draft.title && !draft.body && !draft.communityName)} onClick={discard} className="rounded px-2 py-2 font-medium text-slate-600 hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 disabled:opacity-50 dark:text-slate-300">Discard draft</button>
          <Link to="/" className="rounded font-medium text-orange-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 dark:text-orange-400">Back to feed</Link>
        </div>
      </form>
    </section>
  )
}
