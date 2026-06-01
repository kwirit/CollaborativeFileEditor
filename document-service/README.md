# document-service

Управление документами и их версиями.

## Назначение

CRUD для документов, версионирование содержимого, стриминг контента. Хранит метаданные документа и текст, но **не хранит файлы** (файлы — в storage-service).

## API

| Метод | Путь | Описание |
|---|---|---|
| `POST` | `/api/documents` | Создать документ |
| `GET` | `/api/documents/{id}` | Метаданные документа |
| `GET` | `/api/documents/{id}/content` | Содержимое документа (Flux<DataBuffer>, стриминг) |
| `GET` | `/api/documents` | Список документов пользователя (пагинация) |
| `PUT` | `/api/documents/{id}` | Обновить метаданные |
| `POST` | `/api/documents/{id}/versions` | Сохранить новую версию (вызывается collaboration-service) |
| `GET` | `/api/documents/{id}/events` | SSE-подписка на изменения документа |

## Технологии

- **Spring WebFlux** — реактивный REST, SSE
- **R2DBC** — реактивный доступ к PostgreSQL
- **SSE (Server-Sent Events)** — через `Sinks.Many<DocumentEvent>` → `Flux<DocumentEvent>`

## Коммуникация

- **С клиентом:** REST API + SSE через gateway
- **С collaboration-service:** `collaboration-service` вызывает `POST /api/documents/{id}/versions` при каждом изменении текста документа (через `WebClient`, реактивно)
- **С user-service:** проверяет права доступа через `GET /api/users/{id}` (через `WebClient`)
- **Со storage-service:** не вызывает storage-service напрямую. Хранит ссылки на файлы в виде `s3://bucket/key`. Клиент получает presigned URL для скачивания через storage-service

## БД

`collab_documents` — две таблицы:

```sql
documents:           id UUID, title VARCHAR, owner_id UUID, current_version INT, created_at, updated_at
document_versions:   id BIGSERIAL, document_id UUID, content TEXT, version INT, created_at
```

## SSE-поток

Когда `collaboration-service` сохраняет новую версию через `POST /versions`, `document-service` пушит событие всем клиентам, подписанным на `GET /events`:

```json
event: document.updated
data: { "documentId": "...", "version": 5, "updatedBy": "userId" }
```

Это позволяет UI обновлять список документов в реальном времени без polling'а.
