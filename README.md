# Reddit clone

Java Spring Boot backend, React + TypeScript + Tailwind frontend, and PostgreSQL.
Local setup below assumes Ubuntu or WSL 2 Ubuntu.

## Dependencies

- Git
- JDK 25 (`java` and `javac` available in your terminal)
- Node.js 24+ and npm
- Docker Engine running, with the Docker Compose plugin

Maven is downloaded by the included wrapper. PostgreSQL 18 runs in Docker;
no separate Maven or PostgreSQL installation is needed. Application dependencies
are installed automatically by Maven and npm.

## Clone or update

First setup:

```bash
git clone https://github.com/TomasCanevaro/reddit-clone.git
cd reddit-clone
```

If already cloned, update from inside the repository:

```bash
git pull --ff-only
```

## Run locally

Use three terminals, each starting at the repository root.

**1. Database**

```bash
sudo docker compose up -d --wait
```

**2. Backend**

```bash
cd backend
./mvnw spring-boot:run
```

**3. Frontend**

```bash
cd frontend
npm ci
npm run dev
```

Open **http://localhost:5173**. Keep the backend and frontend terminals running.

The backend runs on port **8080** and PostgreSQL on **5433**. Local database
settings are already configured; no `.env` file is required. Database migrations
run automatically when the backend starts. Register an account in the app to begin.

## Stop

Use **Ctrl+C** in the backend and frontend terminals. From the repository root:

```bash
sudo docker compose stop
```

Database data is preserved in a Docker volume.
