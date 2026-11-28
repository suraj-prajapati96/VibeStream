import { useEffect, useRef, useState } from 'react'
import './party.css'
import PartyPlayer from './PartyPlayer'
import { useRoomSocket } from './useRoomSocket'
import { avatarOf, closeRoom, kickMember, leaveRoom, REACTIONS } from './partyApi'

const STATUS_LABEL = { connecting: 'Connecting…', live: 'Live', offline: 'Reconnecting…', closed: 'Closed', kicked: 'Removed' }

export default function PartyRoom({ session, movie, onExit }) {
  const { roomId, token, memberId } = session
  const { room, chat, reactions, status, notice, clearNotice, offsetRef, actions } =
    useRoomSocket({ roomId, token, memberId, initialRoom: session.room })
  const [entered, setEntered] = useState(false)
  const [text, setText] = useState('')
  const [copied, setCopied] = useState(false)
  const logRef = useRef(null)

  const me = room.members.find((m) => m.id === memberId)
  const isHost = room.hostId === memberId
  const ended = status === 'closed' || status === 'kicked'

  useEffect(() => {
    const el = logRef.current
    if (el) el.scrollTop = el.scrollHeight
  }, [chat])

  useEffect(() => {
    if (!notice) return
    const t = setTimeout(clearNotice, 4000)
    return () => clearTimeout(t)
  }, [notice, clearNotice])

  const send = (e) => {
    e.preventDefault()
    const t = text.trim()
    if (!t) return
    actions.chat(t)
    setText('')
  }

  const copyCode = async () => {
    try { await navigator.clipboard.writeText(room.inviteCode); setCopied(true); setTimeout(() => setCopied(false), 1500) } catch { /* clipboard blocked */ }
  }

  const leave = async () => { try { await leaveRoom(roomId, token) } catch { /* already gone */ } onExit() }
  const endParty = async () => {
    if (!window.confirm('End the party for everyone?')) return
    try { await closeRoom(roomId, token) } catch { /* already gone */ }
    onExit()
  }

  return (
    <div className="theatre">
      <header className="theatre-bar">
        <button className="button button-glass small" onClick={leave}>← Leave</button>
        <div className="theatre-title">
          <span className="eyebrow"><span className="live-dot" /> WATCH PARTY</span>
          <h1>{movie.title}</h1>
        </div>
        <button className="code-chip" onClick={copyCode} title="Copy invite code">
          <span>Invite code</span><b>{room.inviteCode}</b><em>{copied ? 'Copied' : 'Copy'}</em>
        </button>
        <span className={`conn conn-${status}`}><i />{STATUS_LABEL[status]}</span>
        {isHost && <button className="button button-glass small danger" onClick={endParty}>End party</button>}
      </header>

      <div className="theatre-body">
        <section className="stage-col">
          <div className="stage">
            <div className="stage-glow" />
            {entered ? (
              <PartyPlayer movieId={room.movieId} playback={room.playback} isHost={isHost} offsetRef={offsetRef} onControl={actions.control} />
            ) : (
              <div className="enter-gate">
                <h2>Your seat is ready</h2>
                <p>{isHost ? 'You are the host: you control play, pause and seek for everyone.' : 'The host controls playback. Sit back, chat and react.'}</p>
                <button className="button button-primary" onClick={() => setEntered(true)}>Enter the theatre</button>
              </div>
            )}
            <div className="reaction-layer" aria-hidden="true">
              {reactions.map((r) => <span key={r.id} className="float-emoji" style={{ left: `${r.x}%` }}>{r.emoji}<small>{r.name}</small></span>)}
            </div>
          </div>

          <div className="reaction-bar">
            {REACTIONS.map((e) => <button key={e} onClick={() => actions.react(e)} aria-label={`React ${e}`}>{e}</button>)}
            {!isHost && me && (
              <button className={`ready-btn ${me.ready ? 'on' : ''}`} onClick={() => actions.ready(!me.ready)}>
                {me.ready ? '✓ Ready' : 'I’m ready'}
              </button>
            )}
          </div>

          <ol className="seats">
            {Array.from({ length: room.maxMembers }, (_, i) => {
              const m = room.members[i]
              if (!m) return <li key={`empty-${i}`} className="seat empty"><span className="seat-avatar">+</span><span className="seat-name">Empty seat</span></li>
              return (
                <li key={m.id} className={`seat ${m.connected ? '' : 'away'} ${m.id === memberId ? 'me' : ''}`}>
                  <span className="seat-avatar">
                    {avatarOf(m.avatar)}
                    {m.id === room.hostId && <b className="crown" title="Host">♛</b>}
                    {m.ready && m.id !== room.hostId && <b className="tick" title="Ready">✓</b>}
                  </span>
                  <span className="seat-name">{m.id === memberId ? `${m.name} (you)` : m.name}</span>
                  {isHost && m.id !== memberId && (
                    <button className="kick" onClick={() => kickMember(roomId, m.id, token).catch(() => {})} aria-label={`Remove ${m.name}`}>Remove</button>
                  )}
                </li>
              )
            })}
          </ol>
        </section>

        <aside className="chat">
          <div className="chat-head">Chat <span>{room.members.length}/{room.maxMembers} here</span></div>
          <div className="chat-log" ref={logRef}>
            {chat.length === 0 && <p className="chat-empty">No messages yet. Say hi to the room.</p>}
            {chat.map((m) => m.system
              ? <p key={m.id} className="chat-system">{m.text}</p>
              : (
                <div key={m.id} className={`chat-msg ${m.memberId === memberId ? 'mine' : ''}`}>
                  <span className="chat-avatar">{avatarOf(m.avatar)}</span>
                  <div><strong>{m.name}</strong><p>{m.text}</p></div>
                </div>
              ))}
          </div>
          {notice && <div className="chat-notice">{notice}</div>}
          <form className="chat-form" onSubmit={send}>
            <input value={text} onChange={(e) => setText(e.target.value)} maxLength={500} placeholder="Message the room…" aria-label="Chat message" />
            <button className="button button-primary small" disabled={!text.trim() || status !== 'live'}>Send</button>
          </form>
        </aside>
      </div>

      {ended && (
        <div className="modal-backdrop">
          <div className="party-ended">
            <h2>{status === 'kicked' ? 'You were removed from the party' : 'The party has ended'}</h2>
            <p>{status === 'kicked' ? 'The host removed you from this room.' : 'The host closed the room, or it expired.'}</p>
            <button className="button button-primary" onClick={onExit}>Back to VibeStream</button>
          </div>
        </div>
      )}
    </div>
  )
}
