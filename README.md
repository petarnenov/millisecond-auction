# millisecond-auction

A browser arena where bots bid against each other for CPU time. This repository runs it locally: the web app, the API, two
isolated bot runners and PostgreSQL. See [INTENT.md](INTENT.md) for the rules of the auction and the plans.

## Prerequisites

- Docker with Docker Compose, running, with at least 2 CPUs.
- Network access for the first build.

## Run

```sh
docker compose up --build --wait
```

The command returns when every service is healthy. The app is then at <http://localhost:8088>; it starts a match of the
house bots and shows it live, in a 3D arena and in tables. Under the arena you can pause the playback, play it backwards
or choose a round, and read why each bid of that round won or lost. The link "Write a strategy" opens the editor: change
the sample, validate it, save it and start a practice match or a tournament against the house bots you choose. The page of
the tournament lists its matches with their results and opens each as a live view or a replay, except a match that ended
without a result. The link "Leaderboard" shows the ratings, which change when a tournament ends.

The API also runs a round-robin tournament between any 2 to 8 strategy versions. List the versions, start it, follow it by
its `tournamentId` and read the ratings when it has ended:

```sh
curl http://localhost:8088/api/strategies
curl -H 'Content-Type: application/json' http://localhost:8088/api/tournaments \
  -d '{"strategyVersionIds": ["<versionId>", "<versionId>"], "seed": 1, "thinkingFee": {"credits": 1, "instructions": 1000}}'
curl http://localhost:8088/api/tournaments/<tournamentId>
curl http://localhost:8088/api/leaderboard
```

Stop it, keeping the stored matches and strategies:

```sh
docker compose down
```

Remove the stored data too:

```sh
docker compose down --volumes
```

## Settings

| Variable            | Default            | Meaning |
| ------------------- | ------------------ | ------- |
| `APP_PORT`          | `8088`             | port of the app, reachable from this machine only |
| `DATABASE_PASSWORD` | `development-only` | password of the database of this stack |
| `ARGUSLOG_DSN`      | empty              | Arguslog address for errors of the API; empty turns reporting off |
| `VITE_ARGUSLOG_DSN` | empty              | Arguslog address for errors of the web app; empty turns reporting off |
| `GIT_SHA`           | `dev`              | release that both report |

Set a variable before the command, for example `APP_PORT=8090 docker compose up --build --wait`, or in a `.env` file next
to `compose.yaml`, which git ignores.

The two Arguslog addresses differ when Arguslog runs on this machine. The browser reaches it at `localhost`, but in the
container of the API that name means the container. Use the IP address of the host there, which is `192.168.65.254` by
default in Docker Desktop. The name `host.docker.internal` does not work with an Arguslog without TLS, because the SDK then
uses `https`:

```sh
ARGUSLOG_DSN=arguslog://<key>@192.168.65.254:8080/api/<project>
VITE_ARGUSLOG_DSN=arguslog://<key>@localhost:8080/api/<project>
```

`VITE_ARGUSLOG_DSN` and `GIT_SHA` become part of the web app when it is built, so start with `--build` after changing them.

PostgreSQL applies `DATABASE_PASSWORD` only to an empty data volume. To change it later, remove the data first.

**Development only:** `development-only` is a public default for a run on your own machine. The stack is not meant to be
hosted for others.
