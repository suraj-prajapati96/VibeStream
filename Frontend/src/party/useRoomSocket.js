import { useCallback, useEffect, useRef, useState } from 'react'
import { Client } from '@stomp/stompjs'
import { getChat, getRoom } from './partyApi'

/**
 * One STOMP connection per room. Returns live room state, chat, floating reactions,
 * connection status and the server-clock offset used by the synced player.
 * status: connecting | live | offline | closed | kicked
 */
export function useRoomSocket({ roomId, token, memberId, initialRoom }) {
  const [room, setRoom] = useState(initialRoom)
  const [chat, setChat] = useState([])
  const [reactions, setReactions] = useState([])
  const [status, setStatus] = useState('connecting')
  const [notice, setNotice] = useState('')
  const offsetRef = useRef(0) // serverTime - localTime, in ms
  const clientRef = useRef(null)

  useEffect(() => {
    let best = Infinity
    const client = new Client({
      brokerURL: `${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/ws`,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 3000,
      onConnect: () => {
        setStatus('live')
        best = Infinity

        client.subscribe(`/topic/room/${roomId}`, (msg) => handle(JSON.parse(msg.body)))
        client.subscribe('/user/queue/errors', (msg) => setNotice(JSON.parse(msg.body).error))
        client.subscribe('/user/queue/time', (msg) => {
          const { clientSentAt, serverTime } = JSON.parse(msg.body)
          const now = Date.now()
          const rtt = now - clientSentAt
          if (rtt < best) { best = rtt; offsetRef.current = serverTime + rtt / 2 - now } // keep the fastest sample
        })

        let pings = 0
        const ping = () => {
          if (pings++ >= 6 || !client.connected) return
          client.publish({ destination: '/app/time', body: JSON.stringify({ clientSentAt: Date.now() }) })
          setTimeout(ping, 250)
        }
        ping()

        // snapshot after subscribing so no event is missed in between
        Promise.all([getRoom(roomId, token), getChat(roomId, token)])
          .then(([snapshot, history]) => {
            setRoom(snapshot)
            setChat((prev) => {
              const ids = new Set(history.map((m) => m.id))
              return [...history, ...prev.filter((m) => !ids.has(m.id))]
            })
          })
          .catch((e) => { if (e.status === 404 || e.status === 403) { setStatus('closed'); client.deactivate() } })
      },
      onWebSocketClose: () => setStatus((s) => (s === 'closed' || s === 'kicked' ? s : 'offline')),
      onStompError: (frame) => {
        const message = frame.headers.message || ''
        if (/not found|not in this room|invalid|expired/i.test(message)) {
          setStatus('closed')
          client.deactivate()
        } else {
          setNotice(message || 'Connection error')
        }
      },
    })

    function handle(ev) {
      switch (ev.type) {
        case 'STATE': setRoom((r) => ({ ...r, playback: ev.data })); break
        case 'MEMBERS': setRoom(ev.data); break
        case 'CHAT': setChat((c) => (c.some((m) => m.id === ev.data.id) ? c : [...c, ev.data])); break
        case 'SYSTEM': setChat((c) => [...c, { id: `sys-${ev.serverTime}-${Math.random()}`, system: true, text: ev.data.text }]); break
        case 'REACTION': {
          const id = `${ev.serverTime}-${Math.random()}`
          setReactions((r) => [...r, { id, emoji: ev.data.emoji, name: ev.data.name, x: 8 + Math.random() * 84 }])
          setTimeout(() => setReactions((r) => r.filter((x) => x.id !== id)), 2800)
          break
        }
        case 'KICKED':
          if (ev.data.memberId === memberId) { setStatus('kicked'); client.deactivate() }
          break
        case 'ROOM_CLOSED': setStatus('closed'); client.deactivate(); break
        default: break
      }
    }

    clientRef.current = client
    client.activate()
    return () => { client.deactivate() }
  }, [roomId, token, memberId])

  const publish = useCallback((destination, body) => {
    const c = clientRef.current
    if (c && c.connected) c.publish({ destination: `/app/room/${roomId}/${destination}`, body: JSON.stringify(body) })
  }, [roomId])

  const actions = {
    control: (cmd) => publish('control', cmd),
    chat: (text) => publish('chat', { text }),
    react: (emoji) => publish('reaction', { emoji }),
    ready: (ready) => publish('ready', { ready }),
  }
  const clearNotice = useCallback(() => setNotice(''), [])
  return { room, chat, reactions, status, notice, clearNotice, offsetRef, actions }
}
