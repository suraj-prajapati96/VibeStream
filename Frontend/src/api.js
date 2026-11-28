export const GENRES = ['ACTION','COMEDY','DRAMA','HORROR','THRILLER','ROMANCE','DOCUMENTARY','ANIMATION','SCI_FI']
export const label = (g) => g.replace('_', '-').toLowerCase().replace(/^./, (c) => c.toUpperCase())

async function json(res) {
  if (!res.ok) throw new Error((await res.text()) || res.statusText)
  return res.json()
}

const post = (url, body) =>
  fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) }).then(json)

export const getMovies = () => fetch('/api/v1/movies').then(json)
export const searchMovies = (t) => fetch(`/api/v1/movies/search?title=${encodeURIComponent(t)}`).then(json)
export const addMovie = (m) => post('/api/v1/movies', m)
export const getStream = (id) => fetch(`/api/v1/stream/${id}`).then(json)

// XHR (not fetch) so we get upload progress for large files.
export function uploadVideo(movieId, file, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest()
    xhr.open('POST', `/api/v1/videos/upload/${movieId}`)
    xhr.upload.onprogress = (e) => e.lengthComputable && onProgress(Math.round((e.loaded / e.total) * 100))
    xhr.onload = () => (xhr.status < 300 ? resolve(xhr.responseText) : reject(new Error(xhr.responseText || xhr.statusText)))
    xhr.onerror = () => reject(new Error('Network error. Is video-service running on 8082?'))
    const form = new FormData()
    form.append('file', file)
    xhr.send(form)
  })
}
