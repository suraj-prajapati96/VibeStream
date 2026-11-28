import { useEffect, useState } from 'react'
import './party.css'
import { AVATARS, createRoom, joinRoom } from './partyApi'

/** Modal: host a party for a movie, or join one with an invite code. */
export default function PartyLobby({ movie, movies, onClose, onJoined }) {
  const readyMovies = movies.filter((m) => m.videoStatus === 'READY')
  const [tab, setTab] = useState(movie ? 'host' : 'join')
  const [name, setName] = useState(() => localStorage.getItem('vibestream.name') || '')
  const [avatar, setAvatar] = useState(() => Number(localStorage.getItem('vibestream.avatar')) || 1)
  const [movieId, setMovieId] = useState(movie?.id || readyMovies[0]?.id || '')
  const [code, setCode] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    const onKey = (e) => e.key === 'Escape' && onClose()
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  const submit = async (e) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      localStorage.setItem('vibestream.name', name.trim())
      localStorage.setItem('vibestream.avatar', String(avatar))
      const base = { displayName: name.trim(), avatar: `avatar-${avatar}` }
      const joined = tab === 'host'
        ? await createRoom({ ...base, movieId })
        : await joinRoom({ ...base, inviteCode: code.trim() })
      onJoined(joined)
    } catch (err) {
      setError(err.message)
      setBusy(false)
    }
  }

  const canSubmit = name.trim() && (tab === 'host' ? movieId : code.trim().length >= 4)

  return (
    <div className="modal-backdrop" onMouseDown={onClose}>
      <form className="lobby" onSubmit={submit} onMouseDown={(e) => e.stopPropagation()} aria-label="Watch party">
        <button type="button" className="icon-button modal-close" onClick={onClose} aria-label="Close">×</button>
        <span className="eyebrow"><span className="live-dot" /> WATCH PARTY</span>
        <h2>Movie night, together</h2>

        <div className="lobby-tabs" role="tablist">
          <button type="button" role="tab" aria-selected={tab === 'host'} className={tab === 'host' ? 'on' : ''} onClick={() => setTab('host')}>Host a party</button>
          <button type="button" role="tab" aria-selected={tab === 'join'} className={tab === 'join' ? 'on' : ''} onClick={() => setTab('join')}>Join with code</button>
        </div>

        <label className="field"><span>Your name</span>
          <input value={name} onChange={(e) => setName(e.target.value)} maxLength={24} placeholder="e.g. Suraj" autoFocus />
        </label>

        <div className="field"><span>Pick your avatar</span>
          <div className="avatar-grid">
            {AVATARS.map((a, i) => (
              <button type="button" key={a} className={avatar === i + 1 ? 'on' : ''} onClick={() => setAvatar(i + 1)} aria-label={`Avatar ${i + 1}`}>{a}</button>
            ))}
          </div>
        </div>

        {tab === 'host' ? (
          movie ? (
            <p className="lobby-movie">Watching <b>{movie.title}</b>. Up to 5 friends can join.</p>
          ) : (
            <label className="field"><span>Movie</span>
              <select value={movieId} onChange={(e) => setMovieId(e.target.value)}>
                {readyMovies.length === 0 && <option value="">No movie is ready to stream yet</option>}
                {readyMovies.map((m) => <option key={m.id} value={m.id}>{m.title}</option>)}
              </select>
            </label>
          )
        ) : (
          <label className="field"><span>Invite code</span>
            <input className="code-input" value={code} onChange={(e) => setCode(e.target.value.toUpperCase())} maxLength={6} placeholder="ABC123" />
          </label>
        )}

        {error && <p className="lobby-error" role="alert">{error}</p>}
        <button className="button button-primary" disabled={!canSubmit || busy}>
          {busy ? 'One moment…' : tab === 'host' ? 'Create room' : 'Join room'}
        </button>
      </form>
    </div>
  )
}
