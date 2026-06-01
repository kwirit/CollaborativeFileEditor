# api-gateway

Единая точка входа для всех внешних запросов.

## Назначение

Проксирует REST и WebSocket-запросы к нужным микросервисам. Внешний мир (браузер, SPA) общается только с gateway, не зная о внутренней архитектуре.

## Эндпоинты

| Путь | Перенаправляется на |
|---|---|
| `/api/users/**` | `user-service:8081` |
| `/api/documents/**` | `document-service:8082` |
| `/api/storage/**` | `storage-service:8084` |
| `/ws/**` | `collaboration-service:8083` |

## Технологии

- **Spring Cloud Gateway** (на WebFlux, Netty)
- Конфигурация через `application.yml` (статические роуты, без Eureka)

## Коммуникация

- Проксирует HTTP-запросы на внутренние сервисы через `WebClient` (внутри Gateway)
- Адреса сервисов задаются через переменные окружения:
  - `USER_SERVICE_URL`
  - `DOCUMENT_SERVICE_URL`
  - `STORAGE_SERVICE_URL`
  - `COLLABORATION_SERVICE_URL`
- Дефолтные значения — `http://localhost:808N` для локальной разработки
- В k8s заменяется на Ingress (Traefik / nginx-ingress)

## Примечание

При деплое в Kubernetes gateway **не используется** — его роль выполняет Ingress-контроллер (Traefik поддерживает WebSocket). Gateway остаётся только для локальной разработки.

Межсервисное взаимодействие (collaboration-service → document-service, любой сервис → user-service) **не ходит через gateway** — сервисы общаются напрямую по внутренним адресам.
