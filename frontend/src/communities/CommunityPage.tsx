import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router'
import { fetchCommunity, type Community } from './api'
import { fetchCommunityPosts, type Post } from '../posts/api'
import { PostCard } from '../posts/PostCard'

type PageState =
  | { kind: 'loading' }
  | { kind: 'not-found' }
  | { kind: 'error' }
  | { kind: 'loaded'; community: Community; posts: Post[] }

export function CommunityPage() {
  const { name } = useParams()
  if (!name || !/^[A-Za-z0-9_]{3,21}$/.test(name)) return <CommunityNotFound />
  return <CommunityFeed key={name} name={name} />
}

function CommunityNotFound() {
  return (
    <section className="rounded-2xl border border-slate-200 bg-white p-8 dark:border-slate-800 dark:bg-slate-900">
      <h1 className="text-3xl font-bold">Community not found</h1>
      <p className="mt-4 text-slate-600 dark:text-slate-300">There is no community at this address.</p>
      <Link to="/communities" className="mt-6 inline-block rounded font-semibold text-orange-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 dark:text-orange-400">Browse communities</Link>
    </section>
  )
}

function CommunityFeed({ name }: { name: string }) {
  const [state, setState] = useState<PageState>({ kind: 'loading' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()
    const timeout = window.setTimeout(() => controller.abort(), 12_000)
    let active = true
    async function load() {
      try {
        const community = await fetchCommunity(name, controller.signal)
        if (!community) {
          if (active) setState({ kind: 'not-found' })
          return
        }
        const posts = await fetchCommunityPosts(community.name, controller.signal)
        if (active) setState(posts === null ? { kind: 'not-found' } : { kind: 'loaded', community, posts })
      } catch {
        if (active) setState({ kind: 'error' })
      } finally {
        window.clearTimeout(timeout)
      }
    }
    void load()
    return () => { active = false; controller.abort(); window.clearTimeout(timeout) }
  }, [name, attempt])

  function refresh() {
    setState({ kind: 'loading' })
    setAttempt(value => value + 1)
  }

  if (state.kind === 'not-found') return <CommunityNotFound />
  if (state.kind === 'loading') return <p role="status" className="py-8 text-slate-600 dark:text-slate-300">Loading community…</p>
  if (state.kind === 'error') return (
    <section role="alert" className="rounded-2xl border border-red-200 bg-white p-8 dark:border-red-900 dark:bg-slate-900">
      <h1 className="text-2xl font-semibold">Couldn’t load this community</h1>
      <p className="mt-3 text-slate-600 dark:text-slate-300">Please try again in a moment.</p>
      <button type="button" onClick={refresh} className="mt-6 rounded-full bg-orange-700 px-5 py-3 font-semibold text-white hover:bg-orange-800 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-orange-600">Try again</button>
    </section>
  )

  const { community, posts } = state
  return (
    <>
      <Link to="/communities" className="mb-6 inline-block rounded font-semibold text-orange-700 hover:underline focus-visible:outline-2 focus-visible:outline-offset-4 dark:text-orange-400">All communities</Link>
      <section className="rounded-2xl border border-slate-200 bg-white p-6 sm:p-8 dark:border-slate-800 dark:bg-slate-900">
        <p className="font-semibold text-orange-700 dark:text-orange-400">r/{community.name}</p>
        <h1 className="mt-3 text-3xl font-bold tracking-tight wrap-anywhere sm:text-4xl">{community.title}</h1>
        {community.description && <p className="mt-4 whitespace-pre-wrap leading-relaxed text-slate-600 wrap-anywhere dark:text-slate-300">{community.description}</p>}
        <Link to={`/submit?community=${encodeURIComponent(community.name)}`} className="mt-6 inline-block rounded-full bg-orange-700 px-5 py-3 font-semibold text-white hover:bg-orange-800 focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-orange-600">Create post</Link>
      </section>
      <div className="mt-9 flex items-center justify-between gap-4">
        <h2 className="text-2xl font-bold">Latest posts</h2>
        <button type="button" onClick={refresh} className="rounded px-3 py-2 font-semibold hover:underline focus-visible:outline-2 focus-visible:outline-offset-4">Refresh</button>
      </div>
      <p role="status" className="mt-3 text-sm text-slate-600 dark:text-slate-300">{posts.length === 0 ? 'No posts yet.' : `${posts.length} ${posts.length === 1 ? 'post' : 'posts'} loaded.`}</p>
      <section aria-label={`Posts in r/${community.name}`} className="mt-5 space-y-4">
        {posts.length === 0 ? (
          <div className="rounded-2xl border border-slate-200 bg-white p-8 dark:border-slate-800 dark:bg-slate-900">
            <h3 className="text-xl font-semibold">Start the conversation</h3>
            <p className="mt-3 text-slate-600 dark:text-slate-300">Be the first to share a post in r/{community.name}.</p>
          </div>
        ) : posts.map(post => <PostCard key={post.id} post={post} />)}
      </section>
      {posts.length > 0 && <p className="mt-6 text-sm text-slate-500 dark:text-slate-400">Showing up to 50 of this community’s newest posts.</p>}
    </>
  )
}
