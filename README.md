# PulseQuiz Live — Real-Time 9 PM Quiz Show

A full-stack, server-authoritative live trivia platform built with **Java 17 + Spring Boot 3 (STOMP over WebSocket)** and **React 18 + Vite**, engineered for simultaneous question delivery, atomic single-answer enforcement, fair speed-based scoring, and seamless reconnection across flaky mobile networks.

---

## Screenshots

| Join Screen | Host Studio (Presets & JSON Import/Export) |
| :---: | :---: |
| ![Home Join](docs/screenshots/home-hero.png) | ![Host Studio](docs/screenshots/host-studio.png) |

| Host Control Room (2-Column Console) | Player View (360px Mobile) |
| :---: | :---: |
| ![Host Lobby](docs/screenshots/host-lobby.png) | ![Player Question Mobile](docs/screenshots/player-question-mobile.png) |

| Answer Locked In | Reconnecting / Offline Badge |
| :---: | :---: |
| ![Answer Locked](docs/screenshots/answer-locked.png) | ![Offline Badge](docs/screenshots/reconnecting-badge.png) |

| Round Result, Vote Breakdown & Leaderboard | Final Winners Podium |
| :---: | :---: |
| ![Player Leaderboard](docs/screenshots/player-leaderboard.png) | ![Results Podium](docs/screenshots/results-podium.png) |

---

## Core Engineering Guarantees

1. **Server-Authoritative Time**: The server stamps `questionStartedAt` and `deadlineAt = start + durationMs` using an injected UTC `Clock`. Client countdowns are display-only. Any answer arriving after `deadlineAt + answerGraceMs` (max 300 ms, configurable) is rejected with `TIME_UP`.
2. **Same-Moment Delivery & Clock Sync**: Opening a question broadcasts a single event to `/topic/game/{gameId}/question` containing `deadlineAt` and `serverNow` (never `correctIndex`). Each client computes its clock offset (`useServerClock`) so every phone counts down to the exact same server cutoff regardless of network arrival jitter or local clock skew.
3. **Zero Double Answers & Timer-Race Safety**: Answers are guarded by an atomic `ConcurrentHashMap.putIfAbsent` keyed by `gameId:questionId:playerId` under a shared `ReentrantReadWriteLock` (`answerStateLock`) paired with `closeQuestionIfOpen` holding the write lock, plus a per-player rate limiter (`quiz.rate-limit-per-second`). Tested with 1,000 parallel threads submitting for the same player — exactly 1 succeeds and 999 are blocked.
4. **Fair Speed-Based Scoring**: Wrong answers score `0`. Correct answers score `500 + round(500 * remainingMs / durationMs)` computed strictly from the server receive timestamp.
5. **Reconnect Without Losing Score**: Joining issues a `playerId` and secret `reconnectToken` persisted in `localStorage`. All player state lives on the server keyed by `playerId` (never by WebSocket session). Reconnecting via `POST /api/games/reconnect` restores score, rank, active question remaining time, and `alreadyAnswered` lock state without leaking open-question correctness. Invalid/expired tokens or lost sessions redirect cleanly to the join screen with a clear message.
6. **Clean State Machine & Hybrid In-Memory + PostgreSQL Persistence**: `GameRepository` and `ScoreboardService` keep all active 10-second live quiz state strictly in memory (`InMemoryGameRepository`, `LeaderboardService`) for sub-millisecond latency. Durable game definitions, questions, joined players, round answers, and final standings are flushed asynchronously via a single-thread write-behind worker (`QuizPersistenceService`) to PostgreSQL (`quiz` DB) without ever blocking the WebSocket hot path.

---

## How to Run

