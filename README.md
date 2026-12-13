<div align="center">

# 💬 ChatApp Backend — Real-Time Chat with Redis Presence & Kafka Messaging

![Java](https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791?style=for-the-badge&logo=postgresql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white)
![Apache Kafka](https://img.shields.io/badge/Apache_Kafka-3.8-231F20?style=for-the-badge&logo=apachekafka&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?style=for-the-badge&logo=docker&logoColor=white)

**Secure JWT-authenticated 1:1 & group chat with WebSocket real-time delivery,
Redis-backed online presence (TTL heartbeat), and durable Kafka message fan-out.**

</div>

---

## ✨ Key Features

| Area | Highlights |
|---|---|
| 🔐 **Auth & Security** | Stateless JWT (Spring Security filter chain), BCrypt hashing, CORS, role/authority claims |
| 💬 **Chat** | 1:1 and group chats, members/admins, rename, add/remove members, mark-as-read, message history & deletion |
| 🟢 **Redis Presence** | Multi-session online tracking, 5-min TTL with heartbeat refresh, **auto-offline on TTL expiry** (keyspace events), AWAY/BUSY/INVISIBLE states, persistent last-seen, live `/topic/presence` broadcasts |
| ⚡ **Kafka Messaging** | Publish-after-commit pattern, per-chat ordering (key = chatId), idempotent producer (`acks=all` + retries), manual-ack consumer (at-least-once), DLQ for poison pills, typing indicators |
| 🛡️ **Reliability** | Feature toggles (`REDIS_ENABLED`, `KAFKA_ENABLED`) — the app degrades gracefully and keeps serving REST traffic even if Redis/Kafka is down |
| ✅ **Testing** | 38 automated tests (JUnit 5, H2 integration) — run with no live infrastructure required |

## 🏗️ Architecture

```mermaid
flowchart LR
    subgraph Client["Clients (Web / Mobile)"]
        UI["Chat UI"]
    end
    subgraph Backend["Spring Boot Backend"]
        REST["REST Controllers<br/>(Auth, Chat, Message, Presence)"]
        MS["MessageService<br/>(@Transactional)"]
        WS["STOMP WebSocket<br/>(/app/messages, /app/typing)"]
        KC["Kafka Consumer<br/>(manual ack → broadcast)"]
        PS["PresenceService"]
    end
    DB[("PostgreSQL<br/>users · chats · messages")]
    RD[("Redis<br/>presence · TTL · last-seen")]
    KF{{"Apache Kafka<br/>chat.messages · chat.typing · chat.messages.dlq"}}

    UI -->|HTTPS + JWT| REST
    UI -->|WebSocket| WS
    REST --> MS
    WS --> MS
    MS -->|save first| DB
    MS -->|publish AFTER commit| KF
    KF --> KC
    KC -->|load saved message, fan-out| WS
    WS -->|/topic/{userId}| UI
    PS -->|TTL keys · heartbeat| RD
    RD -.->|expired-key event| PS
    PS -.->|/topic/presence| UI
```

**Message flow:** REST/WS send → save to PostgreSQL → publish to Kafka *after* the DB
transaction commits (a rolled-back message can never be broadcast) → consumer loads
the saved message and pushes `MessageDTO` to every chat member's `/topic/{userId}`.

**Presence flow:** login or STOMP CONNECT → Redis keys with TTL → client heartbeat
(REST, every ~60s) refreshes TTL → clean disconnect *or* TTL expiry (keyspace listener)
→ user flips OFFLINE, last-seen is preserved.

## 🛠️ Tech Stack

Java 17 · Spring Boot 3.2 · Spring Security · Spring WebSocket (STOMP/SockJS) ·
Spring Data JPA · PostgreSQL 16 · Redis 7 (Lettuce) · Apache Kafka 3.8 (Spring Kafka) ·
JWT (jjwt) · Lombok · Docker Compose · JUnit 5 / H2 (tests)

## 🚀 Getting Started

### Prerequisites
- JDK 17+
- Docker (for PostgreSQL + Redis + Kafka)

### 1. Start infrastructure

```bash
docker compose up -d
docker compose ps        # postgres, redis, kafka → healthy
```

### 2. Run the backend

```bash
./mvnw spring-boot:run   # Windows: .\mvnw.cmd spring-boot:run
```

API is at `http://localhost:8080/` — open it to see *"Welcome to my chat app"*.

### 3. Quick smoke test

```bash
# sign up (returns a JWT; also marks you online in Redis)
curl -X POST http://localhost:8080/auth/signup \
  -H "Content-Type: application/json" \
  -d '{"email":"alice@test.com","password":"secret123","fullName":"Alice"}'

# check who is online (Redis)
curl http://localhost:8080/api/presence/online -H "Authorization: Bearer <token>"

# peek at Redis directly
docker exec -it chatapp-redis redis-cli KEYS "chat:*"

# watch Kafka events as messages are sent
docker exec -it chatapp-kafka kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic chat.messages --from-beginning
```

## ⚙️ Configuration

All values have local-dev defaults in `src/main/resources/application.properties`
and can be overridden via environment variables:

| Variable | Default | Purpose |
|---|---|---|
| `REDIS_ENABLED` / `KAFKA_ENABLED` | `true` | Feature toggles — set `false` to run without that infra |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` / `REDIS_SSL` | `localhost` / `6379` | Redis connection |
| `REDIS_PRESENCE_TTL_SECONDS` | `300` | Presence time-to-live (heartbeat refreshes it) |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Broker address |
| `KAFKA_CONSUMER_GROUP_ID` | `chatapp-group` | Consumer group (scale by adding instances) |
| `KAFKA_CONSUMER_CONCURRENCY` | `3` | Parallel consumers per instance |
| `KAFKA_TOPIC_*` | `chat.messages` … | Topic names |

> ⚠️ **Before deploying:** move the JWT secret (`JwtConstants`) and the datasource
> credentials out of source into environment/secret management — they are
> development placeholders in this repo.

## 📡 API Reference

### REST (all require `Authorization: Bearer <token>` except `/auth/**`)

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/auth/signup` · `/auth/signin` | Register / login → JWT |
| `GET` | `/api/users/profile` · `/api/users/{query}` · `/api/users/search?name=` | Profile & user search (includes `online`, `status`, `lastSeenAt`) |
| `PUT` | `/api/users/update` | Update profile |
| `POST` | `/api/chats/single` · `/api/chats/group` | Create 1:1 (body: raw user UUID) / group chat |
| `GET` | `/api/chats/{id}` · `/api/chats/user` | Chat & your chat list (members include presence) |
| `PUT` | `/api/chats/{chatId}/add/{userId}` · `/remove/{userId}` · `/markAsRead` | Group management, read receipts |
| `DELETE` | `/api/chats/delete/{id}` | Delete chat |
| `POST` | `/api/messages/create` | Send message `{chatId, content}` → saved, then Kafka fan-out |
| `GET` | `/api/messages/chat/{chatId}` | Message history |
| `DELETE` | `/api/messages/{id}` | Delete own message |
| `POST` | `/api/presence/online` · `/heartbeat` · `/offline` | Mark online / refresh TTL / go offline |
| `PUT` | `/api/presence/status` | `{"status":"BUSY"}` — AWAY / BUSY / INVISIBLE / ONLINE |
| `GET` | `/api/presence/{userId}` · `/api/presence/online` | Presence lookup / online list |

### WebSocket (STOMP over SockJS, endpoint `/ws`)

| Direction | Destination | Payload |
|---|---|---|
| SEND | `/app/messages` | `{chat:{id}, user:{id}, content}` — persisted, then fanned out via Kafka |
| SEND | `/app/typing` | `{chatId, senderId, typing}` |
| SUBSCRIBE | `/topic/{userId}` | `MessageDTO` / `TypingIndicatorDTO` for that user |
| SUBSCRIBE | `/topic/presence` | `PresenceDTO` on every online/offline/status change |

Connect with headers `{ Authorization: "Bearer <token>", platform: "web" }` so
presence is tracked for the socket session. Call `POST /api/presence/heartbeat`
about every 60 s while the client is alive.

## 🗄️ Data & Event Design

**Redis keys** — `chat:user:status:{id}` (TTL) · `chat:user:presence:{id}` JSON (TTL) ·
`chat:user:sessions:{id}` set (TTL) · `chat:user:lastseen:{id}` (**no TTL**) ·
`chat:online:users` set. Requires `notify-keyspace-events Ex` (set in compose).

**Kafka topics** — `chat.messages` (12 partitions, key = chatId) ·
`chat.typing` · `chat.messages.dlq` (auto-created on startup; consumer routes
undeliverable messages there instead of blocking the partition).

## 🗂️ Project Structure

```
src/main/java/com/sachin/chatapp/
├── config/          Security, JWT, WebSocket (STOMP + presence interceptor), Redis, Kafka
├── controllers/     Auth, User, Chat, Message, Presence, RealtimeChat (STOMP)
├── service/         Interfaces + implementation/ (transactional message flow)
├── infra/
│   ├── redis/       Presence model, key utils, TTL-expiry listener, WS broadcaster
│   └── kafka/       Event model, producer, consumer, messaging façade
├── model/           JPA entities: User, Chat, Message
├── repository/      Spring Data JPA repositories
└── dto/             request/ & response/ records (presence-aware factories)
```

## ✅ Testing

```bash
./mvnw test    # 38 tests — H2 embedded, no Docker/infra needed
```

Tests cover controllers, services, and the graceful-degradation paths
(infra toggled off, DTOs default to OFFLINE). See
[`INTEGRATION_REPORT.md`](INTEGRATION_REPORT.md) for design decisions and trade-offs.

## 🔭 Roadmap / Known Limitations

- [ ] Transactional **outbox** for zero-loss event publishing
- [ ] Broker relay (Kafka-backed STOMP broker) for multi-instance WebSocket fan-out — currently the simple broker is per-instance
- [ ] Read-receipt & message-deletion events on Kafka
- [ ] Pagination for chat list / message history (currently loads full lists)
- [ ] Token revocation / logout, externalised secrets


