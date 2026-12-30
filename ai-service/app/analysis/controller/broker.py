from dataclasses import dataclass

import pika
from pika.adapters.blocking_connection import BlockingChannel, BlockingConnection

from app.core.config import Settings

ATTEMPT_HEADER = "x-attempt"


@dataclass(frozen=True)
class Queues:
    requests: str
    results: str
    dlq: str
    retries: tuple[str, ...]

    @classmethod
    def from_settings(cls, settings: Settings) -> "Queues":
        base = f"{settings.queue_prefix}analysis"
        count = len(settings.retry_delays_s)
        retries = tuple(f"{base}.retry.{number}" for number in range(1, count + 1))
        return cls(f"{base}.requests", f"{base}.results", f"{base}.dlq", retries)


def connect(settings: Settings) -> BlockingConnection:
    parameters = pika.URLParameters(settings.amqp_url.get_secret_value())
    parameters.heartbeat = settings.amqp_heartbeat_s
    return pika.BlockingConnection(parameters)


def open_channel(
    connection: BlockingConnection, settings: Settings
) -> tuple[BlockingChannel, Queues]:
    channel = connection.channel()
    channel.confirm_delivery()
    queues = Queues.from_settings(settings)
    channel.queue_declare(queues.dlq, durable=True)
    channel.queue_declare(queues.results, durable=True)
    channel.queue_declare(
        queues.requests,
        durable=True,
        arguments={
            "x-queue-type": "quorum",
            "x-delivery-limit": settings.crash_limit,
            "x-dead-letter-exchange": "",
            "x-dead-letter-routing-key": queues.dlq,
        },
    )
    for name, delay in zip(queues.retries, settings.retry_delays_s, strict=True):
        channel.queue_declare(
            name,
            durable=True,
            arguments={
                "x-message-ttl": int(delay * 1000),
                "x-dead-letter-exchange": "",
                "x-dead-letter-routing-key": queues.requests,
            },
        )
    return channel, queues


def publish(channel: BlockingChannel, queue: str, body: bytes, attempt: int | None = None) -> None:
    properties = pika.BasicProperties(
        delivery_mode=pika.DeliveryMode.Persistent,
        content_type="application/json",
        headers={} if attempt is None else {ATTEMPT_HEADER: attempt},
    )
    channel.basic_publish("", queue, body, properties, mandatory=True)
