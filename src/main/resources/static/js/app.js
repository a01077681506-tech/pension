// 여러 함수에서 함께 쓰는 지도 객체
let map;
let searchMarker;   // 검색한 위치에 찍는 핀 (하나만 유지)
let me;             // 지금 로그인한 사람 { id, username, displayName, role }

// 페이지가 열리면 실행되는 시작 함수
async function start() {
  // 0) 누가 로그인했는지 묻는다. 로그인하지 않았으면 api() 가 로그인 화면으로 보낸다
  // 1) 서버에 설정값(V-World 키)을 물어본다
  let config;
  try {
    me = await api('GET', '/api/me');
    config = await api('GET', '/api/config');
  } catch (error) {
    if (error.message !== LOGIN_REDIRECT) alert(error.message);
    return;
  }
  setupAccount();

  if (!config.vworldKey) {
    alert('V-World API 키가 설정되지 않았습니다. application-local.properties 를 확인하세요.');
    return;
  }

  createMap(config.vworldKey);
  setupSearch();
  setupDrawing();
  setupProgress();

  // 상태 종류(청소 전, 연박...)를 먼저 받아야 호실 색을 칠할 수 있다
  try {
    statusTypes = await api('GET', '/api/status-types');
  } catch (error) {
    alert(error.message);
    return;
  }
  await setupPlaces();   // 숙소 목록을 받아 마지막으로 보던 숙소를 연다
  connectLive();         // 다른 사람이 바꾼 것을 실시간으로 받는다
}

// ---------------- 지도 ----------------
const MAX_ZOOM = 22;   // 최대 확대 단계 (19 까지는 실제 그림, 20~22 는 19단계 그림을 늘린 것)

function createMap(vworldKey) {
  // 'map' 이라는 id 의 div 에, 대한민국 중심 좌표로 [위도, 경도], 줌 레벨(클수록 확대)
  map = L.map('map', { maxZoom: MAX_ZOOM }).setView([36.5, 127.8], 7);

  // 배경지도(타일) 레이어
  // 지도는 작은 사각형 그림(타일) 수백 장을 이어 붙여 만든다.
  // {z}=줌, {x}/{y}=타일 위치 → Leaflet 이 화면에 맞게 자동으로 채워 넣는다
  const vworld = (layer, ext) => L.tileLayer(
    `https://api.vworld.kr/req/wmts/1.0.0/${vworldKey}/${layer}/{z}/{y}/{x}.${ext}`,
    {
      minZoom: 6,
      maxZoom: MAX_ZOOM,
      // V-World 는 19단계 그림까지만 있다. 그보다 더 확대하면
      // 19단계 그림을 늘려서 보여준다 (조금 흐려지지만 네모를 정밀하게 그릴 수 있다)
      maxNativeZoom: 19,
      attribution: '&copy; <a href="https://www.vworld.kr">V-World</a>',
    }
  );

  const baseMap = vworld('Base', 'png');          // 일반 지도
  const satellite = vworld('Satellite', 'jpeg');  // 위성 사진
  const hybrid = vworld('Hybrid', 'png');         // 위성 위에 얹는 도로·지명 글자

  baseMap.addTo(map);

  // 오른쪽 위 레이어 전환 버튼
  L.control.layers(
    { '일반 지도': baseMap, '위성 지도': L.layerGroup([satellite, hybrid]) }
  ).addTo(map);

  // 지도를 누르면 열려 있던 검색 결과 목록을 닫는다
  map.on('click', hideResults);
}

// ---------------- 검색 ----------------
const form = document.getElementById('search-form');
const input = document.getElementById('search-input');
const resultList = document.getElementById('search-results');

function setupSearch() {
  // submit: 검색 버튼 클릭 또는 엔터 키
  form.addEventListener('submit', async (event) => {
    event.preventDefault();   // form 의 기본 동작(페이지 새로고침)을 막는다

    const query = input.value.trim();
    if (query.length < 2) return;

    showMessage('검색 중...');
    try {
      // encodeURIComponent: 한글·공백을 주소에 넣을 수 있는 형태로 바꾼다
      const results = await api('GET', '/api/search?q=' + encodeURIComponent(query));
      showResults(results);
    } catch (error) {
      console.error(error);
      if (error.message !== LOGIN_REDIRECT) showMessage('검색 중 오류가 발생했습니다.');
    }
  });

  // ESC 키로 결과 닫기
  input.addEventListener('keydown', (event) => {
    if (event.key === 'Escape') hideResults();
  });
}

function showResults(results) {
  resultList.innerHTML = '';

  if (results.length === 0) {
    showMessage('검색 결과가 없습니다.');
    return;
  }

  for (const r of results) {
    const li = document.createElement('li');

    // innerHTML 대신 textContent 를 쓰는 이유:
    // 외부에서 온 글자에 <script> 같은 코드가 섞여 있어도 실행되지 않고 "글자"로만 보이게 하려고 (XSS 방지)
    const kind = document.createElement('span');
    kind.className = 'kind';
    kind.textContent = r.kind;

    const title = document.createElement('span');
    title.textContent = r.title;

    const sub = document.createElement('div');
    sub.className = 'sub';
    sub.textContent = r.subtitle;

    li.append(kind, title, sub);
    li.addEventListener('click', () => goTo(r));
    resultList.appendChild(li);
  }
  resultList.hidden = false;
}

function showMessage(text) {
  resultList.innerHTML = '';
  const li = document.createElement('li');
  li.className = 'empty';
  li.textContent = text;
  resultList.appendChild(li);
  resultList.hidden = false;
}

function hideResults() {
  resultList.hidden = true;
}

