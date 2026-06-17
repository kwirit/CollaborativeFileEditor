# common

Библиотека общих типов, не микросервис.

## Назначение

Хранит DTO, enum'ы и константы, которые используют несколько сервисов, чтобы избежать дублирования.

## Содержимое

- `JwtUtil` — генерация и валидация JWT (используется во всех сервисах)
- `UserDto` — профиль пользователя для межсервисного общения
- `EditOperation` — операция редактирования (INSERT/DELETE)
- `OperationType` — enum типов операций
- `CursorPosition` — позиция курсора пользователя
- `FileRef` — ссылка на файл в S3
- `MessageType` — типы WebSocket-сообщений (EDIT, CURSOR, ACK, PING, PONG, DOC_UPDATE, CURSOR_SYNC)

## Технологии

- Spring WebFlux (только реактивные утилиты)
- Jackson
- JJWT (io.jsonwebtoken)

## Коммуникация

Не коммуницирует — это библиотека, подключается как `implementation project(':common')`.
