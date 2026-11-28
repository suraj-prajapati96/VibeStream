import { useCallback, useEffect, useRef, useState } from 'react'
import Hls from 'hls.js'
import { getStream } from '../api'

const DRIFT_SEEK = 0.3 // seconds: hard seek beyond this
const DRIFT_NUDGE = 0.08 // seconds: gentle playbackRate nudge beyond this

/**
 * HLS player driven by the room's playback state.
 * Guests follow the state (no controls). The host's real player is the source:
 * its play / pause / seek events are sent as commands.
 */
export default function PartyPlayer({ movieId, playback, isHost, offsetRef, onControl }) {
  const video = useRef(null)
  const [error, setError] = useState('')
  const [loaded, setLoaded] = useState(false)
  const [countdown, setCountdown] = useState(0)
  const [blocked, setBlocked] = useState(false)
  const [muted, setMuted] = useState(false)

  const playbackRef = useRef(playback)
  const hostRef = useRef(isHost)
  const quietUntil = useRef(0) // ignore the host's own media events caused by our code
  const hostWaiting = useRef(false) // host is waiting for a countdown to end
  const hostApplied = useRef(false) // host has applied the first snapshot
  playbackRef.current = playback
  hostRef.current = isHost

  useEffect(() => {
    let hls
    let cancelled = false
    setLoaded(false)
    getStream(movieId)
      .then(({ streamingURL }) => {
        if (cancelled) return
        const el = video.current
        const onMeta = () => setLoaded(true)
        el.addEventListener('loadedmetadata', onMeta, { once: true })
        if (Hls.isSupported()) {
          hls = new Hls()
          hls.loadSource(streamingURL)
          hls.attachMedia(el)
          hls.on(Hls.Events.ERROR, (_, d) => d.fatal && setError('Playback failed. The stream could not be loaded.'))
        } else if (el.canPlayType('application/vnd.apple.mpegurl')) {
          el.src = streamingURL
        } else {
          setError('This browser cannot play HLS video.')
        }
      })
      .catch(() => setError('No stream found yet. Encoding may still be running.'))
    return () => { cancelled = true; hls && hls.destroy() }
  }, [movieId])

  const quiet = () => { quietUntil.current = Date.now() + 800 }

  const sync = useCallback(() => {
    const v = video.current
    const s = playbackRef.current
    if (!v || !loaded || !s) return
    const now = Date.now() + offsetRef.current
    const target = (s.status === 'PLAYING' ? s.positionMs + Math.max(0, now - s.updatedAt) : s.positionMs) / 1000
    const countdownMs = s.status === 'PLAYING' ? s.updatedAt - now : 0
    setCountdown(countdownMs > 0 ? Math.ceil(countdownMs / 1000) : 0)

    if (hostRef.current) {
      // The host is the authority: never overrule their own player, except for the first snapshot and countdowns.
      if (countdownMs > 0) {
        hostWaiting.current = true
        if (!v.paused) { quiet(); v.pause() }
      } else if (hostWaiting.current) {
        hostWaiting.current = false
        quiet(); v.play().catch(() => setBlocked(true))
      } else if (!hostApplied.current) {
        hostApplied.current = true
        quiet()
        v.currentTime = target
        if (s.status === 'PLAYING') v.play().catch(() => setBlocked(true))
      }
      return
    }

    if (s.status === 'PAUSED' || countdownMs > 0) {
      if (!v.paused) v.pause()
      if (Math.abs(v.currentTime - target) > 0.5) v.currentTime = target
      v.playbackRate = 1
      return
    }
    const drift = v.currentTime - target
    if (Math.abs(drift) > DRIFT_SEEK) v.currentTime = target
    else v.playbackRate = drift > DRIFT_NUDGE ? 0.95 : drift < -DRIFT_NUDGE ? 1.05 : 1
    if (v.paused) v.play().then(() => setBlocked(false)).catch(() => setBlocked(true))
  }, [loaded, offsetRef])

  // react to every state change, fire exactly when a countdown ends, and re-check drift 4x a second
  useEffect(() => {
    sync()
    const s = playback
    let timer
    if (s && s.status === 'PLAYING') {
      const wait = s.updatedAt - (Date.now() + offsetRef.current)
      if (wait > 0) timer = setTimeout(sync, wait + 5)
    }
    return () => clearTimeout(timer)
  }, [playback, sync, offsetRef])
  useEffect(() => {
    const id = setInterval(sync, 250)
    return () => clearInterval(id)
  }, [sync])

  const hostEvent = (action) => {
    const v = video.current
    if (!hostRef.current || !v || Date.now() < quietUntil.current) return
    if (action === 'PAUSE' && v.ended) return
    onControl({ action, positionMs: Math.round(v.currentTime * 1000) })
  }

  const startWithCountdown = () => {
    const v = video.current
    onControl({ action: 'PLAY', positionMs: Math.round((v ? v.currentTime : 0) * 1000), delayMs: 5000 })
  }

  const toggleMute = () => { const v = video.current; v.muted = !v.muted; setMuted(v.muted) }
  const fullscreen = () => { const stage = video.current?.parentElement; stage && stage.requestFullscreen && stage.requestFullscreen() }

  if (error) return <p className="party-error">{error}</p>

  return (
    <>
      <video
        ref={video}
        className="party-video"
        controls={isHost}
        playsInline
        disablePictureInPicture={!isHost}
        onPlay={() => hostEvent('PLAY')}
        onPause={() => hostEvent('PAUSE')}
        onSeeked={() => hostEvent('SEEK')}
      />
      {!loaded && <div className="stage-overlay"><span className="spinner" /> Loading the screen…</div>}
      {loaded && countdown > 0 && <div className="stage-overlay countdown"><strong>{countdown}</strong><span>The show starts together</span></div>}
      {loaded && isHost && playback?.status === 'PAUSED' && (
        <button className="start-show" onClick={startWithCountdown}>▶ Start the show · 5 s countdown</button>
      )}
      {blocked && (
        <button className="stage-overlay tap" onClick={() => { setBlocked(false); sync() }}>Tap to join playback</button>
      )}
      {!isHost && loaded && (
        <div className="guest-controls">
          <button onClick={toggleMute} aria-label={muted ? 'Unmute' : 'Mute'}>{muted ? '🔇' : '🔊'}</button>
          <button onClick={fullscreen} aria-label="Fullscreen">⛶</button>
        </div>
      )}
    </>
  )
}
