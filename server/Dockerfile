FROM python:3.12-slim
WORKDIR /app
COPY style_service.py wardrobe_api.py ./
ENV PYTHONUNBUFFERED=1
RUN useradd --create-home --uid 10001 prolens
USER prolens
CMD ["python", "style_service.py"]
