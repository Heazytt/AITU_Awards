FROM ubuntu:24.04

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
       python3 python3-venv tesseract-ocr tesseract-ocr-kaz tesseract-ocr-rus \
    && rm -rf /var/lib/apt/lists/*

RUN python3 -m venv /opt/venv
ENV PATH=/opt/venv/bin:$PATH PYTHONUNBUFFERED=1

WORKDIR /srv
COPY pyproject.toml ./
COPY app ./app
RUN pip install --no-cache-dir .
COPY stub ./stub

RUN useradd --system worker
USER worker

CMD ["python", "-m", "app.main"]
