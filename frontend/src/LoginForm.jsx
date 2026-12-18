import { useState } from 'react'
import { login } from './api.js'

/** 로그인 칸. 성공하면 onLogin(내 정보) 를 부른다 */
export default function LoginForm({ onLogin }) {
  // useState: 화면이 기억할 값. 값을 바꾸면(set...) React 가 이 부분을 다시 그린다
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event) {
    event.preventDefault()   // 폼의 기본 동작(페이지 새로고침)을 막고 JS 로 보낸다
    setBusy(true)
    setError('')
    try {
      onLogin(await login(username, password))
    } catch (e) {
      setError(e.message)
      setPassword('')   // 틀렸으면 비밀번호 칸을 비운다
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="card" onSubmit={handleSubmit}>
      <h1>청소 현황 지도</h1>
      <input placeholder="아이디" autoComplete="username" value={username}
             onChange={e => setUsername(e.target.value)} required />
      <input placeholder="비밀번호" type="password" autoComplete="current-password" value={password}
             onChange={e => setPassword(e.target.value)} required />
      {/* {조건 && 화면}: 조건이 참일 때만 그린다. 글자는 React 가 알아서 안전하게(XSS 방지) 넣는다 */}
      {error && <p className="error">{error}</p>}
      <button disabled={busy}>{busy ? '로그인 중…' : '로그인'}</button>
    </form>
  )
}
