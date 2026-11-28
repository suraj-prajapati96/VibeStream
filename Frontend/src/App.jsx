import { useCallback, useEffect, useMemo, useState } from 'react'
import { getMovies, searchMovies, GENRES, label } from './api'
import Player from './Player'
import Admin from './Admin'
import PartyLobby from './party/PartyLobby'
import PartyRoom from './party/PartyRoom'
import { SESSION_KEY, getMovie, getRoom } from './party/partyApi'

function Icon({ children }) {
  return <span className="icon" aria-hidden="true">{children}</span>
}

function Poster({ movie, onOpen, index = 0 }) {
  return (
    <button className="movie-card" onClick={() => onOpen(movie)} aria-label={`View ${movie.title}`}>
      <div className="poster-art">
        {movie.thumbnailUrl
          ? <img src={movie.thumbnailUrl} alt="" loading="lazy" />
          : <div className={`poster-placeholder tone-${index % 6}`}><span>{movie.title}</span></div>}
        <div className="poster-shade" />
        {movie.videoStatus !== 'READY' && (
          <span className={`movie-status ${movie.videoStatus === 'FAILED' ? 'failed' : ''}`}>
            {movie.videoStatus === 'FAILED' ? 'Encoding failed' : 'Processing'}
          </span>
        )}
        <span className="poster-play"><Icon>▶</Icon></span>
      </div>
      <div className="movie-card-info">
        <strong>{movie.title}</strong>
        <span>{movie.releaseYear || 'New'} <i /> {label(movie.genre || 'DRAMA')}</span>
      </div>
    </button>
  )
}

function MovieDetails({ movie, onClose, onWatchTogether }) {
  const [playing, setPlaying] = useState(false)
  const ready = movie.videoStatus === 'READY'

  useEffect(() => {
    const onKey = (event) => event.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    document.body.style.overflow = 'hidden'
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = ''
    }
  }, [onClose])

  return (
    <div className="modal-backdrop" onMouseDown={onClose}>
      <section className="details-modal" role="dialog" aria-modal="true" aria-label={`${movie.title} details`} onMouseDown={(e) => e.stopPropagation()}>
        <button className="icon-button modal-close" onClick={onClose} aria-label="Close details">×</button>
        {playing ? (
          <div className="modal-player"><Player movieId={movie.id} /></div>
        ) : (
          <div className="details-art" style={movie.thumbnailUrl ? { backgroundImage: `linear-gradient(90deg, #080910 0%, rgba(8,9,16,.78) 44%, rgba(8,9,16,.08) 100%), linear-gradient(0deg,#080910 0%,transparent 65%), url("${movie.thumbnailUrl}")` } : {}}>
            <div className="details-copy">
              <span className="eyebrow"><span className="live-dot" /> VIBESTREAM ORIGINALS</span>
              <h2>{movie.title}</h2>
              <div className="detail-facts">
                <span className="match">★ {movie.rating || 'New'} rating</span>
                <span>{movie.releaseYear}</span>
                <span>{movie.durationMinutes ? `${movie.durationMinutes} min` : 'Feature'}</span>
                <span className="genre-chip">{label(movie.genre || 'DRAMA')}</span>
              </div>
              <p>{movie.description || 'A story worth staying in for. Discover this title on VibeStream.'}</p>
              <div className="featured-actions">
                <button className="button button-primary" disabled={!ready} onClick={() => setPlaying(true)}>
                  <Icon>▶</Icon> {ready ? 'Play now' : movie.videoStatus === 'FAILED' ? 'Playback unavailable' : 'Coming soon'}
                </button>
                <button className="button button-glass" disabled={!ready} onClick={() => onWatchTogether(movie)}>
                  <Icon>◉</Icon> Watch together
                </button>
              </div>
            </div>
          </div>
        )}
        {!playing && (
          <div className="details-meta">
            {movie.director && <p><span>Director</span>{movie.director}</p>}
            {movie.cast && <p><span>Cast</span>{movie.cast}</p>}
            <p><span>Availability</span>{ready ? 'Ready to stream' : movie.videoStatus === 'FAILED' ? 'Encoding failed' : 'Preparing your stream'}</p>
          </div>
        )}
      </section>
    </div>
  )
}

