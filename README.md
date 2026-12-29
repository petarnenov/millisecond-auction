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

Set a variable before the command, for example `APP_PORT=8090 docker compose up --build --wait`, or in a `.env` file next
to `compose.yaml`, which git ignores.

PostgreSQL applies `DATABASE_PASSWORD` only to an empty data volume. To change it later, remove the data first.

**Development only:** `development-only` is a public default for a run on your own machine. The stack is not meant to be
hosted for others.
