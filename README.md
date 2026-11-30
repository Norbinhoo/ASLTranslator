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
    ├── gesture_model.pkl
    └── hand_landmarker.task

- `Dockerfile` defines the Python environment and system dependencies.
- `compose.yaml` configures and runs the backend container.
- `requirements.txt` lists Python dependencies.
- `app.py` creates the Flask application and registers the `/predict` endpoint.

## Starting the Backend

Open PowerShell and navigate to the backend directory:

    cd SoftwareProject/Backend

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

The endpoint accepts an image, processes it using OpenCV, and uses MediaPipe to detect hands.

### Test with PowerShell

Use an image containing a clearly visible hand. Replace the example path with the actual location of your image.

    curl.exe -i -X POST `
      -F "image=@C:\path\to\hand.jpg" `
      http://localhost:5000/predict

### Expected Response

When a hand is detected:

    {
      "status": "success",
      "prediction": "1 kéz érzékelve a szerveren!",
      "hand_detected": true
    }

When no hand is detected:

    {
      "status": "success",
      "prediction": "Nem látszódik kéz",
      "hand_detected": false
    }

The number of detected hands may vary depending on the image.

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

    cd SoftwareProject/Backend
    python app.py