export default function App() {
  const [movies, setMovies] = useState([])
  const [query, setQuery] = useState('')
  const [activeGenre, setActiveGenre] = useState('ALL')
  const [view, setView] = useState('browse')
  const [selectedMovie, setSelectedMovie] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(true)
  const [lobby, setLobby] = useState(null) // null | { movie? }
  const [party, setParty] = useState(null) // null | { session, movie }

  const load = useCallback(async () => {
    try {
      const data = query.trim() ? await searchMovies(query.trim()) : await getMovies()
      setMovies(Array.isArray(data) ? data : [])
      setError('')
    } catch {
      setError('We couldn’t connect to the content service. Check that your Spring Boot content-service is running on port 8081.')
    } finally {
      setLoading(false)
    }
  }, [query])

  useEffect(() => {
    const timer = setTimeout(load, 250)
    return () => clearTimeout(timer)
  }, [load])

  useEffect(() => {
    if (view !== 'admin') return
    const timer = setInterval(load, 5000)
    return () => clearInterval(timer)
  }, [view, load])

  const filteredMovies = useMemo(
    () => activeGenre === 'ALL' ? movies : movies.filter((movie) => movie.genre === activeGenre),
    [movies, activeGenre]
  )
  const featured = filteredMovies.find((movie) => movie.videoStatus === 'READY') || filteredMovies[0]
  const rows = useMemo(() => {
    const genres = activeGenre === 'ALL' ? GENRES : [activeGenre]
    return genres.map((genre) => [genre, filteredMovies.filter((movie) => movie.genre === genre)]).filter(([, list]) => list.length)
  }, [activeGenre, filteredMovies])

  const startParty = async (joined) => {
    const { room, memberId, token } = joined
    let movie = movies.find((m) => m.id === room.movieId)
    if (!movie) { try { movie = await getMovie(room.movieId) } catch { movie = { id: room.movieId, title: 'Watch party' } } }
    sessionStorage.setItem(SESSION_KEY, JSON.stringify({ roomId: room.roomId, token, memberId, movieId: room.movieId }))
    setParty({ session: { roomId: room.roomId, token, memberId, room }, movie })
  }

  const leaveParty = () => {
    sessionStorage.removeItem(SESSION_KEY)
    setParty(null)
    load()
  }

  // a page refresh inside a party puts the person back in their seat
  useEffect(() => {
    let saved
    try { saved = JSON.parse(sessionStorage.getItem(SESSION_KEY) || 'null') } catch { saved = null }
    if (!saved) return
    Promise.all([getRoom(saved.roomId, saved.token), getMovie(saved.movieId)])
      .then(([room, movie]) => setParty({ session: { roomId: saved.roomId, token: saved.token, memberId: saved.memberId, room }, movie }))
      .catch(() => sessionStorage.removeItem(SESSION_KEY))
  }, [])

  if (party) return <PartyRoom session={party.session} movie={party.movie} onExit={leaveParty} />

  return (
    <div className="app-shell">
      <header className="topbar">
        <button className="brand" onClick={() => { setView('browse'); setActiveGenre('ALL'); setQuery('') }} aria-label="VibeStream home">
          <span className="brand-mark">V</span><span>VIBE<span className="brand-light">STREAM</span></span>
        </button>
        <nav className="main-nav" aria-label="Main navigation">
          <button className={view === 'browse' && activeGenre === 'ALL' ? 'nav-link active' : 'nav-link'} onClick={() => { setView('browse'); setActiveGenre('ALL') }}>Discover</button>
          <button className="nav-link" onClick={() => { setView('browse'); setActiveGenre('ALL') }}>Movies</button>
          <button className="nav-link" onClick={() => { setView('browse'); setActiveGenre('SCI_FI') }}>Sci-Fi</button>
        </nav>
        <div className="topbar-actions">
          <label className="search-box">
            <Icon>⌕</Icon>
            <input type="search" placeholder="Search movies..." value={query} onChange={(e) => { setQuery(e.target.value); setView('browse') }} />
            {query && <button onClick={() => setQuery('')} aria-label="Clear search">×</button>}
          </label>
          <button className="button button-glass party-nav" onClick={() => setLobby({})}><Icon>◉</Icon> Watch party</button>
          <button className={`profile-button ${view === 'admin' ? 'selected' : ''}`} onClick={() => setView(view === 'admin' ? 'browse' : 'admin')} title="Manage catalog"><Icon>◈</Icon></button>
        </div>
      </header>

      {view === 'admin' ? (
        <Admin movies={movies} refresh={load} />
      ) : (
        <main>
          {error && <div className="connection-alert"><Icon>!</Icon><span>{error}</span><button onClick={load}>Retry</button></div>}
          {!query && activeGenre === 'ALL' && featured && (
            <section className="featured" style={featured.thumbnailUrl ? { backgroundImage: `linear-gradient(90deg,#090a12 0%,rgba(9,10,18,.94) 28%,rgba(9,10,18,.46) 64%,rgba(9,10,18,.1) 100%), linear-gradient(0deg,#090a12 0%,transparent 45%), url("${featured.thumbnailUrl}")` } : {}}>
              <div className="featured-content">
                <div className="eyebrow"><span className="live-dot" /> YOUR NEXT OBSESSION STARTS HERE</div>
                <div className="featured-label">FEATURED TITLE</div>
                <h1>{featured.title}</h1>
                <div className="featured-meta"><span className="match">★ {featured.rating || 'New'} Vibe rating</span><span>{featured.releaseYear}</span><span>{featured.durationMinutes ? `${featured.durationMinutes} min` : 'Movie'}</span><span className="quality">HD</span></div>
                <p>{featured.description || 'Discover a story made for your next movie night.'}</p>
                <div className="featured-actions">
                  <button className="button button-primary" onClick={() => setSelectedMovie(featured)}><Icon>▶</Icon> Explore title</button>
                  <button className="button button-glass" onClick={() => setSelectedMovie(featured)}>More info <Icon>ⓘ</Icon></button>
                </div>
              </div>
              <div className="featured-index"><span>01</span><i /> VIBESTREAM PICKS</div>
            </section>
          )}

          <section className="catalog-section">
            <div className="section-heading">
              <div><span className="section-kicker">CURATED FOR YOUR MOOD</span><h2>{query ? 'Search results' : activeGenre === 'ALL' ? 'Explore the collection' : label(activeGenre)}</h2></div>
              <span className="title-count">{filteredMovies.length} TITLES</span>
            </div>
            <div className="genre-filter">
              <button className={activeGenre === 'ALL' ? 'genre-tab active' : 'genre-tab'} onClick={() => setActiveGenre('ALL')}>All titles</button>
              {GENRES.map((genre) => <button key={genre} className={activeGenre === genre ? 'genre-tab active' : 'genre-tab'} onClick={() => setActiveGenre(genre)}>{label(genre)}</button>)}
            </div>
            {loading ? (
              <div className="loading-grid">{Array.from({ length: 6 }, (_, i) => <div className="skeleton" key={i} />)}</div>
            ) : rows.length ? (
              rows.map(([genre, list]) => (
                <section className="movie-row" key={genre}>
                  <div className="row-heading"><h3>{query ? `Matches in ${label(genre)}` : label(genre)}</h3><span>{list.length} titles</span></div>
                  <div className="movie-grid">{list.map((movie, index) => <Poster key={movie.id} movie={movie} index={index} onOpen={setSelectedMovie} />)}</div>
                </section>
              ))
            ) : (
              <div className="empty-state"><div className="empty-icon">✦</div><h3>{error ? 'Your cinema is waiting' : 'Nothing in this frame'}</h3><p>{error ? 'Start the content-service and refresh to load your movie collection.' : query ? `No titles found for “${query}”. Try another search.` : 'Your catalog is empty. Add your first movie from the catalog manager.'}</p>{!error && <button className="button button-glass" onClick={() => { setQuery(''); setActiveGenre('ALL') }}>Browse all titles</button>}</div>
            )}
          </section>
        </main>
      )}

      <footer className="site-footer"><div className="footer-brand"><span className="brand-mark">V</span> VIBESTREAM</div><span>Stories worth staying in for.</span><span>© {new Date().getFullYear()} VibeStream</span></footer>
      {selectedMovie && <MovieDetails movie={selectedMovie} onClose={() => setSelectedMovie(null)} onWatchTogether={(m) => { setSelectedMovie(null); setLobby({ movie: m }) }} />}
      {lobby && <PartyLobby movie={lobby.movie} movies={movies} onClose={() => setLobby(null)} onJoined={(joined) => { setLobby(null); startParty(joined) }} />}
    </div>
  )
}
