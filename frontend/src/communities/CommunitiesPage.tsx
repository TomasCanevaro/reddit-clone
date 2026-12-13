import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchCommunities, type Community } from './api'
import { CommunityCard } from './CommunityCard'

type DirectoryState = { kind: 'loading' } | { kind: 'error' } | { kind: 'loaded'; communities: Community[] }

export function CommunitiesPage() {
  const [state, setState] = useState<DirectoryState>({ kind: 'loading' })
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    const timeout = window.setTimeout(() => controller.abort(), 12_000)
    let active = true
    fetchCommunities(controller.signal).then((communities) => {
      if (active) setState({ kind: 'loaded', communities })
    }).catch(() => {
      if (active) setState({ kind: 'error' })
    }).finally(() => window.clearTimeout(timeout))
    return () => { active = false; controller.abort(); window.clearTimeout(timeout) }
  }, [attempt])

  function reload() { setState({ kind: 'loading' }); setAttempt(value => value + 1) }
  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="text-4xl font-bold tracking-tight">Communities</h1>
        <Link to="/communities/new" className="rounded-full bg-orange-700 px-5 py-3 font-semibold text-white hover:bg-orange-800 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-orange-600">Create community</Link>
      </div>
      <p className="mt-4 leading-relaxed text-slate-600 dark:text-slate-300">Find a shared interest or make room for a new one.</p>
      <div className="mt-6 flex items-center justify-between gap-4">
        <p role="status" className="text-sm text-slate-600 dark:text-slate-300">
          {state.kind === 'loading' ? 'Loading communities…' : state.kind === 'error' ? 'Couldn’t load communities.' : `${state.communities.length} ${state.communities.length === 1 ? 'community' : 'communities'} loaded.`}
        </p>
        <button type="button" onClick={reload} disabled={state.kind === 'loading'} className="rounded px-2 py-2 font-semibold hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 disabled:opacity-50">{state.kind === 'error' ? 'Try again' : 'Refresh'}</button>
      </div>
      <section aria-label="Community directory" aria-busy={state.kind === 'loading'} className="mt-5 space-y-4">
        {state.kind === 'error' && <p className="rounded-xl border border-red-200 p-6 dark:border-red-900">The directory is unavailable. Please try again in a moment.</p>}
        {state.kind === 'loaded' && state.communities.length === 0 && (
          <div className="rounded-2xl border border-slate-200 bg-white p-8 dark:border-slate-800 dark:bg-slate-900">
            <h2 className="text-xl font-semibold">A place for the first community</h2>
            <p className="mt-3 text-slate-600 dark:text-slate-300">There are no communities yet. Create one around an interest you’d like to share.</p>
          </div>
        )}
        {state.kind === 'loaded' && state.communities.map(community => <CommunityCard key={community.id} community={community} />)}
      </section>
      {state.kind === 'loaded' && state.communities.length > 0 && <p className="mt-6 text-sm text-slate-500 dark:text-slate-400">Showing up to 50 communities, in alphabetical order.</p>}
    </>
  )
}
