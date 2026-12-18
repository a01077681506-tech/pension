// 서버 요청은 전부 이 파일의 api() 를 거친다 (기존 app.js 의 api() 와 같은 규칙)
//  - POST·PUT·DELETE 에는 CSRF 토큰(X-XSRF-TOKEN 헤더)을 붙인다
//  - 401(로그인 필요)은 LoginRequiredError 로 알린다 → App 이 로그인 화면을 보여 준다
//  - 그 밖의 실패는 서버가 보낸 한국어 메시지 { "message": ... } 로 Error 를 던진다

/** 로그인이 안 됐거나 풀렸을 때 */
export class LoginRequiredError extends Error {
  constructor() {
    super('로그인이 필요합니다.')
  }
}

const OFFLINE_MESSAGE = '서버에 연결할 수 없습니다. 인터넷 연결을 확인해 주세요.'

export async function api(method, url, body) {
  const headers = body ? { 'Content-Type': 'application/json' } : {}
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = await csrfToken()

  const response = await send(url, { method, headers, body: body ? JSON.stringify(body) : undefined })
  return readResponse(response)
}

/** 로그인. 서버(Spring Security)는 폼 형식(username=..&password=..)을 받는다. 성공하면 내 정보(/api/me 와 같은 모양)를 돌려준다 */
export async function login(username, password) {
  const response = await send('/api/login', {
    method: 'POST',
    headers: { 'X-XSRF-TOKEN': await csrfToken() },
    body: new URLSearchParams({ username, password }),
  })
  // 로그인 실패도 401 이지만, 이때는 "로그인 화면으로"가 아니라 서버 메시지(틀림·잠김)를 보여 줘야 한다
  if (response.status === 401) throw new Error(await messageOf(response))
  return readResponse(response)
}

export async function logout() {
  await api('POST', '/api/logout')
}

// ---------------- 내부 도우미 ----------------

async function send(url, options) {
  try {
    return await fetch(url, options)
  } catch {
    // fetch 는 서버에 닿지도 못했을 때 영어 오류(Failed to fetch)를 던진다 → 한국어로
    throw new Error(OFFLINE_MESSAGE)
  }
}

async function readResponse(response) {
  if (response.status === 401) throw new LoginRequiredError()
  if (!response.ok) throw new Error(await messageOf(response))
  return response.status === 204 ? null : response.json()
}

async function messageOf(response) {
  try {
    return (await response.json()).message || `요청에 실패했습니다. (${response.status})`
  } catch {
    return `요청에 실패했습니다. (${response.status})`   // JSON 이 아닌 응답
  }
}

/** CSRF 토큰. 쿠키에 아직 없으면 /api/csrf 를 한 번 불러서 받아 온다 */
async function csrfToken() {
  if (!readCookie('XSRF-TOKEN')) await send('/api/csrf')
  return readCookie('XSRF-TOKEN') || ''
}

function readCookie(name) {
  const found = document.cookie.split('; ').find(c => c.startsWith(name + '='))
  return found ? decodeURIComponent(found.substring(name.length + 1)) : null
}
