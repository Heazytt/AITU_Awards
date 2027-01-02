# Контракт сообщений AI-сервиса

Backend и AI-сервис обмениваются сообщениями JSON через RabbitMQ. Версия контракта: 1. Описание в коде: [contract.py](../../../ai-service/app/analysis/domain/contract.py). Примеры для Spring Boot: [backend-integration.md](backend-integration.md).

## Очереди

| Очередь | Направление | Содержимое |
| --- | --- | --- |
| `analysis.requests` | backend → сервис | `AnalysisRequested` |
| `analysis.results` | сервис → backend | `AnalysisCompleted` или `AnalysisFailed` |
| `analysis.retry.1`, `.2`, `.3` | внутренние | То же задание ждёт 1, 5 или 15 минут |
| `analysis.dlq` | для человека | Неверные сообщения, задания после трёх повторов и задания, на которых процесс несколько раз аварийно завершился |

Сообщения отправляются в стандартный exchange (`""`), ключ маршрутизации совпадает с именем очереди. Backend работает только с первыми двумя очередями.

Параметры очередей, если их объявляет backend:

| Очередь | Параметры |
| --- | --- |
| `analysis.requests` | durable, `x-queue-type=quorum`, `x-delivery-limit=3`, `x-dead-letter-exchange=""`, `x-dead-letter-routing-key=analysis.dlq` |
| `analysis.results` | durable, без аргументов |

При других параметрах RabbitMQ ответит `PRECONDITION_FAILED`.

## Запрос

```json
{
  "type": "AnalysisRequested",
  "schema_version": 1,
  "job_id": "5b0c5c0e-6c0f-4f0e-9a51-0f6f1c1f7a10",
  "evidence_version_id": "0d3d9f0a-51a5-4e0c-8f0b-1a4f0a2a9b11",
  "storage_key": "evidence/0d3d9f0a.pdf",
  "sha256": "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08",
  "mime_type": "application/pdf",
  "requested_at": "2026-12-28T10:00:00Z"
}
```

| Поле | Описание |
| --- | --- |
| `job_id` | UUID задания. По нему backend узнаёт повторный результат |
| `evidence_version_id` | UUID версии документа, возвращается без изменений |
| `storage_key` | Путь к файлу внутри хранилища, без адреса и без `..` |
| `sha256` | Контрольная сумма файла, 64 символа в нижнем регистре |
| `mime_type` | `application/pdf`, `application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `image/png` или `image/jpeg` |
| `requested_at` | Время отправки, необязательно |

Другие поля не принимаются: сообщение с лишним полем уходит в DLQ.

## Успешный результат

```json
{
  "type": "AnalysisCompleted",
  "schema_version": 1,
  "job_id": "5b0c5c0e-6c0f-4f0e-9a51-0f6f1c1f7a10",
  "evidence_version_id": "0d3d9f0a-51a5-4e0c-8f0b-1a4f0a2a9b11",
  "achievements": [
    {
      "criterion_code": "II.2",
      "year": 2023,
      "page": 2,
      "passage": "оқу құралы. Астана, 2023. 156 б. ISBN 978-601-00-0000-2"
    }
  ],
  "ocr_pages": [1, 2],
  "model_version": "reference-1",
  "duration_ms": 1546,
  "completed_at": "2026-12-28T10:00:02Z"
}
```

| Поле | Описание |
| --- | --- |
| `achievements` | Список подсказок. Пустой список означает, что достижение не найдено |
| `criterion_code` | Блок и номер критерия: I.1, I.2, I.5, I.6, I.7, II.1, II.2, III.1, III.2 |
| `year` | Год достижения или `null`, если он не найден |
| `page` | Номер страницы, начиная с 1. Для DOCX и изображений всегда 1 |
| `passage` | Фрагмент документа, до 600 символов |
| `ocr_pages` | Страницы, прочитанные распознаванием |
| `model_version` | Способ и версия извлечения. Сохраняется вместе с результатом |
| `duration_ms`, `completed_at` | Длительность обработки и время завершения |

Полей с баллами, решением или пригодностью года в результате нет.

## Ошибка

```json
{
  "type": "AnalysisFailed",
  "schema_version": 1,
  "job_id": "5b0c5c0e-6c0f-4f0e-9a51-0f6f1c1f7a10",
  "evidence_version_id": "0d3d9f0a-51a5-4e0c-8f0b-1a4f0a2a9b11",
  "error_code": "UNSUPPORTED_FORMAT",
  "detail": "application/zip is not supported",
  "attempts": 1,
  "failed_at": "2026-12-28T10:00:02Z"
}
```

| `error_code` | Причина | Что делать backend |
| --- | --- | --- |
| `UNSUPPORTED_FORMAT` | Формат не поддерживается | Показать, что файл проверяется вручную |
| `UNREADABLE_FILE` | Файл повреждён, защищён паролем или ключ выходит за пределы хранилища | То же, при необходимости попросить новый файл |
| `CHECKSUM_MISMATCH` | Файл не совпадает с `sha256` | Проверить загрузку и отправить новое задание |
| `RETRIES_EXHAUSTED` | Четыре неудачные попытки: недоступно хранилище, распознавание не уложилось во время | Показать, что анализ недоступен. Задание лежит в `analysis.dlq` |

Поле `detail` предназначено для разработчика, показывать его пользователю не нужно.

## Гарантии

- На каждое принятое задание приходит итог. Исключение: файл, на котором процесс несколько раз аварийно завершился. Такое задание попадает в DLQ без ответа, поэтому backend считает задание неудачным, если итога нет 30 минут.
- Один и тот же итог может прийти дважды. Backend сохраняет его один раз по `job_id`.
- Порядок результатов не гарантируется.

## Изменение контракта

Лишние поля отклоняются намеренно: так в результат не попадёт оценка. Поэтому новое поле добавляется одновременно на обеих сторонах или вместе с новой версией схемы.
