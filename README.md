# Collaborative File Editor

Редактор документов с совместным редактированием в реальном времени.  
Несколько пользователей могут одновременно редактировать один документ, видеть курсоры друг друга, прикреплять файлы и управлять доступом.

---

## Архитектура

```
                    Client (браузер)
                         │
                    ┌────┴─────┐
                    │  nginx   │  порт 80 — статика + API gateway
                    └────┬─────┘
                         │
      ┌──────────────────┼───────────────────┐
      │                  │                   │
      ▼                  ▼                   ▼
 user-service      document-service   collaboration-service
  :8081 (users)      :8082 (документы)    :8083 (редактирование)
      │                  │                   │
      │                  │                   ├── Redis ─── pub/sub
      │                  │                   │
      │                  ├── storage-service ─┤
      │                  │   :8084 (файлы)    │
      │                  │       │            │
      │                  │       ▼            │
      │                  │    MinIO (S3)      │
      │                  │                    │
      ▼                  ▼                    ▼
  PostgreSQL          PostgreSQL           PostgreSQL
  collab_users        collab_documents     collab_collaboration
```

nginx раздаёт статику (React SPA) и проксирует API-запросы к нужному бэкенду.

---

## Технологии

### Backend: Spring WebFlux (Reactive Stack)

Весь бэкенд построен на реактивном стеке Spring. В отличие от классического Spring MVC с Tomcat и Thread-per-request, WebFlux работает поверх **Reactor Netty** (event loop, как в Node.js или Nginx) и оперирует `Mono<T>` (асинхронный 0..1) и `Flux<T>` (асинхронный 0..N).

**Какие проблемы это решает:**

- Потоки не блокируются в ожидании БД или внешнего HTTP-вызова — один поток может обслуживать тысячи соединений
- Стриминг: файлы и большие документы передаются как `Flux<DataBuffer>` — байты текут от клиента в S3 или в PostgreSQL без загрузки в память целиком
- WebSocket-соединения не требуют отдельного пула потоков — все обрабатываются событийным циклом Netty

**Где это заметно:**

- `storage-service` — загрузка файла в 500 МБ не занимает ни памяти, ни потока на сервере: `multipart FilePart → Flux<DataBuffer> → S3AsyncClient.putObject()` — всё реактивно
- `document-service` — SSE-поток событий через `Sinks.Many<DocumentEvent> → Flux<DocumentEvent>`
- `collaboration-service` — обработка WebSocket-сообщений: `session.receive() → flatMap → process → session.send()` — реактивный пайплайн без единого блокирующего вызова

### Reactive PostgreSQL: R2DBC

Обычный JDBC — блокирующий: пока драйвер ждёт ответ от БД, поток висит. В реактивном стеке это неприемлемо, поэтому используется **R2DBC** — реактивный драйвер PostgreSQL.

```java
public interface DocumentRepository extends ReactiveCrudRepository<Document, UUID> {
    Flux<Document> findByOwnerIdOrderByUpdatedAtDesc(UUID ownerId);
}
```

Repository возвращает `Mono<T>` или `Flux<T>` вместо `Optional<T>` или `List<T>`.  
Всё остаётся в реактивной цепочке от контроллера до самой БД.

### MinIO / S3: Файлы

Для хранения файлов используется MinIO — S3-совместимое объектное хранилище. Локально поднимается в Docker, в продакшене заменяется на AWS S3 или Yandex Object Storage.

**Почему не сохранять файлы в PostgreSQL:**

- Тексты документов хранятся в PostgreSQL (они небольшие), но файлы (изображения, PDF) — в S3
- S3 дешевле, быстрее для больших объектов, встроенная репликация
- Presigned URL: клиент получает временную ссылку на файл и скачивает/загружает напрямую, минуя бэкенд

### Redis: Pub/Sub для WebSocket

WebSocket-соединения живут в памяти конкретного инстанса collaboration-service. Если запустить несколько инстансов (горизонтальное масштабирование), клиент, подключённый к instance-1, не получит изменения, которые сделал пользователь на instance-2.

