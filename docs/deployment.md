# Deployment and rollback

## Run everything

1. Create `.env` from `.env.example` and set a strong `MSSQL_SA_PASSWORD`
   (at least 8 characters, with upper case, lower case, a digit and a symbol).
   Optionally set `ELECTROCO_SECRET` (the ElectroCo v2 signing secret). Secrets are never in the code.
2. Start: `docker compose up -d --build`
3. Check: `docker compose ps`. Every service must show `healthy`.
4. Application health: `curl http://localhost:8080/actuator/health` returns `{"status":"UP"}`.

Services: `database` (SQL Server, 1433), `application` (8080), and the mock billers
`mock-electroco` (9001), `mock-aquaco` (9002), `mock-topupnet` (9003).

## Health checks

| Service | Check |
|---|---|
| application | GET `/actuator/health` returns UP |
| database | `sqlcmd` runs `SELECT 1` |
| each mock | TCP port answers |

The application starts only after the database and the three mocks are healthy.

## Mock behaviour (for the demo)

Change the mode without touching the code, then recreate the mock:

    $env:TOPUPNET_MODE="duplicate"; docker compose up -d mock-topupnet   # same callback twice (hard case 6)
    $env:AQUACO_MODE="delay";       docker compose up -d mock-aquaco     # biller too slow (hard case 2)

## Rollback

Every build is tagged with `APP_VERSION`, so an older image can be started again.

Deploy a release:

    git tag v1.0
    $env:APP_VERSION="v1.0"; docker compose up -d --build

Roll back to the previous release:

    git checkout v0.9
    $env:APP_VERSION="v0.9"; docker compose up -d --build application

Only the `application` container is replaced. The database volume `sqlserver_data` is kept,
so no data is lost. If a release changed the database schema, roll the schema back first
(database migrations are owned by Teammate A).

Check after a rollback: `docker compose ps` shows `application` healthy, and
`curl http://localhost:8080/actuator/health` returns UP.
