# user-service

Управление пользователями и аутентификация.

## Назначение

Регистрация, логин, получение профиля. Выдаёт JWT-токены, которые другие сервисы используют для проверки подлинности запросов.

## API

| Метод | Путь | Auth | Описание |
|---|---|---|---|
| `POST` | `/api/users/register` | — | Регистрация. Принимает `{ username, email, password }`. Возвращает `{ token }` |
| `POST` | `/api/users/login` | — | Логин. Принимает `{ email, password }`. Возвращает `{ token }` |
| `GET` | `/api/users/me` | JWT | Профиль текущего пользователя |
| `GET` | `/api/users/{id}` | JWT | Профиль по ID (для других сервисов) |

## Технологии

- **Spring WebFlux** — реактивный REST
- **R2DBC** — реактивный доступ к PostgreSQL
- **Spring Security** — `BCryptPasswordEncoder` для хэширования паролей
- **JJWT** — генерация и валидация JWT

## Коммуникация

- **С клиентом:** REST API через gateway
- **С другими сервисами:** другие сервисы вызывают `GET /api/users/{id}` через `WebClient`, чтобы получить данные пользователя (имя, email). JWT передаётся в заголовке `Authorization: Bearer <token>`

## БД

`collab_users` — одна таблица `users`:

```sql
users: id UUID, username VARCHAR, email VARCHAR, password_hash VARCHAR, created_at TIMESTAMP
```

## Безопасность

- Пароли хэшируются BCrypt (Spring Security)
- JWT подписывается HMAC-SHA256
- Все эндпоинты кроме `/register` и `/login` проверяют JWT через `JwtWebFilter`
- JWT содержит `sub` = `userId`, живёт 24 часа
- `JwtUtil` и `JwtWebFilter` привязаны к user-service. Для использования в других сервисах их нужно вынести в `common`
