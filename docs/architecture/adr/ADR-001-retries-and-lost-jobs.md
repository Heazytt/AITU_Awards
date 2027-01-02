# ADR-001. Retries and lost jobs

- Status: accepted
- Date: 22 December 2026
- Requirements: FR-AI-08, FR-AI-09, NFR-02, NFR-03; risks RK-02 and RK-11

## Problem

Analysis takes from seconds to minutes and can fail. The worker can also be killed in the middle of a job. We need a way to repeat jobs that does not lose any of them.

## Criteria

- 0 lost jobs
- Failure visible within 30 minutes
- Long waiting does not block other jobs
- Little extra code and no new server

## Options

| Option | Result against the criteria | Choice |
| --- | --- | --- |
| A. Delay queues in RabbitMQ and late acknowledgement | 0 lost jobs. Waiting jobs do not block the worker. Needs four extra queues. | Selected |
| B. Retry inside the worker (sleep and try again) | Simplest code, but one bad job blocks the worker for up to 21 minutes, and the attempt number is lost after a restart. | Rejected |
| C. Job table in PostgreSQL | Easy to look at, but the AI service would need database access, polling and its own locking. | Rejected |

## Decision

Option A. The worker publishes the outcome, waits for the broker to confirm it, and only then acknowledges the job. Temporary errors go to retry queues with delays of 1, 5 and 15 minutes. The main queue is a quorum queue, because this type counts repeated deliveries, so a file that crashes the worker again and again is moved to the DLQ ([RabbitMQ documentation](https://www.rabbitmq.com/docs/quorum-queues)).

## Consequences

- No job was lost in the kill test, and other jobs continue during a delay.
- The same result can arrive twice. ADR-003 solves this.
- A job that crashes the worker every time goes to the DLQ without an AnalysisFailed message. The backend must mark jobs as failed after 30 minutes without a result.
- There is only one broker on one server. If its disk is lost, waiting jobs are lost too, and the backend has to send them again.
