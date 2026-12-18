// 시작점: index.html 의 <div id="root"> 안에 App 을 그린다
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import './index.css'
import App from './App.jsx'

createRoot(document.getElementById('root')).render(
  // StrictMode: 개발 중에만 실수(정리하지 않은 타이머 등)를 찾으려고 일부 코드를 두 번 실행해 본다. 완성본에는 영향 없음
  <StrictMode>
    <App />
  </StrictMode>,
)
