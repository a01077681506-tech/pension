import { useEffect, useState } from 'react'
import { api, logout, LoginRequiredError } from './api.js'
import LoginForm from './LoginForm.jsx'

// 뼈대 단계: 로그인 → 내 이름과 볼 수 있는 숙소 목록. 지도·호실은 다음 단계부터 옮긴다
export default function App() {
  // me: undefined = 아직 확인 중, null = 로그인 안 됨, 객체 = 로그인한 사람
  const [me, setMe] = useState(undefined)
  const [places, setPlaces] = useState([])
  const [error, setError] = useState('')

  // useEffect(..., []): 화면이 처음 그려진 뒤 한 번 실행. 이미 로그인돼 있는지(세션 쿠키) 서버에 물어본다
  useEffect(() => {
    api('GET', '/api/me').then(setMe).catch(handleError)
  }, [])

  // 로그인한 사람이 바뀔 때마다 숙소 목록을 불러온다
  useEffect(() => {
    if (me) api('GET', '/api/places').then(setPlaces).catch(handleError)
  }, [me])

  function handleError(e) {
    if (e instanceof LoginRequiredError) setMe(null)   // 로그인 화면으로
    else setError(e.message)
  }

  async function handleLogout() {
    try {
      await logout()
    } catch (e) {
      handleError(e)
      return
    }
    setMe(null)
    setPlaces([])
  }

  if (me === undefined) return <p className="center">불러오는 중…</p>
  if (me === null) return <LoginForm onLogin={setMe} />

  return (
    <div className="card">
      <h1>안녕하세요, {me.displayName}님</h1>
      <p className="muted">역할: {ROLE_NAMES[me.role]}</p>
      {error && <p className="error">{error}</p>}

      <h2>숙소 {places.length}곳</h2>
      <ul>
        {/* 목록을 그릴 때 key: React 가 어느 줄이 어느 숙소인지 알아보는 이름표 */}
        {places.map(p => <li key={p.id}>{p.name} <span className="muted">(호실 {p.roomCount}개)</span></li>)}
      </ul>

      <button onClick={handleLogout}>로그아웃</button>
    </div>
  )
}

const ROLE_NAMES = { ADMIN: '관리자', CLEANER: '청소부', PART_TIMER: '알바' }
