import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

const member = process.env.MEMBER_URL ?? 'http://127.0.0.1:18081';
const commerce = process.env.COMMERCE_URL ?? 'http://127.0.0.1:18082';

// 브라우저는 개발 서버만 호출하고, 개발 서버가 백엔드로 전달한다. 그래서 백엔드에 CORS 설정이 필요 없다.
export default defineConfig({
  plugins: [react()],
  server: {
    host: '127.0.0.1',
    proxy: { '/api/v1/members': member, '/api/v1': commerce },
  },
});
