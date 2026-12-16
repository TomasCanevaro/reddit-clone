import { Link } from 'react-router'
import type { Community } from './api'

export function CommunityCard({ community }: { community: Community }) {
  return (
    <article className="rounded-2xl border border-slate-200 bg-white p-6 dark:border-slate-800 dark:bg-slate-900">
      <p className="font-semibold text-orange-700 wrap-anywhere dark:text-orange-400"><Link to={`/r/${community.name}`} className="rounded hover:underline focus-visible:outline-2 focus-visible:outline-offset-4">r/{community.name}</Link></p>
      <h2 className="mt-2 text-2xl font-semibold tracking-tight wrap-anywhere"><Link to={`/r/${community.name}`} className="rounded hover:underline focus-visible:outline-2 focus-visible:outline-offset-4">{community.title}</Link></h2>
      {community.description && <p className="mt-3 whitespace-pre-wrap leading-relaxed text-slate-600 wrap-anywhere dark:text-slate-300">{community.description}</p>}
    </article>
  )
}
