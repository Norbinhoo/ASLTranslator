# ASLTranslator

Real-time American Sign Language (ASL) word recognition for Android. The app captures live camera frames, sends them to a Python backend, and displays the recognized sign and its confidence as text.

# Docker Setup and Usage

This document explains how to build, run, test, and stop the backend application using Docker Compose.

## Prerequisites

Install the following software:

- Docker Desktop
- Docker Compose (included with modern Docker Desktop installations)

Make sure Docker Desktop is running before executing Docker commands.

## Project Structure

The backend project:

    Backend/
    ├── Dockerfile
    ├── compose.yaml
    ├── requirements.txt
    ├── app.py
    ├── config.py
    ├── gesture_model.pkl      (download separately, see below)
    └── hand_landmarker.task

- `Dockerfile` defines the Python environment and system dependencies.
- `compose.yaml` configures and runs the backend container.
- `requirements.txt` lists Python dependencies.
- `app.py` creates the Flask application and registers the recognition API.

The live recognizer does not use the optional `Backend/lib` downloads.

## Downloading the Model

The trained model (`gesture_model.pkl`, about [XXX] MB) is too large for the repository, so it must be downloaded separately before starting the backend.

1. Download the file from Google Drive: https://drive.google.com/file/d/1UURFg6YAf3sVxkiunniArlYPjJyB59B0/view?usp=sharing
2. Place it in the `Backend/` folder, so that the path is `Backend/gesture_model.pkl`.
3. Continue with the steps below.

The `hand_landmarker.task` file is included in the repository.

## Starting the Backend

Open PowerShell and navigate to the backend directory:

    cd ASLTranslator/Backend

Build the Docker image and start the backend:

    docker compose up --build

Build and start in detached mode:

    docker compose up -d --build

### Check Container Status

    docker compose ps

The application listens on port 5000. Check that it is ready at
http://localhost:5000/api/health.

Note: The root URL (`/`) may return `404 Not Found` because the application does not define a homepage. This does not necessarily indicate a problem.

## Stopping the Backend

To stop and remove the project's containers and default network:

    docker compose down

## Viewing Logs

To view the latest logs:

    docker compose logs --tail=100 backend

To follow logs continuously:

    docker compose logs -f backend

Press `Ctrl+C` to stop following the logs. This does not stop the container.

Successful startup should include messages similar to:

    Starting gunicorn
    Listening at: http://0.0.0.0:5000
    Booting worker

MediaPipe may also print TensorFlow Lite informational messages and warnings. These are not necessarily errors.

## Testing the Backend

The backend provides the following endpoint:

| Property | Value |
|---|---|
| Method | `POST` |
| Endpoint | `/api/predict` (also available at `/predict`) |
| Content type | `multipart/form-data` |
| Image field | `image` |
| Port | `5000` |

The `GET /api/health` endpoint returns `{"status":"ok"}` when the application
has started successfully.

The endpoint accepts an image, processes it using OpenCV, detects hands with
MediaPipe, and returns the model prediction. It does not save camera frames or
recognition history. The Android app sends a session ID with each frame so the
backend can keep that client's temporal recognition state separate.

### Test with PowerShell

Use an image containing a clearly visible hand. Replace the example path with the actual location of your image.

    curl.exe -i -X POST `
      -F "image=@C:\path\to\hand.jpg" `
      -F "session=manual-test" `
      http://localhost:5000/predict

### Expected Response

When a stable hand sign is recognized:

    {
      "status": "success",
      "prediction": "No",
      "stable": true,
      "confidence": 0.9
    }

While a prediction is being stabilized, `status` is `pending`.

When no hand is detected:

    {
      "status": "success",
      "prediction": "Nem található kéz",
      "stable": false,
      "confidence": 0.0
    }

Only the labels present in `gesture_model.pkl` can be recognized. The backend
derives the required number of frames from the model (63 features per frame).
The included training script creates eight-frame models; the backend collects
the required frame window before predicting with a multi-frame model.

If the image is missing or invalid, the endpoint returns an HTTP 400 response.

## Rebuilding After Code or Dependency Changes

After modifying `requirements.txt`, the Dockerfile, or other files included in the image, rebuild the backend:

    docker compose up -d --build

For a clean rebuild without using cached build layers:

    docker compose build --no-cache backend
    docker compose up -d --force-recreate backend

Use the `--no-cache` option when you suspect a dependency or system-library change has not been applied correctly.

## Starting the Backend Locally

To run the backend without Docker, open a terminal in the project root and execute:

    cd ASLTranslator/Backend
    python app.py
