import { useEffect, useRef, useState } from 'react'
import Hls from 'hls.js'
import { getStream } from './api'

export default function Player({ movieId }) {
  const video = useRef(null)
  const [error, setError] = useState('')

  useEffect(() => {
    let hls
    let cancelled = false
    getStream(movieId)
      .then(({ streamingURL }) => {
        if (cancelled) return
        const el = video.current
        if (Hls.isSupported()) {
          hls = new Hls()
          hls.loadSource(streamingURL)
          hls.attachMedia(el)
          hls.on(Hls.Events.ERROR, (_, d) => d.fatal && setError('Playback failed. The stream could not be loaded.'))
        } else if (el.canPlayType('application/vnd.apple.mpegurl')) {
          el.src = streamingURL // Safari plays HLS natively
        } else {
          setError('This browser cannot play HLS video.')
        }
      })
      .catch(() => setError('No stream found yet. Encoding may still be running.'))
    return () => { cancelled = true; hls && hls.destroy() }
  }, [movieId])

  return error ? <p className="notice">{error}</p> : <video ref={video} className="player" controls autoPlay />
}
