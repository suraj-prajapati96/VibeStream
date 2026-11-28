# Netflix frontend

React 18 + Vite client for the four Spring Boot services.

    npm install
    npm run dev      # http://localhost:5173

Start MySQL, Kafka, Redis (docker compose up -d) and all four services first.
The Vite dev server proxies /api/v1/movies -> 8081, /api/v1/videos -> 8082,
/api/v1/stream -> 8084, so no CORS setup is needed in development.

## Watch party (added)
Needs watch-party-service on :8085 (and Redis). New code lives in `src/party/`.
- "Watch party" in the top bar, or "Watch together" on a READY movie, opens the lobby (host or join with a code).
- Open the app in two browser windows (use `http://localhost:5173` in both) to try host and guest.
- Vite proxies `/api/v1/rooms` and `/ws` to :8085. The service only allows the origin `http://localhost:5173`.
- Refreshing the page inside a party puts you back in your seat (kept in sessionStorage).
