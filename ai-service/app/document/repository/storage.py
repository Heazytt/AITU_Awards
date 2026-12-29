import hashlib
from abc import ABC, abstractmethod
from pathlib import Path

from app.core.errors import PermanentError, TransientError


class BaseStorage(ABC):
    def load(self, key: str, sha256: str) -> bytes:
        data = self.read(key)
        if hashlib.sha256(data).hexdigest() != sha256:
            raise PermanentError(
                "CHECKSUM_MISMATCH", "file does not match the SHA-256 in the request"
            )
        return data

    @abstractmethod
    def read(self, key: str) -> bytes: ...


class LocalStorage(BaseStorage):
    def __init__(self, root: str | Path) -> None:
        self.root = Path(root).resolve()

    def read(self, key: str) -> bytes:
        path = (self.root / key).resolve()
        if not path.is_relative_to(self.root):
            raise PermanentError("UNREADABLE_FILE", "storage key points outside the storage")
        try:
            return path.read_bytes()
        except OSError as error:
            raise TransientError(f"storage read failed: {type(error).__name__}") from error
