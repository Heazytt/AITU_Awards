# Connecting the Backend to the AI Service

Step-by-step guide for Spring Boot 4.1. All fields and error codes are described in [contracts.md](contracts.md).

The examples have not been compiled with the backend. After adding them, run `mvn test` and the check from the last section.

## 1. Start RabbitMQ and the AI Service

From the repository root:

```sh
docker compose up -d --build
```

| Address | Purpose |
| --- | --- |
| `localhost:5672` | RabbitMQ for the backend |
| `http://localhost:15672` | RabbitMQ management page |

`RABBITMQ_USER` and `RABBITMQ_PASSWORD` in the root `.env` set the login and password. Without them, `aitu` and `local-only` are used.

## 2. Add the Dependency and Settings

In `backend/pom.xml`; Spring Boot manages the version:

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-amqp</artifactId>
</dependency>
```

In `application.yaml`:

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

The backend does not read the root `.env` itself, so the variables must be supplied to its process.

## 3. Declare the Queues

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

The AI service declares the same queues with the same parameters, so the start order does not matter.

## 4. Add the Message Classes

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

The service rejects extra fields, so do not add anything beyond the contract to this record.

It is convenient to read a successful result and a failure with one class. The fields of the other message type are `null`:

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

## 5. Save the File and Send the Job

The service reads the file by `storage_key` from a shared storage. For now it is the folder `ai-service/storage/`, mounted into the container as read-only. The checksum is calculated from the same bytes that were saved:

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

Order of actions after an upload:

1. Save the file, the evidence version, and an `ai_check` record with a new `job_id` and a pending status.
2. Wait for the transaction to commit, for example with `@TransactionalEventListener(phase = AFTER_COMMIT)`.
3. Send `AnalysisRequested`.

If the job is sent earlier, the result can arrive before the record exists in the database. A sending error does not cancel the upload: the document stays available to the expert and the job can be sent later.

## 6. Receive the Result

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

Rules for `save`:

- find the record by `job_id`; if there is none, log a warning and stop;
- if the outcome for this `job_id` is already saved, do nothing: a message can arrive twice;
- for `AnalysisCompleted`, save the suggestions, `model_version`, and time; for `AnalysisFailed`, save `error_code`;
- do not change points, the application status, or the decision of the expert.

If there is no outcome for 30 minutes, mark the check as failed. This covers the rare case when a file crashes the analysis process every time. A scheduled task is enough:

```java
@Scheduled(fixedDelay = 60_000)
public void failExpiredChecks() {
    aiCheckService.failPendingOlderThan(Duration.ofMinutes(30));
}
```

## 7. Store the Suggestions

One file can contain several achievements, so a separate table `AI_SUGGESTION` and the new fields `job_id`, `error_code`, and `low_quality_pages` in `AI_CHECK` are proposed. The service does not return the numbers of badly read pages (`low_quality_pages`) yet, so the field stays empty.

![Data model](../../diagrams/a2/a2_data.png)

| Result field | Where to save it |
| --- | --- |
| `job_id` | `AI_CHECK.job_id`, unique |
| `evidence_version_id`, `model_version`, `completed_at`, `error_code` | fields of `AI_CHECK` with the same names |
| `achievements[].criterion_code` | `AI_SUGGESTION.criterion_id` |
| `achievements[].year`, `page`, `passage` | `AI_SUGGESTION.extracted_achievement_year`, `source_page`, `source_excerpt` |

The criterion code consists of a block and a number: `I.7` is the criterion with code `7` in block `I` of the active rule set. If there is no such criterion, do not save the suggestion and log a warning.

## 8. Check the Year Against Two Rules

The service returns only the year. The backend compares it with two periods and shows the outcome next to the suggestion:

| Check | Meets | Does not meet | Insufficient information |
| --- | --- | --- | --- |
| Eligible years of the competition | The year is inside the period of the rule set, borders included | The year is outside the period | The year is `null` |
| Employment period at AITU | The year is inside at least one confirmed period | The year is outside all periods | The year is `null` or there are no periods |

The outcomes belong to each suggestion, so it is better to keep `time_window_result` and `employment_period_result` in `AI_SUGGESTION`.

On the expert page the suggestion must be labelled as an AI result and shown with `model_version`, the page, and the passage. The expert decides.

## 9. Check the Exchange

1. Upload a PDF through the backend and make sure that the file appeared in `ai-service/storage/`.
2. In RabbitMQ management, make sure that `analysis.requests` is empty and `analysis.dlq` has no messages.
3. Check that the suggestion appeared in the database.
4. Stop the service with `docker compose stop ai-worker` and send another file. The upload must succeed. After `docker compose start ai-worker` the result arrives.
5. Send a ZIP file. `AnalysisFailed` with the code `UNSUPPORTED_FORMAT` must arrive.

`docker compose run --rm demo` checks the service without the backend: it sends every file from `ai-service/storage/` and prints the answers.

| Sign | Reason |
| --- | --- |
| `PRECONDITION_FAILED` in the log | Queue parameters differ. Correct them and delete the queue on the management page if it has no needed messages |
| A job went to `analysis.dlq` at once without an answer | The message does not match the contract: an extra field, a wrong `sha256`, or an empty `storage_key` |
| `CHECKSUM_MISMATCH` | The checksum was not calculated from the saved file or is written in upper case |
| `RETRIES_EXHAUSTED` | There is no file with this key in the storage, or Tesseract is not installed |
