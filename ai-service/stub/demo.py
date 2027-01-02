import argparse
import hashlib
import mimetypes
import uuid
from pathlib import Path

from app.analysis.controller import broker
from app.analysis.domain.contract import (
    AnalysisCompleted,
    AnalysisFailed,
    AnalysisRequested,
    result_adapter,
)
from app.core.config import Settings
from app.document.usecase.text import DOCX

mimetypes.add_type(DOCX, ".docx")


def request_for(path: Path, root: Path) -> AnalysisRequested:
    return AnalysisRequested(
        job_id=uuid.uuid4(),
        evidence_version_id=uuid.uuid4(),
        storage_key=path.relative_to(root).as_posix(),
        sha256=hashlib.sha256(path.read_bytes()).hexdigest(),
        mime_type=mimetypes.guess_type(path.name)[0] or "application/octet-stream",
    )


def describe(result: AnalysisCompleted | AnalysisFailed) -> str:
    if isinstance(result, AnalysisFailed):
        return f"FAILED {result.error_code} after {result.attempts} attempt(s)"
    if not result.achievements:
        return "no achievement found"
    return "; ".join(
        f"{found.criterion_code}, year {found.year}, page {found.page}: {found.passage}"
        for found in result.achievements
    )


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Plays the role of the backend: sends every file of a folder to the service."
    )
    parser.add_argument("folder", type=Path)
    parser.add_argument("--timeout", type=float, default=120)
    args = parser.parse_args()

    settings = Settings()
    connection = broker.connect(settings)
    channel, queues = broker.open_channel(connection, settings)
    jobs = {}
    for path in sorted(path for path in args.folder.rglob("*") if path.is_file()):
        request = request_for(path, args.folder)
        jobs[request.job_id] = path.name
        broker.publish(channel, queues.requests, request.model_dump_json().encode())
    if not jobs:
        raise SystemExit(f"no files in {args.folder}")
    print(f"sent {len(jobs)} jobs")

    for method, _, body in channel.consume(queues.results, inactivity_timeout=args.timeout):
        if method is None:
            break
        result = result_adapter.validate_json(body)
        channel.basic_ack(method.delivery_tag)
        name = jobs.pop(result.job_id, None)
        if name:
            print(f"{name}: {describe(result)}")
        if not jobs:
            break
    channel.cancel()
    connection.close()
    if jobs:
        raise SystemExit(f"no result for: {sorted(jobs.values())}")


if __name__ == "__main__":
    main()