// 선택한 결과 위치로 이동하고 핀을 찍는다
function goTo(result) {
  hideResults();
  input.blur();   // 휴대폰에서 키보드를 내린다

  map.setView([result.lat, result.lng], 19);   // 19: 실제 지도 그림이 있는 가장 가까운 단계

  if (searchMarker) searchMarker.remove();
  searchMarker = L.marker([result.lat, result.lng])
    .addTo(map)
    .bindPopup(`<b>${escapeHtml(result.title)}</b><br>${escapeHtml(result.subtitle)}`)
    .openPopup();
}

// ---------------- 서버 API 도우미 ----------------
// 모든 서버 요청을 이 함수 하나로 보낸다.
//  - 성공하면 응답 JSON 을 돌려주고 (204 처럼 내용이 없으면 null)
//  - 실패하면 서버가 보낸 한국어 메시지로 오류를 던진다 → 호출한 쪽에서 alert 로 보여주면 끝
const LOGIN_REDIRECT = '로그인 화면으로 이동';   // 이 오류는 사용자에게 따로 알리지 않는다

async function api(method, url, body) {
  const headers = body ? { 'Content-Type': 'application/json' } : {};

  let response;
  try {
    // 상태를 바꾸는 요청(POST·PUT·DELETE)에는 CSRF 토큰을 붙인다 (SecurityConfig 설명 참고)
    if (method !== 'GET') {
      if (!readCookie('XSRF-TOKEN')) await fetch('/api/csrf');   // 아직 없으면 먼저 받아 온다
      headers['X-XSRF-TOKEN'] = readCookie('XSRF-TOKEN') || '';
    }
    response = await fetch(url, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    // fetch 는 서버에 닿지도 못했을 때(인터넷 끊김·서버 꺼짐) 영어 오류(Failed to fetch)를 던진다 → 한국어로
    throw new Error('서버에 연결할 수 없습니다. 인터넷 연결을 확인해 주세요.');
  }

  // 401 = 로그인이 안 됐거나 풀렸다 (서버가 다시 켜졌거나 오래 쓰지 않아 세션이 끝난 경우)
  if (response.status === 401) {
    location.href = '/login.html';
    throw new Error(LOGIN_REDIRECT);
  }

  if (!response.ok) {
    let message = `요청에 실패했습니다. (${response.status})`;
    try { message = (await response.json()).message || message; } catch { /* JSON 이 아니면 기본 메시지 */ }
    throw new Error(message);
  }
  return response.status === 204 ? null : response.json();
}

/** 쿠키에서 값 하나 꺼내기 */
function readCookie(name) {
  const found = document.cookie.split('; ').find(c => c.startsWith(name + '='));
  return found ? decodeURIComponent(found.substring(name.length + 1)) : null;
}

// ---------------- 계정 ----------------
const ROLE_NAMES = { ADMIN: '관리자', CLEANER: '청소부', PART_TIMER: '알바' };

// 관리자인가? (버튼을 숨길지 정할 때만 쓴다. 진짜 권한 검사는 서버가 한다 - 화면은 고쳐서 보낼 수 있으므로)
function isAdmin() {
  return me?.role === 'ADMIN';
}

function setupAccount() {
  document.getElementById('me-name').textContent = `${me.displayName} (${ROLE_NAMES[me.role] || me.role})`;
  setupMyPassword();
  setupHistory();
  if (isAdmin()) setupAccounts();
  document.getElementById('logout').addEventListener('click', async () => {
    try {
      await api('POST', '/api/logout');
    } catch (error) {
      if (error.message === LOGIN_REDIRECT) return;   // 이미 로그인이 풀려 있었다
    }
    location.href = '/login.html';
  });
}

// ---------------- 계정 관리 (관리자) ----------------
//   우리 팀 계정: 대표 관리자(마스터가 만듦, 바꿀 수 없음) · 공동 관리자 · 청소부 · 알바
let accounts = [];          // [{ id, username, displayName, role, locked, placeIds, teamRoot, me }]
let editingAccount = null;  // 수정 중인 계정 (null 이면 새로 만들기)

const accountsDialog = document.getElementById('accounts-dialog');
const accountList = document.getElementById('worker-list');
const accountForm = document.getElementById('worker-form');
const roleSelect = document.getElementById('worker-role');

function setupAccounts() {
  const openButton = document.getElementById('accounts-button');
  openButton.hidden = false;
  openButton.addEventListener('click', openAccounts);
  document.getElementById('accounts-close').addEventListener('click', () => accountsDialog.close());
  document.getElementById('worker-add').addEventListener('click', () => openAccountForm(null));
  document.getElementById('worker-cancel').addEventListener('click', () => { accountForm.hidden = true; });
  // 관리자는 팀 숙소를 모두 보므로 배정 칸이 필요 없다
  roleSelect.addEventListener('change', () => {
    document.getElementById('worker-places-field').hidden = roleSelect.value === 'ADMIN';
  });
  accountForm.addEventListener('submit', (event) => {
    event.preventDefault();
    saveAccount();
  });
}

async function openAccounts() {
  accountForm.hidden = true;
  accountsDialog.showModal();   // showModal: 창 뒤의 화면은 누를 수 없게 막는다
  await loadAccounts();
}

async function loadAccounts() {
  try {
    accounts = await api('GET', '/api/accounts');
    renderAccounts();
  } catch (error) {
    if (error.message !== LOGIN_REDIRECT) alert(error.message);
  }
}

function renderAccounts() {
  accountList.innerHTML = '';
  for (const a of accounts) {
    const item = document.createElement('li');
    if (a.locked) item.classList.add('locked');

    const info = document.createElement('div');
    const roleText = a.teamRoot ? '대표 관리자' : ROLE_NAMES[a.role];
    info.textContent = `${a.locked ? '🔒 ' : ''}${a.displayName} (${a.username}) · ${roleText}${a.me ? ' · 나' : ''}`;
    if (a.role !== 'ADMIN') {
      const placeNames = a.placeIds.map(id => places.find(p => p.id === id)?.name).filter(Boolean);
      const sub = document.createElement('small');
      sub.textContent = placeNames.length ? `숙소: ${placeNames.join(', ')}` : '배정된 숙소 없음';
      info.append(document.createElement('br'), sub);
    }
    item.append(info);

    // 대표 관리자와 나 자신은 여기서 바꾸지 않는다 (서버도 막는다)
    if (!a.teamRoot && !a.me) {
      const buttons = document.createElement('div');
      buttons.className = 'room-actions';
      buttons.append(makeButton('수정', () => openAccountForm(a)));
      // 알바는 초기화할 때마다 잠기므로 자주 푼다 → 삭제 옆의 토글로 한 번에
      if (a.role !== 'PART_TIMER') {
        buttons.append(a.locked
          ? makeButton('잠금 해제', () => accountAction(a, 'unlock'), 'primary')
          : makeButton('잠금', () => accountAction(a, 'lock')));
      }
      buttons.append(
        makeButton('비밀번호 변경', () => setAccountPassword(a)),
        makeButton('삭제', () => deleteAccount(a), 'danger'),
      );
      if (a.role === 'PART_TIMER') buttons.append(makeLockToggle(a));
      item.append(buttons);
    }
    accountList.append(item);
  }
}

// 계정 추가·수정 양식을 연다 (account 가 null 이면 새로 만들기)
function openAccountForm(account) {
  editingAccount = account;
  document.getElementById('worker-form-title').textContent = account ? `${account.displayName} 수정` : '새 계정';

  const usernameInput = document.getElementById('worker-username');
  usernameInput.value = account?.username ?? '';
  usernameInput.disabled = account !== null;   // 아이디는 만든 뒤 바꿀 수 없다
  document.getElementById('worker-name').value = account?.displayName ?? '';

  const passwordInput = document.getElementById('worker-password');
  passwordInput.value = '';
  passwordInput.required = account === null;
  document.getElementById('worker-password-row').hidden = account !== null;

  // 역할: 관리자는 바꿀 수 없고, 청소부·알바는 서로만 바꿀 수 있다
  roleSelect.value = account?.role ?? 'CLEANER';
  roleSelect.disabled = account?.role === 'ADMIN';
  roleSelect.querySelector('option[value=ADMIN]').disabled = account !== null && account.role !== 'ADMIN';
  document.getElementById('worker-places-field').hidden = roleSelect.value === 'ADMIN';

  // 우리 팀 숙소마다 체크 상자 하나
  const box = document.getElementById('worker-places');
  box.innerHTML = '';
  if (places.length === 0) box.textContent = '숙소가 없습니다. 먼저 숙소를 만들어 주세요.';
  for (const p of places) {
    const label = document.createElement('label');
    const check = document.createElement('input');
    check.type = 'checkbox';
    check.value = p.id;
    check.checked = account?.placeIds.includes(p.id) ?? false;
    label.append(check, ' ' + p.name);
    box.append(label);
  }
  accountForm.hidden = false;
  (account ? document.getElementById('worker-name') : usernameInput).focus();
}

async function saveAccount() {
  const body = {
    username: document.getElementById('worker-username').value.trim(),
    displayName: document.getElementById('worker-name').value.trim(),
    role: roleSelect.value,
    password: document.getElementById('worker-password').value,
    placeIds: [...document.querySelectorAll('#worker-places input:checked')].map(c => Number(c.value)),
  };
  try {
    if (editingAccount) {
      await api('PUT', `/api/accounts/${editingAccount.id}`, body);
    } else {
      const created = await api('POST', '/api/accounts', body);
      alert(`${created.displayName} 계정을 만들었습니다.\n아이디: ${created.username}\n비밀번호: 방금 정한 비밀번호`);
    }
    accountForm.hidden = true;
    await loadAccounts();
  } catch (error) {
    alert(error.message);   // 양식은 그대로 두어 고쳐서 다시 저장할 수 있게
  }
}

// 잠김/풀림 스위치. 저장에 실패하면 스위치도 원래대로 되돌린다
function makeLockToggle(account) {
  const label = document.createElement('label');
  label.className = 'lock-toggle';
  const check = document.createElement('input');
  check.type = 'checkbox';
  check.checked = !account.locked;   // 켜짐 = 풀림(로그인 가능)
  const text = document.createElement('span');
  const paint = () => { text.textContent = check.checked ? '풀림' : '잠김'; };
  paint();
  check.addEventListener('change', async () => {
    paint();
    check.disabled = true;
    try {
      await api('POST', `/api/accounts/${account.id}/${check.checked ? 'unlock' : 'lock'}`);
      await loadAccounts();
    } catch (error) {
      check.checked = !check.checked;
      paint();
      alert(error.message);
    } finally {
      check.disabled = false;
    }
  });
  label.append(check, text);
  return label;
}

async function accountAction(account, action) {
  try {
    await api('POST', `/api/accounts/${account.id}/${action}`);
    await loadAccounts();
  } catch (error) {
    alert(error.message);
  }
}

// 비밀번호를 잊었을 때: 관리자가 새로 정해 준다
async function setAccountPassword(account) {
  const password = prompt(`${account.displayName}의 새 비밀번호를 입력하세요 (4자 이상)`);
  if (password === null) return;
  try {
    await api('PUT', `/api/accounts/${account.id}/password`, { password });
    alert(`${account.displayName}의 비밀번호를 바꿨습니다.`);
  } catch (error) {
    alert(error.message);
  }
}

async function deleteAccount(account) {
  if (!confirm(`${account.displayName} (${account.username}) 계정을 삭제할까요?\n상태 변경 이력에는 이름이 남습니다.`)) return;
  try {
    await api('DELETE', `/api/accounts/${account.id}`);
    await loadAccounts();
  } catch (error) {
    alert(error.message);
  }
}

// ---------------- 내 비밀번호 바꾸기 (누구나) ----------------
function setupMyPassword() {
  const dialog = document.getElementById('my-password-dialog');
  const form = document.getElementById('my-password-form');
  document.getElementById('my-password-button').addEventListener('click', () => {
    form.reset();
    dialog.showModal();
  });
  document.getElementById('my-password-cancel').addEventListener('click', () => dialog.close());
  form.addEventListener('submit', async (event) => {
    event.preventDefault();
    const newPassword = document.getElementById('my-new').value;
    if (newPassword !== document.getElementById('my-new2').value) {
      alert('새 비밀번호가 서로 다릅니다.');
      return;
    }
    try {
      await api('PUT', '/api/me/password', { currentPassword: document.getElementById('my-current').value, newPassword });
      dialog.close();
      alert('비밀번호를 바꿨습니다. 다음 로그인부터 새 비밀번호를 쓰세요.');
    } catch (error) {
      if (error.message !== LOGIN_REDIRECT) alert(error.message);
    }
  });
}

// ---------------- 숙소 ----------------
const LAST_PLACE_KEY = 'mapdashboard.lastPlaceId';   // 마지막으로 보던 숙소를 브라우저에 기억해 두는 이름표

let places = [];            // 서버에서 받은 숙소 목록 [{ id, name, roomCount }]
let currentPlaceId = null;  // 지금 보고 있는 숙소

const placeSelect = document.getElementById('place-select');
const placeFitButton = document.getElementById('place-fit');
const placeResetButton = document.getElementById('place-reset');
const placeAddButton = document.getElementById('place-add');
const placeRenameButton = document.getElementById('place-rename');
const placeDeleteButton = document.getElementById('place-delete');

async function setupPlaces() {
  placeSelect.addEventListener('change', () => selectPlace(Number(placeSelect.value)));
  placeFitButton.addEventListener('click', fitToRooms);
  placeResetButton.addEventListener('click', resetPlaceStatus);
  placeAddButton.addEventListener('click', createPlace);
  placeRenameButton.addEventListener('click', renamePlace);
  placeDeleteButton.addEventListener('click', deletePlace);

  // 청소부·알바에게는 관리자용 버튼을 아예 보여 주지 않는다 (눌러 봐야 서버가 403 으로 거절)
  if (!isAdmin()) {
    for (const button of [placeResetButton, placeAddButton, placeRenameButton, placeDeleteButton, drawButton]) {
      button.hidden = true;
    }
  }

  // localStorage: 브라우저에 작은 값을 저장해 두는 곳. 창을 닫았다 열어도 남아 있다
  const lastId = Number(localStorage.getItem(LAST_PLACE_KEY));
  await loadPlaces(lastId);
}

// 서버에서 숙소 목록을 받아 선택 상자를 채우고, preferredId 숙소(없으면 첫 번째)를 연다
async function loadPlaces(preferredId) {
  try {
    places = await api('GET', '/api/places');
  } catch (error) {
    alert(error.message);
    return;
  }
  renderPlaceSelect();

  const target = places.find(p => p.id === preferredId) ?? places[0];
  await selectPlace(target ? target.id : null);
}

function renderPlaceSelect() {
  placeSelect.innerHTML = '';
  if (places.length === 0) {
    const text = isAdmin() ? '숙소가 없습니다. ＋ 숙소로 만들어 주세요' : '배정된 숙소가 없습니다. 관리자에게 문의해 주세요';
    placeSelect.append(new Option(text, ''));
  }
  for (const p of places) {
    // new Option(보이는 글자, 값): textContent 로 들어가므로 XSS 걱정 없음
    placeSelect.append(new Option(`${p.name} (${p.roomCount})`, p.id));
  }
  placeSelect.value = currentPlaceId ?? '';
}

// 숙소를 바꾼다: 지도 위 호실을 지우고, 새 숙소의 호실을 불러와 그 위치로 이동
// keepView: 지도 위치를 그대로 둔다 (실시간 연결이 다시 붙어 새로 불러올 때)
async function selectPlace(placeId, { keepView = false } = {}) {
  currentPlaceId = placeId;
  placeSelect.value = placeId ?? '';
  clearRoomsFromMap();

  const hasPlace = placeId !== null;
  placeFitButton.disabled = !hasPlace;
  placeResetButton.disabled = !hasPlace;
  placeRenameButton.disabled = !hasPlace;
  placeDeleteButton.disabled = !hasPlace;
  updateProgress();
  if (!hasPlace) return;

  localStorage.setItem(LAST_PLACE_KEY, placeId);

  try {
    const list = await api('GET', `/api/places/${placeId}/rooms`);
    for (const data of list) {
      addRoomToMap(data, L.rectangle(toLatLngBounds(data)));
    }
    updateProgress();
    if (!keepView) fitToRooms();
  } catch (error) {
    if (error.message !== LOGIN_REDIRECT) alert(error.message);
  }
}

// 숙소 전체 초기화: 청소 중·완료 → 청소 전 (연박·작업 제외는 그대로)
async function resetPlaceStatus() {
  const place = currentPlace();
  if (!confirm(`'${place.name}'의 청소 중·청소 완료 호실을 모두 '청소 전'으로 바꿀까요?\n(연박·작업 제외는 그대로 둡니다)\n\n청소부·알바는 모두 로그아웃되고, 알바 계정은 잠깁니다.`)) return;
  try {
    const result = await api('POST', `/api/places/${place.id}/status-reset`);
    await selectPlace(place.id);   // 바뀐 상태를 다시 불러온다
    const lockedText = result.lockedPartTimers > 0 ? `\n알바 계정 ${result.lockedPartTimers}개를 잠갔습니다. (계정 관리에서 풀 수 있습니다)` : '';
    alert(`${result.changed}개 호실을 초기화했습니다.\n청소부·알바를 모두 로그아웃시켰습니다.${lockedText}`);
  } catch (error) {
    alert(error.message);
  }
}

async function createPlace() {
  const name = askName('새 숙소 이름을 입력하세요 (예: 운악채)', '');
  if (name === null) return;
  try {
    const created = await api('POST', '/api/places', { name });
    await loadPlaces(created.id);   // 목록을 새로 받고 방금 만든 숙소를 연다
    alert(`'${created.name}' 숙소를 만들었습니다.\n검색으로 위치를 찾은 뒤 "＋ 호실 그리기"로 호실을 그려 주세요.`);
  } catch (error) {
    alert(error.message);
  }
}

async function renamePlace() {
  const place = currentPlace();
  const name = askName('숙소 이름을 입력하세요', place.name);
  if (name === null) return;
  try {
    const updated = await api('PUT', `/api/places/${place.id}`, { name });
    place.name = updated.name;
    renderPlaceSelect();
  } catch (error) {
    alert(error.message);
  }
}

async function deletePlace() {
  const place = currentPlace();
  if (!confirm(`'${place.name}' 숙소를 삭제할까요?`)) return;
  try {
    await api('DELETE', `/api/places/${place.id}`);
    currentPlaceId = null;
    await loadPlaces(null);
  } catch (error) {
    alert(error.message);   // 호실이 남아 있으면 서버가 거절 메시지를 보낸다
  }
}

function currentPlace() {
  return places.find(p => p.id === currentPlaceId);
}

// 호실 개수가 바뀌었을 때 선택 상자의 "(3)" 숫자를 갱신
function changeRoomCount(delta) {
  const place = currentPlace();
  if (!place) return;
  place.roomCount += delta;
  renderPlaceSelect();
}

// 이 숙소의 호실이 전부 화면에 들어오게 지도를 맞춘다
function fitToRooms() {
  if (rooms.length === 0) return;
  const group = L.featureGroup(rooms.map(r => r.layer));
  map.fitBounds(group.getBounds(), { padding: [40, 40], maxZoom: 20 });
}

// ---------------- 청소 상태 ----------------
//   statusTypes: 서버에서 받은 상태 종류 [{ id, name, color, category, sortOrder, isDefault }]
//   category: TODO(해야 함) / IN_PROGRESS(하는 중) / DONE(끝남) / SKIP(안 해도 됨: 연박·작업 제외)
let statusTypes = [];

function statusById(id) {
  return statusTypes.find(s => s.id === id);
}

// 진행률 패널 (지도 왼쪽 아래): "운악채  3 / 5 완료 (60%)" + 상태별 개수
let progressBox;

function setupProgress() {
  // L.Control: Leaflet 지도 위에 고정되어 떠 있는 상자를 만드는 방법
  const ProgressControl = L.Control.extend({
    onAdd() {
      progressBox = L.DomUtil.create('div', 'progress-box');
      L.DomEvent.disableClickPropagation(progressBox);
      return progressBox;
    },
  });
  new ProgressControl({ position: 'bottomleft' }).addTo(map);
}

function updateProgress() {
  if (!progressBox) return;
  progressBox.innerHTML = '';
  if (currentPlaceId === null || rooms.length === 0) {
    progressBox.hidden = true;
    return;
  }
  progressBox.hidden = false;

  // 상태별 개수 세기
  const counts = new Map();
  for (const room of rooms) counts.set(room.statusTypeId, (counts.get(room.statusTypeId) ?? 0) + 1);

  // 진행률: 완료(DONE) ÷ (전체 − 안 해도 됨(SKIP))
  let done = 0, skip = 0;
  for (const room of rooms) {
    const category = statusById(room.statusTypeId)?.category;
    if (category === 'DONE') done++;
    if (category === 'SKIP') skip++;
  }
  const target = rooms.length - skip;
  const percent = target === 0 ? 100 : Math.round(done / target * 100);

  const head = document.createElement('div');
  head.className = 'progress-head';
  head.textContent = `완료 ${done} / ${target}  (${percent}%)`;

  const bar = document.createElement('div');
  bar.className = 'progress-bar';
  const fill = document.createElement('div');
  fill.style.width = percent + '%';
  bar.append(fill);

  const legend = document.createElement('div');
  legend.className = 'progress-legend';
  for (const s of statusTypes) {
    const item = document.createElement('span');
    const dot = document.createElement('i');
    dot.style.background = s.color;
    item.append(dot, `${s.name} ${counts.get(s.id) ?? 0}`);
    legend.append(item);
  }

  progressBox.append(head, bar, legend);
}

// ---------------- 그림판: 호실 ----------------
//   rooms 의 한 칸: { id, name, statusTypeId, statusUntil, layer }   (id 는 DB 가 매긴 번호)
//   layer = 지도 위 네모 도형 (위치·크기는 layer.getBounds() 로 꺼낸다)
const rooms = [];

const MIN_DRAW_ZOOM = 17;   // 너무 멀리서 그리면 네모가 부정확해진다
const DRAWING_STYLE = { color: '#2563eb', weight: 2, fillColor: '#3b82f6', fillOpacity: 0.3 };   // 그리는 중 모양

const drawButton = document.getElementById('draw-button');
const hint = document.getElementById('hint');
const hintText = document.getElementById('hint-text');
const hintButton = document.getElementById('hint-button');
let hintAction = null;   // 안내 띠 버튼을 눌렀을 때 할 일

function setupDrawing() {
  // Geoman 기본 툴바는 버튼이 너무 많아서 쓰지 않고, 우리 버튼 하나로 그리기만 켠다
  map.pm.setGlobalOptions({
    snappable: true,       // 다른 호실 모서리에 "착" 붙게 → 옆 호실과 딱 맞게 그리기 쉬움
    snapDistance: 15,
    pathOptions: DRAWING_STYLE,
    templineStyle: { color: '#2563eb' },
    hintlineStyle: { color: '#2563eb', dashArray: '5,5' },
  });

  // 지도 위에 떠 있는 버튼을 눌렀을 때, 그 클릭이 아래 지도로 전달되지 않게 막는다
  // (안 막으면 "그리기 시작" 버튼 클릭이 곧바로 첫 모서리 클릭으로 처리될 수 있다)
  L.DomEvent.disableClickPropagation(drawButton);
  L.DomEvent.disableClickPropagation(hint);

  drawButton.addEventListener('click', startDrawing);
  hintButton.addEventListener('click', () => hintAction && hintAction());

  // 네모 하나를 다 그리면 Geoman 이 'pm:create' 이벤트를 알려준다
  map.on('pm:create', async (event) => {
    stopDrawing();
    const layer = event.layer;

    const name = askName('호실 이름을 입력하세요 (예: 101호, 별채)', '');
    if (name === null) {
      layer.remove();   // 이름 입력을 취소하면 방금 그린 네모도 지운다
      return;
    }

    try {
      const saved = await api('POST', `/api/places/${currentPlaceId}/rooms`, { name, ...toBoundsBody(layer) });
      if (rooms.some(r => r.id === saved.id)) {
        layer.remove();   // 실시간 알림이 응답보다 먼저 와서 이미 그려졌다 (개수도 그쪽에서 셌다)
      } else {
        addRoomToMap(saved, layer);
        changeRoomCount(+1);
      }
      updateProgress();
    } catch (error) {
      layer.remove();   // 저장에 실패하면 화면에서도 지워서 "저장된 것처럼 보이는" 착각을 막는다
      alert(error.message);
    }
  });
}

function startDrawing() {
  if (currentPlaceId === null) {
    alert('먼저 위쪽 "＋ 숙소"로 숙소를 만들어 주세요.');
    return;
  }
  if (map.getZoom() < MIN_DRAW_ZOOM) {
    alert('호실을 그리려면 지도를 더 확대해 주세요.');
    return;
  }
  map.closePopup();
  // 사각형 그리기 모드: 첫 모서리를 누르고 → 반대쪽 모서리를 누르면 완성
  map.pm.enableDraw('Rectangle', { tooltips: false });
  showHint('지도에서 네모의 두 모서리를 차례로 눌러 주세요.', '취소', stopDrawing);
}

function stopDrawing() {
  map.pm.disableDraw();
  hideHint();
}

// 서버에 저장된 호실(data)을 지도 위 네모(layer)와 묶어서 관리 목록에 넣는다
function addRoomToMap(data, layer) {
  const room = { id: data.id, name: data.name, layer };
  rooms.push(room);

  if (!map.hasLayer(layer)) layer.addTo(map);

  // permanent: 마우스를 올리지 않아도 항상 이름표가 보이게
  layer.bindTooltip('', { permanent: true, direction: 'center', className: 'room-label' });
  applyRoomData(room, data);

  // 네모를 누르면 관리 메뉴(팝업)를 연다
  layer.on('click', (event) => {
    L.DomEvent.stopPropagation(event);   // 아래 지도까지 클릭이 전달되지 않게
    openRoomPopup(room, event.latlng);
  });
}

// 서버가 돌려준 최신 호실 정보로 화면(색·이름표)을 맞춘다
function applyRoomData(room, data) {
  room.name = data.name;
  room.statusTypeId = data.statusTypeId;
  room.statusUntil = data.statusUntil;   // "2026-12-18" 또는 null

  const color = statusById(room.statusTypeId)?.color ?? '#9ca3af';
  room.layer.setStyle({ color, weight: 2, fillColor: color, fillOpacity: 0.45 });

  // 이름표: "101호" + 종료일이 있으면 "~12/18"
  const until = room.statusUntil ? `<br><small>~${formatShortDate(room.statusUntil)}</small>` : '';
  room.layer.setTooltipContent(escapeHtml(room.name) + until);
}

// 지도에서 호실 하나 빼기. 이미 없으면 false (두 번 빼지 않게)
function removeRoomFromMap(id) {
  const i = rooms.findIndex(r => r.id === id);
  if (i < 0) return false;
  rooms[i].layer.remove();
  rooms.splice(i, 1);
  return true;
}

function clearRoomsFromMap() {
  for (const room of rooms) room.layer.remove();
  rooms.length = 0;
}

function openRoomPopup(room, latlng) {
  const box = document.createElement('div');
  box.className = 'room-popup';

  const title = document.createElement('div');
  title.className = 'room-title';
  title.textContent = room.name;

  const current = document.createElement('div');
  current.className = 'room-current';
  const s = statusById(room.statusTypeId);
  current.textContent = `현재: ${s?.name ?? '?'}` + (room.statusUntil ? ` (~${formatShortDate(room.statusUntil)})` : '');

  // 상태 버튼들: 상태 종류마다 하나씩, 그 상태의 색으로
  const statusRow = document.createElement('div');
  statusRow.className = 'status-buttons';
  const dateRow = document.createElement('div');   // SKIP 상태를 고르면 종료일 입력이 여기 나타난다
  dateRow.className = 'status-date';
  dateRow.hidden = true;

  for (const type of statusTypes) {
    const button = makeButton(type.name, () => {
      if (type.category === 'SKIP') {
        showUntilInput(room, type, dateRow);
      } else {
        changeRoomStatus(room, type.id, null);
      }
    });
    button.style.borderColor = type.color;
    if (type.id === room.statusTypeId) {
      button.classList.add('active');
      button.style.background = type.color;
    }
    statusRow.append(button);
  }

  box.append(title, current, statusRow, dateRow);

  // 누가 언제 바꿨는지 (누구나)
  const historyRow = document.createElement('div');
  historyRow.className = 'room-actions';
  historyRow.append(makeButton('이력', () => openHistory(room)));
  box.append(historyRow);

  // 호실 이름·모양·삭제는 관리자만
  if (isAdmin()) {
    const actions = document.createElement('div');
    actions.className = 'room-actions';
    actions.append(
      makeButton('이름 변경', () => renameRoom(room)),
      makeButton('모양 수정', () => editRoomShape(room)),
      makeButton('삭제', () => deleteRoom(room), 'danger'),
    );
    box.append(actions);
  }

  L.popup({ maxWidth: 320 }).setLatLng(latlng).setContent(box).openOn(map);
}

// 연박·작업 제외처럼 SKIP 상태를 골랐을 때: 종료일을 고르게 한다
function showUntilInput(room, type, dateRow) {
  dateRow.innerHTML = '';
  dateRow.hidden = false;

  const label = document.createElement('label');
  label.textContent = `${type.name} 종료일 (이날 '청소 전'으로 돌아감)`;

  const input = document.createElement('input');
  input.type = 'date';
  input.min = isoDate(addDays(new Date(), 1));             // 내일부터 고를 수 있음
  input.value = room.statusUntil ?? isoDate(addDays(new Date(), 1));

  const buttons = document.createElement('div');
  buttons.className = 'room-actions';
  buttons.append(
    makeButton('적용', () => {
      if (!input.value) { alert('날짜를 골라 주세요.'); return; }
      changeRoomStatus(room, type.id, input.value);
    }),
    makeButton('종료일 없이', () => changeRoomStatus(room, type.id, null)),
  );

  dateRow.append(label, input, buttons);
}

async function changeRoomStatus(room, statusTypeId, until) {
  map.closePopup();
  try {
    const saved = await api('PUT', `/api/rooms/${room.id}/status`, { statusTypeId, until });
    applyRoomData(room, saved);
    updateProgress();
  } catch (error) {
    alert(error.message);
  }
}

async function renameRoom(room) {
  map.closePopup();
  const name = askName('호실 이름을 입력하세요', room.name);
  if (name === null) return;
  try {
    const saved = await api('PUT', `/api/rooms/${room.id}`, { name, ...toBoundsBody(room.layer) });
    applyRoomData(room, saved);
  } catch (error) {
    alert(error.message);
  }
}

function editRoomShape(room) {
  map.closePopup();
  const before = room.layer.getBounds();   // 저장 실패하면 되돌릴 원래 위치

  // 모서리 점을 끌어 크기 조절, 가운데를 끌어 이동
  room.layer.pm.enable({ allowSelfIntersection: false });
  showHint('모서리를 끌어 크기를, 가운데를 끌어 위치를 바꾸세요.', '완료', async () => {
    room.layer.pm.disable();
    hideHint();
    try {
      await api('PUT', `/api/rooms/${room.id}`, { name: room.name, ...toBoundsBody(room.layer) });
    } catch (error) {
      room.layer.setBounds(before);   // 서버에 저장 못 했으면 화면도 원래대로
      alert(error.message);
    }
  });
}

async function deleteRoom(room) {
  map.closePopup();
  if (!confirm(`'${room.name}' 호실을 삭제할까요?`)) return;
  try {
    await api('DELETE', `/api/rooms/${room.id}`);
    if (removeRoomFromMap(room.id)) changeRoomCount(-1);   // 실시간 알림이 먼저 지웠으면 아무것도 안 함
    updateProgress();
  } catch (error) {
    alert(error.message);
  }
}

// ---------------- 호실 상태 이력 ----------------
const REASON_NAMES = { RESET: '초기화', AUTO_EXPIRE: '자동 복귀' };   // MANUAL(직접 변경)은 따로 적지 않는다

function setupHistory() {
  document.getElementById('history-close').addEventListener('click', () => document.getElementById('history-dialog').close());
}

async function openHistory(room) {
  map.closePopup();
  const dialog = document.getElementById('history-dialog');
  const list = document.getElementById('history-list');
  document.getElementById('history-title').textContent = `${room.name} 이력`;
  list.innerHTML = '';
  dialog.showModal();
  try {
    const items = await api('GET', `/api/rooms/${room.id}/status-history`);
    if (items.length === 0) {
      const empty = document.createElement('li');
      empty.textContent = '아직 바뀐 기록이 없습니다.';
      list.append(empty);
    }
    for (const h of items) list.append(historyItem(h));
  } catch (error) {
    dialog.close();
    if (error.message !== LOGIN_REDIRECT) alert(error.message);
  }
}

// 한 줄: "12월 17일 오후 2:03  김청소   청소 전 → 청소 완료"
function historyItem(h) {
  const li = document.createElement('li');

  const when = document.createElement('small');
  // new Date(서버 시각) → 이 기기의 시간대(한국)로 표시. toISOString()(UTC) 은 쓰지 않는다
  when.textContent = new Date(h.changedAt).toLocaleString('ko-KR', { month: 'long', day: 'numeric', hour: 'numeric', minute: '2-digit' });

  const who = document.createElement('b');
  who.textContent = h.changedByName ?? (h.reason === 'AUTO_EXPIRE' ? '자동' : '(삭제된 계정)');

  const what = document.createElement('div');
  const from = statusById(h.fromStatusId)?.name ?? '-';
  const to = statusById(h.toStatusId);
  const dot = document.createElement('i');            // 바뀐 상태의 색 동그라미
  dot.style.background = to?.color ?? '#9ca3af';
  const until = h.until ? ` (~${formatShortDate(h.until)})` : '';
  const reason = REASON_NAMES[h.reason] ? ` · ${REASON_NAMES[h.reason]}` : '';
  what.append(dot, ` ${from} → ${to?.name ?? '?'}${until}${reason}`);

  li.append(when, ' ', who, what);
  return li;
}

// ---------------- 실시간 반영 (SSE) ----------------
//   서버와 연결 하나(EventSource)를 열어 두면, 다른 사람이 호실을 바꿀 때 서버가 바로 알려 준다.
//   연결이 끊기면 브라우저가 알아서 다시 연결한다. 다시 붙으면 끊긴 사이 놓친 변경을 따라잡으려고 한 번 새로 불러온다.
let liveSource = null;
let liveConnectedOnce = false;

function connectLive() {
  liveSource = new EventSource('/api/events');

  liveSource.addEventListener('hello', () => {
    if (liveConnectedOnce && currentPlaceId !== null) selectPlace(currentPlaceId, { keepView: true });
    liveConnectedOnce = true;
  });
  liveSource.addEventListener('room-created', (e) => onLiveRoom(JSON.parse(e.data), true));
  liveSource.addEventListener('room-updated', (e) => onLiveRoom(JSON.parse(e.data), false));
  liveSource.addEventListener('room-deleted', (e) => onLiveRoomDeleted(JSON.parse(e.data)));

  liveSource.addEventListener('error', async () => {
    // 로그인이 풀렸는지(계정 잠김 등) 확인: 401 이면 api() 가 로그인 화면으로 보낸다
    try { await api('GET', '/api/me'); } catch { return; }
    // 로그인은 살아 있는데 브라우저가 다시 연결을 포기했으면 잠시 뒤 직접 다시 연다
    if (liveSource.readyState === EventSource.CLOSED) setTimeout(connectLive, 5000);
  });
}

function onLiveRoom(data, created) {
  const existing = rooms.find(r => r.id === data.id);
  // 새 호실이면 숙소 선택 상자의 개수 (지금 보는 숙소가 아니어도)
  if (created && !existing) {
    const place = places.find(p => p.id === data.placeId);
    if (place) { place.roomCount += 1; renderPlaceSelect(); }
  }
  if (data.placeId !== currentPlaceId) return;   // 지금 보고 있는 숙소만 지도에 반영

  if (existing) {
    applyRoomData(existing, data);
    // 내가 그 호실 모양을 고치는 중이면 위치는 건드리지 않는다
    if (!existing.layer.pm?.enabled()) existing.layer.setBounds(toLatLngBounds(data));
  } else {
    addRoomToMap(data, L.rectangle(toLatLngBounds(data)));
  }
  updateProgress();
}

function onLiveRoomDeleted(data) {
  if (data.placeId === currentPlaceId) {
    if (removeRoomFromMap(data.id)) {
      map.closePopup();   // 지워진 호실의 메뉴가 열려 있었을 수 있다
      changeRoomCount(-1);
    }
    updateProgress();
  } else {
    const place = places.find(p => p.id === data.placeId);
    if (place) { place.roomCount -= 1; renderPlaceSelect(); }
  }
}

// ---------------- 공통 도우미 ----------------

// 지도 위 네모 → 서버에 보낼 좌표 4개
function toBoundsBody(layer) {
  const b = layer.getBounds();
  return { south: b.getSouth(), west: b.getWest(), north: b.getNorth(), east: b.getEast() };
}

// 서버에서 받은 좌표 4개 → Leaflet 이 쓰는 네모 범위 [[남, 서], [북, 동]]
function toLatLngBounds(data) {
  return [[data.south, data.west], [data.north, data.east]];
}

// ----- 날짜 도우미 -----
// 주의: toISOString() 은 UTC 기준이라 한국 새벽 시간에 "어제" 날짜가 나올 수 있다 → 내 PC 시간 기준으로 직접 만든다
function isoDate(date) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`;   // "2026-12-18"
}

function addDays(date, days) {
  const copy = new Date(date);
  copy.setDate(copy.getDate() + days);
  return copy;
}

// "2026-12-18" → "12/18"
function formatShortDate(iso) {
  const [, month, day] = iso.split('-');
  return `${Number(month)}/${Number(day)}`;
}

// 이름 입력 창. 취소하면 null, 그 외에는 앞뒤 공백을 뺀 이름
function askName(message, current) {
  while (true) {
    const input = prompt(message, current);
    if (input === null) return null;
    const name = input.trim();
    if (name) return name;
    alert('이름을 입력해 주세요.');
  }
}

function makeButton(text, onClick, extraClass) {
  const button = document.createElement('button');
  button.type = 'button';
  button.textContent = text;
  if (extraClass) button.classList.add(extraClass);
  button.addEventListener('click', onClick);
  return button;
}

function showHint(text, buttonText, action) {
  hintText.textContent = text;
  hintButton.textContent = buttonText;
  hintAction = action;
  hint.hidden = false;
  drawButton.hidden = true;   // 작업 중에는 "그리기" 버튼을 숨긴다
}

function hideHint() {
  hint.hidden = true;
  hintAction = null;
  drawButton.hidden = false;
}

// 팝업·이름표는 HTML 문자열을 받기 때문에, 특수문자를 안전한 글자로 바꿔서 넣는다 (XSS 방지)
function escapeHtml(text) {
  const div = document.createElement('div');
  div.textContent = text ?? '';
  return div.innerHTML;
}

start();