Redis Pub/Sub решает это: каждый инстанс подписывается на канал `doc:{documentId}:events`. Когда пользователь делает EDIT, инстанс публикует сообщение в Redis — все остальные инстансы получают его и рассылают своим клиентам.

```
Client A → instance-1: EDIT
  → instance-1 публикует в Redis: `doc:123:events`
  → instance-1 рассылает своим клиентам
  → instance-2 получает из Redis, рассылает своим клиентам → Client B получает обновление
```

### WebSocket + Operational Transformation

Совместное редактирование построено на WebSocket с простой Operational Transformation:

1. Клиент отправляет `EDIT` с типом операции (`INSERT`/`DELETE`), позицией и текстом
2. Сервер проверяет версию документа у клиента — если клиент отстал, OT преобразует его операции относительно уже применённых
3. Операции применяются к состоянию в памяти, новая версия сохраняется в document-service
4. `DOC_UPDATE` рассылается всем остальным участникам сессии
5. Автору отправляется `ACK` с новой версией

**Почему не CRDT:**

- OT проще реализовать для последовательной модели текста
- CRDT (Conflict-free Replicated Data Types) даёт лучшую сходимость без серверной координации, но сложнее в реализации

### JWT: Cross-service Authentication

Аутентификация построена на JWT:

1. user-service выпускает токен при логине/регистрации
2. Токен содержит `sub` = `userId`, подпись HMAC-SHA256
3. Все сервисы имеют общий `JwtUtil` из модуля `common` и проверяют токен в `WebFilter`
4. Межсервисные вызовы (collaboration-service → document-service) передают JWT пользователя в `Authorization` — document-service видит, от чьего имени идёт запрос

### Docker Compose: Вся инфраструктура одной командой

```
docker compose up -d --build
```

Поднимается 9 контейнеров:

| Контейнер | База |
|---|---|
| `postgres-user` | Пользователи |
| `postgres-document` | Документы и версии |
| `postgres-collaboration` | (под collaboration) |
| `redis` | Pub/Sub + кеш |
| `minio` | S3-хранилище |
| `user-service` | Java 21 WebFlux |
| `document-service` | Java 21 WebFlux |
| `collaboration-service` | Java 21 WebFlux |
| `storage-service` | Java 21 WebFlux |
| `frontend` (nginx) | Раздаёт SPA + проксирует API |

### Multi-stage Docker Build

Все сервисы собираются одним Dockerfile через `ARG SERVICE_NAME`:

```dockerfile
# Stage 1: build — gradle с полным JDK
FROM gradle:8-jdk21 AS build
RUN gradle :${SERVICE_NAME}:bootJar

# Stage 2: run — минимальный JRE
FROM eclipse-temurin:21-jre-alpine
COPY --from=build /app/${SERVICE_NAME}/build/libs/*.jar app.jar
```

Итоговый образ весит ~120 МБ вместо ~800 МБ.

---

## Запуск

```bash
docker compose up -d --build
```

Фронтенд: http://localhost  
MinIO Console: http://localhost:9001 (admin/minioadmin)

### Только фронтенд (dev-режим)

```bash
cd frontend && npm run dev
```

Vite-сервер на порту 5173, проксирует `/api` на http://localhost:8080.

---

## Структура проекта

```
common/               — общие DTO, JwtUtil, типы сообщений
user-service/         — регистрация, логин, профили
document-service/     — CRUD документов, версии, файлы, коллабораторы
collaboration-service/ — WebSocket, OT, Redis pub/sub
storage-service/      — загрузка/скачивание файлов через S3
frontend/             — React SPA (Vite + TypeScript)
api-gateway/          — Spring Cloud Gateway (альтернативный вход)
docker-compose.yml    — вся инфраструктура
nginx.conf            — gateway + статика
Dockerfile            — multi-stage build для всех сервисов
deploy/               — Helm-чарты для Kubernetes
```
