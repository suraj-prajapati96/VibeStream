import { useRef, useState } from 'react'
import { addMovie, uploadVideo, GENRES, label } from './api'

const blank = { title: '', description: '', genre: 'ACTION', director: '', cast: '', releaseYear: new Date().getFullYear(), rating: 7.5, thumbnailUrl: '', durationMinutes: 100 }

export default function Admin({ movies, refresh }) {
  const [form, setForm] = useState(blank)
  const [msg, setMsg] = useState('')
  const [progress, setProgress] = useState({})
  const [busy, setBusy] = useState(false)
  const [showForm, setShowForm] = useState(true)
  const set = (key) => (event) => setForm((current) => ({ ...current, [key]: event.target.type === 'number' ? Number(event.target.value) : event.target.value }))

  async function create(event) {
    event.preventDefault()
    setBusy(true)
    try {
      const movie = await addMovie(form)
      setMsg(`“${movie.title}” was added. Upload its video from the catalog below.`)
      setForm(blank)
      await refresh()
    } catch (error) {
      setMsg(`Could not add movie: ${error.message}`)
    } finally {
      setBusy(false)
    }
  }

  async function upload(id, file) {
    if (!file) return
    setMsg('')
    try {
      await uploadVideo(id, file, (percent) => setProgress((current) => ({ ...current, [id]: percent })))
      setProgress((current) => ({ ...current, [id]: 100 }))
      setMsg('Upload complete. Encoding has started; catalog status will refresh automatically.')
      await refresh()
    } catch (error) {
      setMsg(`Upload failed: ${error.message}`)
    }
  }

  const ready = movies.filter((movie) => movie.videoStatus === 'READY').length
  const processing = movies.filter((movie) => !['READY', 'FAILED'].includes(movie.videoStatus)).length
  const failed = movies.filter((movie) => movie.videoStatus === 'FAILED').length

  return (
    <main className="admin-page">
      <div className="admin-heading"><div><span className="section-kicker">CONTROL CENTER</span><h1>Studio dashboard</h1><p>Manage your library and keep every story moving.</p></div><span className="admin-avatar">VS</span></div>
      <div className="stats-grid">
        <div className="stat-card"><span>Total titles</span><strong>{movies.length}</strong><small>In your library</small><b>▤</b></div>
        <div className="stat-card"><span>Ready to stream</span><strong>{ready}</strong><small>Available to viewers</small><b className="stat-green">▶</b></div>
        <div className="stat-card"><span>Processing</span><strong>{processing}</strong><small>Encoding in progress</small><b className="stat-purple">◷</b></div>
        <div className="stat-card"><span>Needs attention</span><strong>{failed}</strong><small>Failed encodes</small><b className="stat-red">!</b></div>
      </div>

      <section className="admin-panel">
        <div className="panel-heading"><div><span className="section-kicker">CONTENT WORKFLOW</span><h2>Add a new title</h2></div><button className="button button-glass small" onClick={() => setShowForm((value) => !value)}>{showForm ? 'Collapse' : 'Expand'} <span>{showForm ? '−' : '+'}</span></button></div>
        {showForm && <form className="movie-form" onSubmit={create}>
          <label className="field full"><span>Movie title *</span><input required placeholder="e.g. The Last Horizon" value={form.title} onChange={set('title')} /></label>
          <label className="field"><span>Genre</span><select value={form.genre} onChange={set('genre')}>{GENRES.map((genre) => <option key={genre} value={genre}>{label(genre)}</option>)}</select></label>
          <label className="field"><span>Release year</span><input type="number" min="1888" max="2100" value={form.releaseYear} onChange={set('releaseYear')} /></label>
          <label className="field"><span>Duration (minutes)</span><input type="number" min="1" value={form.durationMinutes} onChange={set('durationMinutes')} /></label>
          <label className="field"><span>Vibe rating</span><input type="number" min="0" max="10" step="0.1" value={form.rating} onChange={set('rating')} /></label>
          <label className="field"><span>Director</span><input placeholder="Director name" value={form.director} onChange={set('director')} /></label>
          <label className="field"><span>Cast</span><input placeholder="Names separated by commas" value={form.cast} onChange={set('cast')} /></label>
          <label className="field full"><span>Poster image URL</span><input type="url" placeholder="https://..." value={form.thumbnailUrl} onChange={set('thumbnailUrl')} /></label>
          <label className="field full"><span>Synopsis</span><textarea rows="4" placeholder="Tell viewers what makes this story worth watching..." value={form.description} onChange={set('description')} /></label>
          <div className="form-actions full"><button className="button button-primary" disabled={busy}>{busy ? 'Adding title...' : '＋ Add to library'}</button><span>Fields marked * are required.</span></div>
        </form>}
        {msg && <div className="admin-message"><span>ⓘ</span>{msg}</div>}
      </section>

      <section className="admin-panel catalog-panel">
        <div className="panel-heading"><div><span className="section-kicker">LIBRARY</span><h2>Movie catalog <span className="sub-count">{movies.length}</span></h2></div><button className="button button-glass small" onClick={refresh}>↻ Refresh</button></div>
        <div className="catalog-table-wrap"><table className="catalog-table"><thead><tr><th>Title</th><th>Genre</th><th>Year</th><th>Encoding status</th><th>Video file</th></tr></thead><tbody>
          {movies.map((movie) => <tr key={movie.id}>
            <td><div className="table-title">{movie.thumbnailUrl ? <img src={movie.thumbnailUrl} alt="" /> : <span className="table-placeholder">V</span>}<strong>{movie.title}</strong></div></td>
            <td>{label(movie.genre || 'DRAMA')}</td><td>{movie.releaseYear || '—'}</td>
            <td><span className={`status-pill ${movie.videoStatus === 'READY' ? 'ready' : movie.videoStatus === 'FAILED' ? 'failed' : 'pending'}`}><i />{movie.videoStatus || 'PENDING'}</span></td>
            <td><label className="upload-button">{movie.videoStatus === 'PENDING' ? '↑ Upload video' : '↻ Replace'}<input type="file" accept="video/*" hidden onChange={(event) => { upload(movie.id, event.target.files[0]); event.target.value = '' }} /></label>{progress[movie.id] != null && progress[movie.id] < 100 && <div className="progress-track"><i style={{ width: `${progress[movie.id]}%` }} /></div>}</td>
          </tr>)}
          {!movies.length && <tr><td colSpan="5" className="table-empty">No titles yet. Add your first movie above.</td></tr>}
        </tbody></table></div>
      </section>
    </main>
  )
}
