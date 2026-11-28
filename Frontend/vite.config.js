import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// The Spring services have no CORS config, so the dev server proxies
// each API prefix to the right service. The browser only talks to :5173.
export default defineConfig({
  plugins: [react()],
  server: {
    proxy: {
      '/api/v1/movies': 'http://localhost:8081', // content-service
      '/api/v1/videos': 'http://localhost:8082', // video-service
      '/api/v1/stream': 'http://localhost:8084', // streaming-service
      '/api/v1/rooms': 'http://localhost:8085', // watch-party-service (REST)
      '/ws': { target: 'http://localhost:8085', ws: true }, // watch-party-service (WebSocket)
    },
  },
})
