// REST client for watch-party-service (proxied by Vite: /api/v1/rooms -> :8085)
export const SESSION_KEY = 'vibestream.party'
export const AVATARS = ['🦊', '🐼', '🦉', '🐙', '🦄', '🐲']
export const avatarOf = (id) => AVATARS[(parseInt(String(id).replace('avatar-', ''), 10) || 1) - 1] || AVATARS[0]
export const REACTIONS = ['🍿', '😂', '😱', '😍', '👏', '🔥', '😢', '❤️']

const auth = (token) => ({ Authorization: `Bearer ${token}` })
const jsonHeaders = { 'Content-Type': 'application/json' }

async function call(url, options) {
  let res
  try { res = await fetch(url, options) } catch { throw new Error('Cannot reach the watch-party service on port 8085.') }
  if (!res.ok) {
    let message = res.statusText
    try { message = (await res.json()).error || message } catch { /* not JSON */ }
    const err = new Error(message)
    err.status = res.status
    throw err
  }
  return res.status === 204 ? null : res.json()
}

export const createRoom = (body) => call('/api/v1/rooms', { method: 'POST', headers: jsonHeaders, body: JSON.stringify(body) })
export const joinRoom = (body) => call('/api/v1/rooms/join', { method: 'POST', headers: jsonHeaders, body: JSON.stringify(body) })
export const getRoom = (id, token) => call(`/api/v1/rooms/${id}`, { headers: auth(token) })
export const getChat = (id, token) => call(`/api/v1/rooms/${id}/chat`, { headers: auth(token) })
export const leaveRoom = (id, token) => call(`/api/v1/rooms/${id}/leave`, { method: 'POST', headers: auth(token) })
export const closeRoom = (id, token) => call(`/api/v1/rooms/${id}`, { method: 'DELETE', headers: auth(token) })
export const kickMember = (id, memberId, token) => call(`/api/v1/rooms/${id}/members/${memberId}`, { method: 'DELETE', headers: auth(token) })
export const getMovie = (id) => call(`/api/v1/movies/${id}`)