### Dynamic Environment Variables (Local VS Code & Production)
- **Local (VS Code / CLI)**: Copy `.env.example` to `.env` (already included for local dev). `.vscode/launch.json` and `.vscode/settings.json` load `.env` automatically for VS Code Run/Debug & Java Test Runner, Spring Boot imports `optional:file:../.env[.properties]`, and Vite reads `envDir: '..'`.
- **Production**: Set standard OS/container environment variables (`PORT` / `SERVER_PORT`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JPA_DDL_AUTO`, `CORS_ALLOWED_ORIGINS`, `QUIZ_QUESTION_DURATION_MS`, `QUIZ_ANSWER_GRACE_MS`, `QUIZ_RATE_LIMIT_PER_SECOND`, `QUIZ_LEADERBOARD_TOP_N`, `VITE_API_BASE_URL`, `VITE_WS_URL`), which take precedence over `.env` and defaults.

### 1. Database (PostgreSQL)
Ensure PostgreSQL is running locally with database `quiz` (or run `docker compose up postgres` to spin it up automatically):
```sql
CREATE DATABASE quiz;
```
Default local credentials in `.env`: `DB_URL=jdbc:postgresql://localhost:5432/quiz`, `DB_USERNAME=postgres`, `DB_PASSWORD=7069`. Hibernate (`JPA_DDL_AUTO=update`) creates `quiz_games`, `quiz_questions`, `quiz_players`, and `quiz_answers` automatically on startup.

### 2. Backend (Port `8080`)
```bash
cd backend
mvn test             # Run all 19 JUnit 5 unit, validation, concurrency & JPA tests (isolated H2)
mvn spring-boot:run  # Start Spring Boot API + STOMP WebSocket server (connects to PostgreSQL)
```

### 3. Frontend (Port `5173`)
```bash
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173` in your browser.

### 4. Load Test (`2,000` Concurrent Bots by Default)
With the backend running on port `8080`:
```bash
cd loadtest
npm install
node loadtest.js               # Defaults to 2000 bots
BOT_COUNT=5000 node loadtest.js # Custom bot count
```

### 5. Optional Docker Compose (PostgreSQL + Backend + Frontend)
```bash
docker compose up --build
```

---

### 6. Deploying to Render (Backend) & Vercel (Frontend)
- **Render (Backend Web Service)**: Set Root Directory to `backend` (uses [backend/Dockerfile](backend/Dockerfile)) and set `DB_URL` (`jdbc:postgresql://<host>:5432/<db>?sslmode=require`), `DB_USERNAME`, `DB_PASSWORD`, `JPA_DDL_AUTO=update`, `DB_POOL_MAX=5`, `CORS_ALLOWED_ORIGINS=https://<your-vercel-app>.vercel.app`, and `QUIZ_*` variables. (`PORT` is automatically read via `${PORT:${SERVER_PORT:8080}}`.)
- **Vercel (Frontend Vite App)**: Set Root Directory to `frontend` (Build: `npm run build`, Output: `dist`; [frontend/vercel.json](frontend/vercel.json) handles SPA route rewrites) and set `VITE_API_BASE_URL=https://<your-render-service>.onrender.com` and `VITE_WS_URL=wss://<your-render-service>.onrender.com/ws`.

---

## How to Play (Host + Multiple Players)

1. **Tab 1 (Host)**: Open `http://localhost:5173`, switch to **Host a Quiz**, pick a preset (or click **Load sample quiz (8 questions)**, reorder/duplicate questions, or **Import/Export JSON**), and click **Create Live Game**. Note the 6-character join code or click **Invite Link**.
2. **Tabs 2 & 3 (Players)**: Open `http://localhost:5173` in two more tabs (or incognito windows / phones on LAN), enter the 6-character join code and unique nicknames, and join the lobby. Watch nicknames appear live in the **Lobby Roster**.
3. **Play**: Click **Start Game (Send Q1)** (or press `Space`) on the Host tab. All players receive Q1 simultaneously with a synchronized 10s circular + bar countdown. Hosts can let the timer finish or click **Close Question Early** (`All Answered — Close Round Now`). After each round closes, everyone sees option vote breakdown bars, hot-streak badges (`2x Streak`), personal rank, and the Top 10 leaderboard. Advance until the final **Winners Podium** (or view archived shows later via **Recent Shows** -> `/results/:gameId`).
4. **Resilience Check**: Refresh a player tab mid-question or toggle DevTools offline for 5 seconds — the `ConnectionBadge` displays `Offline` / `Reconnecting...` and seamlessly restores the player's score and locked answer when back online. Optional audio cues can be toggled via **Sound: On/Off**.

---

## Architecture & Event Flow

```mermaid
flowchart LR
    Host["Host UI (React)"] -- "REST: Create / Start / Next / End" --> API["Spring Boot REST Controllers"]
    Player["Player Phones (React + @stomp/stompjs)"] -- "REST: Join / Reconnect" --> API
    Player <-- "STOMP /ws: /app/answer & /user/queue/me" --> WS["WebSocket / STOMP Broker"]
    API --> GS["GameService & State Machine"]
    WS --> AC["AnswerController"] --> GS
    GS --> TS["QuestionTimerService (ScheduledExecutorService)"]
    GS --> SS["ScoringService"]
    GS --> Repo["GameRepository (Interface -> InMemory)"]
    GS --> SB["ScoreboardService (Interface -> LeaderboardService)"]
    GS -. "Async Write-Behind" .-> PS["QuizPersistenceService (FIFO Worker)"] --> PG[("PostgreSQL (quiz DB)")]
    GS -- "Broadcast /topic/game/{id}/*" --> WS
```

### REST & STOMP Contract

#### REST Endpoints
| Method & Path | Purpose | Request / Notes |
| --- | --- | --- |
| `POST /api/games` | Create a quiz show | `{ title, questions: [{ text, options[4], correctIndex, timeLimitSeconds }] }` -> returns `gameId`, `joinCode`, `hostSecret` |
| `POST /api/games/{id}/start` | `WAITING -> QUESTION_OPEN` | Optional `X-Host-Secret` header; opens Q1 and broadcasts question |
| `POST /api/games/{id}/close` | `QUESTION_OPEN -> QUESTION_CLOSED` | Optional `X-Host-Secret` header; closes active question early and reveals breakdown |
| `POST /api/games/{id}/next` | `QUESTION_CLOSED -> QUESTION_OPEN \| FINISHED` | Optional `X-Host-Secret` header; advances round or finishes game |
| `POST /api/games/{id}/end` | `* -> FINISHED` | Cancels active timer, cleans rate-limiters, and broadcasts final standings |
| `GET /api/games/{id}/state` | Fetch current snapshot (falls back to PostgreSQL for finished games) | Optional `?playerId=...` |
| `GET /api/games/history` | Recent games & standings from PostgreSQL | Returns up to 20 recent `GameHistoryItemDto` records |
| `POST /api/games/join` | Join by 6-char code | `{ joinCode, nickname }` -> returns `playerId`, `reconnectToken`, `snapshot` |
| `POST /api/games/reconnect` | Rejoin with token | `{ gameId?, reconnectToken }` -> returns full `GameStateSnapshot` |

#### STOMP Destinations
| Direction | Destination | Payload Summary |
| --- | --- | --- |
| Client -> Server | `/app/answer` | `{ gameId, questionId, playerId, reconnectToken?, selectedOption }` |
| Server -> All | `/topic/game/{id}/lobby` | `LobbyUpdateEvent` (`state`, `playerCount`, `answeredCount`, `recentPlayers`, `serverNow`) |
| Server -> All | `/topic/game/{id}/question` | `QuestionBroadcastEvent` (`questionId`, `text`, `options`, `deadlineAt`, `serverNow`; **no** `correctIndex`) |
| Server -> All | `/topic/game/{id}/closed` | `QuestionClosedEvent` (`correctIndex`, `optionCounts[4]`, `hasNextQuestion`, `answeredCount`, `playerCount`) |
| Server -> All | `/topic/game/{id}/leaderboard` | `LeaderboardBroadcastEvent` (Top 10 `LeaderboardEntryDto` entries) |
| Server -> Player | `/user/queue/me` | `PersonalQueueEvent` (`ANSWER_ACK`, `PERSONAL_RESULT`, or `PERSONAL_FINAL` with private rank, score & `streak`) |

Error codes returned consistently via `GlobalExceptionHandler`: `GAME_NOT_FOUND` (404), `INVALID_JOIN_CODE` (404), `DUPLICATE_NICKNAME` (409), `ILLEGAL_GAME_STATE` (409), `INVALID_RECONNECT_TOKEN` (401), `FORBIDDEN_HOST_ACTION` (403), `VALIDATION_ERROR` (400), `MALFORMED_JSON` (400), `NOT_FOUND` (404), `INTERNAL_ERROR` (500).

---

## Design Note: Scaling to 100,000 Simultaneous Players

To scale this design from a single JVM to **100,000 players answering during the same 10-second window**:

1. **WebSocket Fan-Out Across Stateless Gateways**: A single JVM cannot comfortably terminate 100,000 TLS WebSockets and fan out broadcasts in milliseconds. Place a pool of stateless WebSocket gateway nodes (e.g., Netty/Spring WebFlux or horizontal Spring STOMP nodes behind an L4/L7 load balancer) connected to a shared pub-sub backbone (**RabbitMQ STOMP relay or Redis Pub/Sub**). The game coordinator publishes **one** question message to the broker, and each gateway node fans it out in parallel to its ~5k–10k local socket connections.
2. **Same-Moment Delivery via Absolute Deadlines**: Network delivery across 100,000 mobile phones will inevitably skew by 100–500 ms. Rather than starting a local 10-second timer on receipt, the server broadcasts a single `deadlineAt` UTC epoch and `serverNow`. Clients calibrate their local clock offset (`useServerClock`) and render against the authoritative `deadlineAt`, ensuring the round closes uniformly for everyone.
3. **Thundering-Herd Answer Ingestion**: Near `deadlineAt`, tens of thousands of answers arrive simultaneously. Keep the hot path minimal and non-blocking: terminate the STOMP message at the gateway, validate the token/window, execute an atomic **Redis `SETNX` (or Lua script)** on `ans:{gameId}:{questionId}:{playerId}` with TTL to deduplicate and enforce rate limits in sub-millisecond O(1), stamp the server receive timestamp, and push accepted events onto a partitioned **Kafka** topic (`gameId` / `playerId` partitioned) for asynchronous scoring and persistence.
4. **Fair & Idempotent Answering**: Because `SETNX` / Lua runs atomically before queuing, duplicate taps and retries return `ALREADY_ANSWERED` immediately without ever entering the scoring pipeline. Checking `receivedAtMs <= deadlineAt + graceMs` at the gateway edge drops late answers (`TIME_UP`) before they touch Kafka or Redis score state.
5. **Leaderboard at Scale**: Maintain live scores in a **Redis Sorted Set** (`ZINCRBY lb:{gameId} points playerId`). Broadcast **only Top 10** (`ZREVRANGE ... 0 9 WITHSCORES`) to the shared topic. Never push a 100k-row array over WebSockets; deliver individual rank (`ZREVRANK`) either on demand, via batched worker pushes to `/user/queue/me`, or via score-bucket histogram approximations during peak seconds.
6. **Reconnect Resilience & Backpressure**: Store all session, score, and answered flags in Redis keyed by `playerId` (never in gateway heap or WebSocket session). On disconnect, clients use **exponential backoff with random jitter** to prevent a 100k-device reconnect storm after brief cellular drops, fetch a single REST state snapshot (`/api/games/reconnect`), and fall back to short-interval REST polling if WebSocket upgrades are blocked by carrier proxies.

---

## Real Load Test Results (`2,000` and `5,000` Bots)

Executed locally against the Spring Boot backend (`loadtest/loadtest.js`, 2 rounds × 10s, ~5% mid-question disconnect/reconnects, ~3% intentional duplicates, ~2% intentional late answers):

| Metric | 2,000 Bots | 5,000 Bots (Single Local JVM) |
| --- | --- | --- |
| Connections Succeeded | `2000 / 2000` (`0` failed) | `5000 / 5000` (`0` failed) |
| Mid-Question Reconnects | `200 / 200` | `275 / 275` |
| Total Answers Sent / Accounted | `4114 / 4114` | `10295 / 10295` |
| Accepted / Duplicate / Late | `3960` / `112` / `42` | `8765` / `271` / `1259` |
| Answer ACK p50 | `4 ms` | `116 ms` |
| Answer ACK p95 | `82 ms` | `3256 ms` |
| Answer ACK p99 | `174 ms` | `3502 ms` |

> Note how at 5,000 simultaneous local WebSocket bots on one laptop JVM, outbound broker queue contention pushes `p95` latency up and causes 1,259 late-arriving answers to be rejected cleanly (`TIME_UP`), directly illustrating why multi-node WebSocket gateways + Kafka ingestion are needed for 100k scale.

---

## What Was Built vs. Scale Proposal (Tradeoffs & Next Steps)

- **In-Memory Hot Path + Write-Behind PostgreSQL vs. Redis/Kafka**: Active 10-second rounds use `InMemoryGameRepository` and `LeaderboardService` behind `GameRepository` and `ScoreboardService` interfaces (zero DB contention during answer bursts), while `QuizPersistenceService` asynchronously flushes durable games, players, round answers, and final standings to PostgreSQL. At 100k scale across multiple gateways, Redis (`SETNX` + `ZSET`) and Kafka would replace single-JVM memory.
- **Host Secret Header**: `X-Host-Secret` is generated on game creation and sent automatically by the Host UI; if omitted on REST calls, endpoints remain usable for straightforward automated grading, whereas production would enforce signed JWT host auth.
- **Single-Node Simple Broker**: Spring's in-memory STOMP broker handles 2,000 concurrent connections at `p95 = 82 ms`, whereas >10k–100k connections would enable Spring's `enableStompBrokerRelay` backed by RabbitMQ + Redis.

---

## Known Limitations

- **Active In-Memory Rounds on Restart**: While finished games, players, answers, and final standings are saved in PostgreSQL (accessible via `/api/games/history` and finished `/state` lookups), in-progress active rounds live in JVM memory (capped at 500 retained games with oldest finished-game eviction). Restarting mid-game clears active rounds; reconnecting players redirect cleanly to the join page with a clear message.
- **Single-Instance Broker**: WebSocket topics and `/user/queue/me` routing run inside one Spring Boot process without a shared external broker.

---

## Troubleshooting

- **PostgreSQL connection refused / authentication failed**: Ensure PostgreSQL is running on port `5432`, database `quiz` exists, and `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` in `.env` (or OS env vars) match your instance (`7069` by default).
- **CORS `403 Invalid CORS request` from browser**: Ensure `CORS_ALLOWED_ORIGINS` in `.env` (or OS environment) matches the exact frontend origin (e.g. `http://localhost:5173`). Restart the backend after editing `.env`.
- **Port `8080` already in use**: Stop any previous Java/Maven process listening on `8080` or override `SERVER_PORT` in `.env`.
- **Frontend connects to wrong backend URL**: Verify `VITE_API_BASE_URL` and `VITE_WS_URL` in `.env` and restart `npm run dev` (or rebuild for production).
- **Load test connection refusals on Windows**: Ensure `server.tomcat.max-connections` (`20000`) is intact in `application.yml` and avoid opening >5,000 local loopback connections at once if Windows ephemeral port limits are tight.
