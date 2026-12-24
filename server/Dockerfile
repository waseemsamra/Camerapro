FROM python:3.12-slim
WORKDIR /app
COPY style_service.py style_catalog.json wardrobe_api.py payment_api.py payout_api.py subscription_api.py marketplace_api.py social_api.py filter_api.py video_api.py ./
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg && rm -rf /var/lib/apt/lists/*
RUN pip install --no-cache-dir 'google-auth[requests]==2.40.3' 'cryptography==46.0.7' 'fal-client>=0.7,<1'
ENV PYTHONUNBUFFERED=1
RUN useradd --create-home --uid 10001 prolens
USER prolens
CMD ["python", "style_service.py"]

