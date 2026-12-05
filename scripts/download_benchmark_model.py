# As Above, So Below. As Within, So Without.
# The Future Dictates the Past and the Past is Always Present.

import hashlib
import os
from pathlib import Path
from urllib.request import Request, urlopen

REVISION = "9217f5db79a29953eb74d5343926648285ec7e67"
NAME = "qwen2.5-0.5b-instruct-q4_k_m.gguf"
SIZE = 491400032
SHA256 = "74a4da8c9fdbcd15bd1f6d01d621410d31c6fc00986f5eb687824e7b93d7a9db"
URL = f"https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF/resolve/{REVISION}/{NAME}"
DESTINATION = Path(r"D:\MemoirForge-WO003\models") / NAME


def digest(path: Path) -> str:
    checksum = hashlib.sha256()
    with path.open("rb") as source:
        for chunk in iter(lambda: source.read(1024 * 1024), b""):
            checksum.update(chunk)
    return checksum.hexdigest()


def main() -> None:
    DESTINATION.parent.mkdir(parents=True, exist_ok=True)
    if DESTINATION.exists():
        if DESTINATION.stat().st_size == SIZE and digest(DESTINATION) == SHA256:
            print(f"Verified existing {DESTINATION}: {SIZE} bytes, sha256={SHA256}")
            return
        raise RuntimeError("An existing model failed verification; it was not overwritten.")
    partial = DESTINATION.with_suffix(".gguf.wo003-part")
    checksum = hashlib.sha256()
    received = 0
    milestone = 0
    try:
        request = Request(URL, headers={"User-Agent": "SovereignMemoirForge-WO003/1"})
        with urlopen(request, timeout=60) as response, partial.open("xb") as output:
            length = response.headers.get("Content-Length")
            if length is not None and int(length) != SIZE:
                raise RuntimeError("Publisher Content-Length did not match the pinned artifact.")
            while chunk := response.read(1024 * 1024):
                if received == 0 and not chunk.startswith(b"GGUF"):
                    raise RuntimeError("The response is not GGUF.")
                received += len(chunk)
                if received > SIZE:
                    raise RuntimeError("Download exceeded the pinned size.")
                output.write(chunk)
                checksum.update(chunk)
                if received // (32 * 1024 * 1024) > milestone:
                    milestone = received // (32 * 1024 * 1024)
                    print(f"{received}/{SIZE} bytes", flush=True)
            output.flush()
            os.fsync(output.fileno())
        if received != SIZE or checksum.hexdigest() != SHA256:
            raise RuntimeError("The model failed pinned size/SHA-256 verification.")
        os.replace(partial, DESTINATION)
        print(f"Verified {DESTINATION}: {SIZE} bytes, sha256={SHA256}")
    finally:
        if partial.exists():
            partial.unlink()


if __name__ == "__main__":
    main()
