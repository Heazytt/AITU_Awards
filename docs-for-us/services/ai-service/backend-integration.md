# Подключение backend к AI-сервису

Пошаговая инструкция для Spring Boot 4.1. Все поля и коды ошибок описаны в [contracts.md](contracts.md).

Примеры не собирались вместе с backend. После добавления запустите `mvn test` и проверку из последнего раздела.

## 1. Запустить RabbitMQ и AI-сервис

Из корня репозитория:

```sh
docker compose up -d --build
```

| Адрес | Что это |
| --- | --- |
| `localhost:5672` | RabbitMQ для backend |
| `http://localhost:15672` | Панель RabbitMQ |

Логин и пароль задаются переменными `RABBITMQ_USER` и `RABBITMQ_PASSWORD` в корневом `.env`. Без них используются `aitu` и `local-only`.

## 2. Добавить зависимость и настройки

В `backend/pom.xml`, версию задаёт Spring Boot:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-amqp</artifactId>
</dependency>
```

В `application.yaml`:

```yaml
spring:
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USER:aitu}
    password: ${RABBITMQ_PASSWORD:local-only}
    publisher-confirm-type: correlated
    publisher-returns: true
    template:
      mandatory: true
    listener:
      simple:
        default-requeue-rejected: false
        retry:
          enabled: true
```

Backend не читает корневой `.env` сам, переменные нужно передать процессу.

## 3. Описать очереди

```java
package com.github.yakupovdev.aituawards.config;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiRabbitConfig {

    public static final String REQUESTS = "analysis.requests";
    public static final String RESULTS = "analysis.results";
    private static final String DEAD_LETTERS = "analysis.dlq";

    @Bean
    MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    Queue analysisRequests() {
        return QueueBuilder.durable(REQUESTS)
                .withArgument("x-queue-type", "quorum")
                .withArgument("x-delivery-limit", 3)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", DEAD_LETTERS)
                .build();
    }

    @Bean
    Queue analysisResults() {
        return QueueBuilder.durable(RESULTS).build();
    }

    @Bean
    Queue analysisDeadLetters() {
        return QueueBuilder.durable(DEAD_LETTERS).build();
    }
}
```

AI-сервис объявляет те же очереди с теми же параметрами, поэтому порядок запуска не важен.

## 4. Добавить классы сообщений

```java
package com.github.yakupovdev.aituawards.model.dto.ai;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

