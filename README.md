# Realtime Chat MVP

A real-time 1:1 messaging web app: Spring Boot backend, Thymeleaf + vanilla JS
frontend, H2 for persistence. The connection lifecycle, message routing, delivery,
and reconnect/backfill logic are hand-rolled on top of Spring's low-level
`WebSocketHandler` API — no messaging framework or broker does the core feature.

## Run it

```bash
docker compose up --build
```

Then open two browser windows at **http://localhost:8080/login**.

Four demo accounts are seeded on first startup, all sharing one password:

| Username | Password      |
|----------|---------------|
| alice    | password123   |
| bob      | password123   |
| carol    | password123   |
| dave     | password123   |

Log in as two different users in the two windows, pick each other from the sidebar,
and send messages — delivery is live, no page refresh needed.

Override the demo password or exposed port via environment variables in
`docker-compose.yml` (`DEMO_PASSWORD`, and change the `8080:8080` port mapping).

Data (users + message history) persists on a named Docker volume, so
`docker compose down` followed by `docker compose up` keeps everything; only
`docker compose down -v` wipes it.

## Run it locally (without Docker)

Requires Java 21 and Maven (or use the bundled wrapper):

```bash
./mvnw spring-boot:run
```

## Architecture

```
Browser (Thymeleaf + vanilla JS)
   |  HTTP: /register /login /logout /chat /api/conversations/{id}/messages
   |  WS:   /ws/chat  (raw WebSocket, hand-rolled JSON envelope protocol)
   v
Spring Boot
   auth/  - Spring Security, User entity, BCrypt, demo-user seeding
   ws/    - ConnectionRegistry, ChatWebSocketHandler, handshake auth
   chat/  - Message entity, MessageService (persist-before-push, idempotent sends)
   web/   - Thymeleaf controllers, REST history endpoint
   v
H2 (file-mode, on a Docker volume)
```

Key design decisions (persist-before-push ordering, per-session send locking,
idempotent send handling, why STOMP/SockJS were deliberately not used, and the
Redis-based path to multi-instance scaling) are documented as inline comments at the
relevant code and were driven by an `openspec` change proposal during planning.

## Tests

```bash
./mvnw test
```

Unit tests cover the hand-rolled realtime core: connection registry fan-out,
message routing/ordering, idempotent duplicate-send handling, and backfill —
plus a `@DataJpaTest` for the conversation/history queries. Auth flows, the UI,
and full end-to-end integration are currently verified manually rather than in
committed automated tests — a deliberate scope cut for the assignment's time box.

## Out of scope for this MVP

- Group chats, read receipts beyond sent/delivered, typing indicators
- Rate limiting / abuse prevention on the WebSocket
- TLS termination (left to a reverse proxy in a real deployment)
- Multi-instance horizontal scaling (the connection registry is in-process; a
  Redis pub/sub layer is the natural next step, not built here)
