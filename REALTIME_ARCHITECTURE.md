# TeamFlow — Real-Time Communication Architecture

## 1. Transport Choice: Spring WebSocket + STOMP (`/ws`)

TeamFlow uses **Spring WebSocket with STOMP** (`spring-boot-starter-websocket`) and `@stomp/stompjs` on the client:
- **Endpoint**: `/ws` (proxied cleanly via Vite dev server in `frontend/vite.config.ts` and Nginx `Upgrade` / `Connection: Upgrade` headers in `nginx/nginx.conf`).
- **Broker**: In-memory Spring SimpleBroker (`/queue`, user destination prefix `/user`, app destination prefix `/app`). No external Redis/Kafka broker is required for the single-or-few-node modular monolith; horizontally scaled clusters requiring cross-node WebSocket fan-out would swap SimpleBroker for a STOMP relay (`enableStompBrokerRelay`) as documented in Section 4.

---

## 2. Authentication & Subscription Security

1. **Zero URL Token Exposure**: JWTs are NEVER appended as `?token=...` query parameters. `@stomp/stompjs` sends `Authorization: Bearer <in-memory-jwt>` exclusively inside STOMP `CONNECT` native headers.
2. **Channel Authentication (`StompAuthChannelInterceptor`)**:
   - On `CONNECT`: Validates Bearer JWT via `JwtService.parseAndValidate`, confirms user is still `active` in `UserRepository`, and binds `StompPrincipal` whose `getName()` equals `user.getId().toString()`.
   - On `SUBSCRIBE`: Rejects unauthenticated frames, enforces exact destination `/user/queue/notifications` (blocking `/topic/*` or cross-user queues), and re-verifies account active status (`AccessDeniedException` on violation).
   - Server dispatches strictly via `SimpMessagingTemplate.convertAndSendToUser(recipientUserId, "/queue/notifications", dto)`, isolating delivery to the recipient's own WebSocket session(s).

---

## 3. Reliability, Reconnection & Deduplication

1. **Commit-First Guarantee**: `NotificationService.notifyUser` persists the `notifications` row inside PostgreSQL first, then registers `TransactionSynchronizationManager.afterCommit(...)` before invoking `SimpMessagingTemplate.convertAndSendToUser`. Rolled-back transactions never trigger WebSocket events.
2. **Automatic Reconnect & Missed-Event Sync (`useRealtimeNotifications.ts`)**:
   - `@stomp/stompjs` reconnects automatically (`reconnectDelay: 5000`, `15s` heartbeats).
   - On `onConnect` (initial connect and reconnect), frontend invalidates `['notifications']` queries so any notifications persisted during brief disconnects are reconciled immediately from PostgreSQL.
3. **Deduplication**: Client maintains a bounded `Set<string>` of seen `notification.id` values (`max 200`), preventing double badge increments or duplicate toasts across overlapping HTTP refreshes and STOMP frames.
4. **Graceful Polling Fallback**: `NotificationBell` tracks `connectionState` (`connected`, `connecting`, `polling-fallback`, `disconnected`). When STOMP is disconnected, TanStack Query falls back to `30s` background polling of `GET /api/v1/notifications/unread-count`.

---

## 4. Documented Limitations

- The default embedded Spring SimpleBroker delivers WebSocket frames to sessions attached to the originating JVM instance. If deployed across multiple backend pods without sticky sessions or an external STOMP broker relay, clients connected to a different pod receive notifications via the `30s` HTTP polling fallback or upon reconnect synchronization; PostgreSQL remains the authoritative source of truth.