public record AnalysisRequested(
        @JsonProperty("type") String type,
        @JsonProperty("schema_version") int schemaVersion,
        @JsonProperty("job_id") UUID jobId,
        @JsonProperty("evidence_version_id") UUID evidenceVersionId,
        @JsonProperty("storage_key") String storageKey,
        @JsonProperty("sha256") String sha256,
        @JsonProperty("mime_type") String mimeType,
        @JsonProperty("requested_at") Instant requestedAt) {

    public static AnalysisRequested of(
            UUID jobId, UUID evidenceVersionId, String storageKey, String sha256, String mimeType) {
        return new AnalysisRequested("AnalysisRequested", 1, jobId, evidenceVersionId,
                storageKey, sha256, mimeType, Instant.now());
    }
}
```

Сервис не принимает лишние поля, поэтому не добавляйте в запись ничего сверх контракта.

Успешный результат и ошибку удобно читать одним классом. Поля другого вида сообщения будут равны `null`:

```java
package com.github.yakupovdev.aituawards.model.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record AnalysisResult(
        @JsonProperty("type") String type,
        @JsonProperty("schema_version") int schemaVersion,
        @JsonProperty("job_id") UUID jobId,
        @JsonProperty("evidence_version_id") UUID evidenceVersionId,
        @JsonProperty("achievements") List<Achievement> achievements,
        @JsonProperty("ocr_pages") List<Integer> ocrPages,
        @JsonProperty("model_version") String modelVersion,
        @JsonProperty("completed_at") Instant completedAt,
        @JsonProperty("error_code") String errorCode,
        @JsonProperty("detail") String detail,
        @JsonProperty("attempts") Integer attempts,
        @JsonProperty("failed_at") Instant failedAt) {

    public boolean completed() {
        return "AnalysisCompleted".equals(type);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Achievement(
            @JsonProperty("criterion_code") String criterionCode,
            @JsonProperty("year") Integer year,
            @JsonProperty("page") int page,
            @JsonProperty("passage") String passage) {
    }
}
```

## 5. Сохранить файл и отправить задание

Сервис читает файл по `storage_key` из общего хранилища. Пока это папка `ai-service/storage/`, она подключена к контейнеру только для чтения. Контрольная сумма считается по тем же байтам, которые сохранены:

```java
String sha256 = HexFormat.of().formatHex(
        MessageDigest.getInstance("SHA-256").digest(fileBytes));
```

```java
@Service
@RequiredArgsConstructor
public class AnalysisRequestPublisher {

    private final RabbitTemplate rabbitTemplate;

    public void send(AnalysisRequested request) {
        rabbitTemplate.convertAndSend(AiRabbitConfig.REQUESTS, request);
    }
}
```

Порядок действий после загрузки файла:

1. Сохранить файл, версию документа и запись `ai_check` с новым `job_id` и статусом ожидания.
2. Дождаться завершения транзакции, например через `@TransactionalEventListener(phase = AFTER_COMMIT)`.
3. Отправить `AnalysisRequested`.

Если отправить задание раньше, результат может прийти до появления записи в базе. Ошибка отправки не отменяет загрузку: документ остаётся доступен эксперту, а задание можно отправить позже.

## 6. Получить результат

```java
@Component
@RequiredArgsConstructor
public class AnalysisResultListener {

    private final AiCheckService aiCheckService;

    @RabbitListener(queues = AiRabbitConfig.RESULTS)
    public void onResult(AnalysisResult result) {
        aiCheckService.save(result);
    }
}
```

Правила для `save`:

- найти запись по `job_id`; если её нет, записать предупреждение в лог и закончить;
- если итог для этого `job_id` уже сохранён, ничего не делать: сообщение может прийти дважды;
- для `AnalysisCompleted` сохранить подсказки, `model_version` и время, для `AnalysisFailed` сохранить `error_code`;
- не менять баллы, статус заявки и решение эксперта.

Если итога нет 30 минут, отметьте проверку как неудачную. Это нужно для редкого случая, когда файл каждый раз обрывает процесс анализа. Достаточно задачи по расписанию:

```java
@Scheduled(fixedDelay = 60_000)
public void failExpiredChecks() {
    aiCheckService.failPendingOlderThan(Duration.ofMinutes(30));
}
```

## 7. Хранить подсказки

В одном файле может быть несколько достижений, поэтому предлагается отдельная таблица `AI_SUGGESTION` и новые поля `job_id`, `error_code` и `low_quality_pages` в `AI_CHECK`. Номера плохо прочитанных страниц (`low_quality_pages`) сервис пока не возвращает, поле остаётся пустым.

![Модель данных](../../../docs/diagrams/a2/a2_data.png)

| Поле результата | Куда сохранить |
| --- | --- |
| `job_id` | `AI_CHECK.job_id`, уникальное |
| `evidence_version_id`, `model_version`, `completed_at`, `error_code` | одноимённые поля `AI_CHECK` |
| `achievements[].criterion_code` | `AI_SUGGESTION.criterion_id` |
| `achievements[].year`, `page`, `passage` | `AI_SUGGESTION.extracted_achievement_year`, `source_page`, `source_excerpt` |

Код критерия состоит из блока и номера: `I.7` соответствует критерию с кодом `7` в блоке `I` активной версии правил. Если такого критерия нет, подсказку не нужно сохранять, а в лог стоит записать предупреждение.

## 8. Проверить год по двум правилам

Сервис возвращает только год. Backend сравнивает его с двумя периодами и показывает результат рядом с подсказкой:

| Проверка | Соответствует | Не соответствует | Недостаточно информации |
| --- | --- | --- | --- |
| Допустимые годы конкурса | Год внутри периода версии правил, границы включены | Год вне периода | Год равен `null` |
| Период работы в AITU | Год входит хотя бы в один подтверждённый период | Год не входит ни в один | Год равен `null` или периодов нет |

Результаты этих проверок относятся к каждой подсказке, поэтому поля `time_window_result` и `employment_period_result` удобнее хранить в `AI_SUGGESTION`.

На странице эксперта подсказка должна быть подписана как результат AI, вместе с `model_version`, страницей и фрагментом. Решение остаётся за экспертом.

## 9. Проверить обмен

1. Загрузить PDF через backend и убедиться, что файл появился в `ai-service/storage/`.
2. В панели RabbitMQ убедиться, что `analysis.requests` опустела, а `analysis.dlq` пуста.
3. Проверить, что подсказка появилась в базе.
4. Остановить сервис командой `docker compose stop ai-worker` и отправить ещё один файл. Загрузка должна пройти. После `docker compose start ai-worker` придёт результат.
5. Отправить ZIP-файл. Должен прийти `AnalysisFailed` с кодом `UNSUPPORTED_FORMAT`.

Проверить сервис без backend можно командой `docker compose run --rm demo`: она отправляет все файлы из `ai-service/storage/` и печатает ответы.

| Признак | Причина |
| --- | --- |
| `PRECONDITION_FAILED` в логе | Параметры очереди отличаются. Исправьте их и удалите очередь в панели, если в ней нет нужных сообщений |
| Задание сразу попало в `analysis.dlq` без ответа | Сообщение не соответствует контракту: лишнее поле, неверный `sha256` или пустой `storage_key` |
| `CHECKSUM_MISMATCH` | Сумма посчитана не по сохранённому файлу или записана в верхнем регистре |
| `RETRIES_EXHAUSTED` | Файла нет в хранилище по указанному ключу или не установлен Tesseract |
