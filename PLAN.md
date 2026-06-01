# План разработки: Collaborative File Editor

## Архитектура

```
                    Client (Web)
                        │
                  ┌─────┴──────┐
                  │  Ingress   │  ← k8s / Traefik
                  │  (k8s)     │
                  │  OR        │
                  │  Gateway   │  ← локально: api-gateway (8080)
                  └─────┬──────┘
                        │
     ┌──────────────────┼──────────────────┐
     │                  │                  │
user-service       document-service   collaboration-service
  (8081)              (8082)             (8083)
     │                  │                  │
     │             ┌────┴────┐       ┌────┴────┐
     │             │ storage │       │  Redis  │
     │             │ (S3)    │       │pub/sub  │
     │             │ (8084)  │       │sessions │
     │             └─────────┘       └─────────┘
     │                  │
     └──────────────────┴──────────────────┐
                                           │
    ┌──────────┬──────────┬──────────┐ ┌────┴────┐
    │Postgres  │ Postgres │ Postgres │ │  MinIO  │
    │collab_   │ collab_  │ collab_  │ │  (S3)   │
    │users     │documents │collab    │ └─────────┘
    └──────────┴──────────┴──────────┘
```

## Этапы разработки

### Этап 1: Инфраструктура ✓
- api-gateway (Spring Cloud Gateway на WebFlux) — порт 8080
- docker-compose с PostgreSQL (3 БД), Redis, MinIO (S3)
- ✅ discovery-service удалён (в k8s не нужен)

### Этап 2: common module
- Общие DTO (Document, User, FileRef, Operation, CursorPosition)
- Общие утилиты и константы
- shared WebSocket message types

### Этап 3: user-service (WebFlux + R2DBC — *первая практика WebFlux*)
- Reactive REST API: регистрация, логин, профиль
- Reactive R2DBC repository для User
- JWT-аутентификация (ReactiveSecurityContextHolder)
- WebFilter для проверки токенов

### Этап 4: document-service (WebFlux + R2DBC — *основная WebFlux практика*)
- Reactive REST API: CRUD документов
- Reactive R2DBC: Document, DocumentVersion
- Потоковая загрузка содержимого через `Flux<DataBuffer>`
- SSE (Server-Sent Events) для оповещений о изменениях
- Валидация прав доступа реактивно

### Этап 5: storage-service (WebFlux + S3 — *WebFlux + reactive S3*)
- Reactive upload: `Flux<DataBuffer>` → S3AsyncClient (streaming)
- Reactive download: S3 → `Flux<DataBuffer>` → response
- Presigned URL generation для прямых upload/download
- Поддержка MinIO (локально) и AWS S3 (prod)

### Этап 6: collaboration-service (WebSocket — *основная WebSocket практика*)
- WebSocket endpoint `/ws/document/{id}`
- Reactor Netty `WebSocketHandler` или Spring WebFlux WebSocket
- Обработка операций редактирования (insert/delete)
- Broadcast изменений всем подключённым клиентам
- Управление курсорами пользователей
- Масштабирование WebSocket через **Redis Pub/Sub**
- Опционально: OT (Operational Transformation) или CRDT

### Этап 7: Интеграция
- Межсервисное взаимодействие через WebClient (reactive)
- JWT передаётся через заголовки между сервисами
- Сквозное тестирование

### Этап 8: k8s + CI/CD
- Dockerfile для каждого сервиса (multi-stage)
- Helm-чарты (Deployment, Service, ConfigMap, Secret, Ingress)
- GitHub Actions: build → docker push → helm upgrade
- Health probes (Actuator liveness/readiness)
- Micrometer + Actuator для метрик

## Технологический стек

| Технология | Где применяется |
|---|---|
| **Spring WebFlux** | api-gateway, все микросервисы (reactive stack) |
| **Spring WebSocket** | collaboration-service (реактивный WebSocket) |
| **Spring Cloud Gateway** | api-gateway (WebFlux-based router) |
| **R2DBC** | reactive доступ к PostgreSQL |
| **Redis** | collaboration-service (pub/sub + session store) |
| **S3 / MinIO** | storage-service (файлы) |
| **Project Reactor** | Flux, Mono, Reactive Streams |
| **JWT** | аутентификация |
| **Helm** | деплой в k8s |
| **Docker** | контейнеризация |

## Ключевые моменты для изучения

### WebFlux
- Mono/Flux вместо Optional/List
- Reactive Repository вместо JpaRepository
- WebClient вместо RestTemplate
- `Flux<DataBuffer>` — реактивный стриминг байтов
- SSE (Server-Sent Events) через `Flux<T>`
- S3AsyncClient — реактивный S3 клиент
- Обработка ошибок в реактивном стеке (`onErrorResume`, `onErrorReturn`)
- Backpressure

### WebSocket
- Handshake и установка соединения
- WebSocketSession, `receive()` и `send()`
- Broadcast сообщений всем участникам сессии
- Heartbeat/ping-pong
- Redis Pub/Sub для масштабирования WebSocket
- Reactive pipeline: `receive() → flatMap → process → send()`

### Kubernetes
- Ingress вместо Gateway для роутинга
- Service discovery через DNS (без Eureka)
- ConfigMap / Secrets для конфигурации
- Helm charts: шаблонизация манифестов
- Liveness / Readiness probes
- Stateless design (Redis для WebSocket)
