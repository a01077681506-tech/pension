import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

// Vite 설정 (https://vite.dev/config/)
export default defineConfig({
  plugins: [react()],

  // 완성본이 놓일 주소: http://localhost:8080/react/
  // 지금 쓰는 화면(/index.html)과 나란히 두려고 /react/ 아래에 둔다. 전부 옮기면 / 로 바꾼다
  base: '/react/',

  build: {
    // `npm run build` 결과를 Spring 이 내보내는 static 폴더로 바로 넣는다 → 서버는 하나만 켜면 된다
    outDir: '../src/main/resources/static/react',
    emptyOutDir: true,   // 빌드할 때마다 옛 결과를 지우고 새로 넣는다
  },

  server: {
    // 개발할 때(`npm run dev`, http://localhost:5173/react/)는 /api 요청을 Spring(8080)에 대신 전달한다.
    // 브라우저 입장에서는 화면과 API 가 같은 주소(5173)라서 로그인 쿠키·CSRF 쿠키가 그대로 통한다
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
