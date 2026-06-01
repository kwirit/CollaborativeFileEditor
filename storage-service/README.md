# storage-service

Загрузка, хранение и выдача файлов через S3 (MinIO локально, AWS S3 в проде).

## Назначение

Принимает файлы от клиента, стримит их напрямую в S3 без буферизации в памяти, отдаёт файлы обратно или генерирует presigned URL для прямой загрузки/скачивания.

## API

| Метод | Путь | Описание |
|---|---|---|
| `POST` | `/api/storage/upload` | Загрузить файл (multipart, `Flux<DataBuffer>` → S3). Возвращает `{ key, url }` |
| `GET` | `/api/storage/download?key=...` | Скачать файл (S3 → `Flux<DataBuffer>`). Content-Type и размер проставляются |
| `GET` | `/api/storage/upload-url?filename=...` | Presigned URL для загрузки напрямую с клиента в S3 |
| `GET` | `/api/storage/download-url?key=...` | Presigned URL для скачивания напрямую с S3 |
| `DELETE` | `/api/storage?key=...` | Удалить файл |

## Технологии

- **Spring WebFlux** — реактивный REST, стриминг `Flux<DataBuffer>`
- **AWS SDK v2** — `S3AsyncClient` (полностью асинхронный, неблокирующий)
- **MinIO** — S3-совместимое хранилище для локальной разработки

## Коммуникация

- **С клиентом:** REST API через gateway
- **С document-service:** `document-service` хранит ссылки на файлы в S3 (`s3://bucket/key`), но вызывает `storage-service` только если нужно получить presigned URL или метаинформацию
- **С S3/MinIO:** через `S3AsyncClient` (AWS SDK v2)

## Конфигурация

| Переменная | Дефолт | Описание |
|---|---|---|
| `S3_ENDPOINT` | `http://localhost:9000` | Адрес S3/MinIO |
| `S3_REGION` | `us-east-1` | Регион |
| `S3_ACCESS_KEY` | `minioadmin` | Access key |
| `S3_SECRET_KEY` | `minioadmin` | Secret key |
| `S3_BUCKET` | `collab-files` | Bucket для файлов |
| `MAX_FILE_SIZE` | `100MB` | Максимальный размер файла |

## Реактивный стриминг

Upload работает без загрузки всего файла в память:

```
Client → multipart Flux<DataBuffer> → storage-service → S3AsyncClient.putObject()
```

На каждом шаге байты текут как реактивный стрим. При большом файле (1GB+) память сервера не растёт.

## Примечание по S3 key

S3-ключи могут содержать `/` (например, `user123/avatars/photo.jpg`). Поэтому key передаётся **только** через query-параметр, а не через path variable. Если бы key был частью пути, `/` разбивал бы его на сегменты URL.
