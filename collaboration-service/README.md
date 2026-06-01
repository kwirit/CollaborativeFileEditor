# collaboration-service

Совместное редактирование документов в реальном времени.

## Назначение

Самый сложный сервис. Управляет WebSocket-соединениями, обрабатывает операции редактирования (вставка/удаление), синхронизирует курсоры пользователей, транслирует изменения всем участникам сессии.

## WebSocket

```
ws://host/ws/document/{docId}?token=JWT
```

### Сообщения от клиента

```json
{ "type": "EDIT",    "version": 5, "ops": [{ "type": "insert", "pos": 42, "text": "hello" }] }
{ "type": "CURSOR",  "pos": 15 }
{ "type": "PING" }
```

### Сообщения от сервера

```json
{ "type": "DOC_UPDATE",  "version": 6, "ops": [...], "byUser": "user123" }
{ "type": "CURSOR_SYNC", "cursors": [{ "userId": "user123", "pos": 15, "color": "#ff0000" }] }
{ "type": "ACK",         "version": 6 }
{ "type": "PONG" }
```

## Технологии

- **Spring WebFlux** — реактивный WebSocket (`WebSocketHandler`)
- **Reactor Netty** — транспортный слой (Netty)
- **Spring Data R2DBC** — сохранение состояния (опционально)
- **Spring Data Redis Reactive** — Pub/Sub для масштабирования WebSocket между инстансами, хранение сессий

## Коммуникация

- **С клиентом:** WebSocket `ws://.../ws/document/{id}` через gateway
- **С document-service:** при каждом `EDIT` вызывает `POST /api/documents/{id}/versions` через `WebClient`, чтобы сохранить новую версию
- **С user-service:** при handshake проверяет JWT (через `JwtUtil`, который нужно вынести в `common` или продублировать в каждом сервисе), запрашивает данные пользователя через `GET /api/users/{id}` при необходимости
- **С Redis:** Pub/Sub для broadcast'а между инстансами (канал `doc:{docId}:events`)

## Поток операции EDIT

```
Client → WS: EDIT
  → collaboration-service:
    1. Проверить версию (sequence number)
    2. Применить операции к состоянию в памяти
    3. POST /documents/{id}/versions → document-service (сохранить)
    4. Broadcast DOC_UPDATE всем остальным участникам
    5. Отправить ACK автору
```

## Масштабирование

При запуске нескольких инстансов collaboration-service:

- **Broadcast через Redis Pub/Sub:** каждое изменение публикуется в Redis-канал `doc:{docId}:events`. Все инстансы подписываются и рассылают своим клиентам.
- **Без Redis:** broadcast работает только в пределах одного инстанса (на память).

## БД

`collab_collaboration` — опционально, для сохранения состояния курсоров и сессий между переподключениями:

```sql
document_cursors: id BIGSERIAL, document_id UUID, user_id UUID, position INT, color VARCHAR
```
