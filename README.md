# Wind Fleet Monitor

A take-home exercise: a monitoring application for a fleet of wind farms. Operators sign in to a website that shows a fleet overview, farm comparison, turbine drill-down and detected anomalies, built from 5-minute turbine telemetry.

**Start with the [project log](docs/project_log.md).** It is the key record of how this was built: the decisions and why, the assumptions, how AI was used and checked at each phase, and what I would do with more time.

The two written deliverables are short and link back to it: the [design overview](docs/design_overview.md) and the [AI usage summary](docs/ai_usage_summary.md).

The exercise brief, the data model, the API contract, the UI plan and screenshots of the pages are also in `docs/`.

```
Browser ──login──> web-ui (:9300) ──X-API-Key──> api-service (:9301) ──JPA──> MySQL (:9302)
```

| Part | Port | What it is |
| --- | --- | --- |
| `web-ui` | 9300 | Spring Boot website: Thymeleaf pages styled with Bootstrap 5.3, form login. Has no database; everything comes from the API. |
| `api-service` | 9301 | Spring Boot REST API. The only service that talks to MySQL. Clients authenticate with an API key. |
| MySQL 8.4 | 9302 | Runs in Docker. |

There are two ways to run it:

- **A. Everything in Docker** (recommended for a first look): needs only Docker.
- **B. Developer mode**: MySQL in Docker, the two services run with the Maven wrapper or from an IDE.

## Prerequisites

| | A. Everything in Docker | B. Developer mode |
| --- | --- | --- |
| Docker with Compose v2 (Docker Desktop, or Docker Engine with the compose plugin) | required | required |
| JDK 21 or newer | not needed | required |
| Python 3 (standard library only) | optional (can generate the data in Docker instead) | required to generate the data |

Maven is not required: the project includes the Maven wrapper (`./mvnw`, or `mvnw.cmd` on Windows). The commands below are for macOS and Linux shells; on Windows use WSL or Git Bash, or adapt them to PowerShell.

## Get the code

```bash
git clone <repository-url> nea_demo      # or unzip the archive
cd nea_demo
```

All commands in this guide are run from this folder.

The repository does not contain telemetry data. The `data/` folder is empty until you generate it (step 1 below).

## A. Quick start: everything in Docker

### 1. Generate data

The application reads synthetic telemetry from `data/`. Generate it once:

```bash
python3 data_generator/generate_data.py --range 14d     # quick try: 14 days, about 1.2 million readings
python3 data_generator/generate_data.py --range 6m      # full set: 6 months
```

Without Python on the host, run the same script in a container:

```bash
docker compose run --rm generate-data --range 14d
```

Notes:

- The full 6 months is about 1.2 GB of CSV and 16 million readings, and takes about 8 minutes to load into MySQL in step 2. Use `--range 14d` to see the application working in under a minute.
- The script refuses to write over existing data. Add `--overwrite` to replace it; if that data was already loaded into MySQL, also reset the database (see [Stopping and cleaning up](#stopping-and-cleaning-up)), because files that were already loaded are not loaded again.
- On Linux, files written by the `generate-data` container are owned by root.
- You can skip this step. The application then starts with an empty database.

### 2. Build and start

```bash
docker compose --profile app up --build
```

This builds the two application images (the first build downloads Maven and the dependencies, so allow a few minutes), then starts MySQL, the API and the website in that order. Add `-d` to run in the background; follow the logs with `docker compose --profile app logs -f`.

At startup the API creates its tables and, if `data/` contains generated data, loads it: farms, turbines and every telemetry file, then it builds the summary tables and detects anomalies. Progress is logged one line per file (`[12/185] 2026-06-12.csv: ...`) and ends with `Telemetry load finished`. The website is usable while the load runs, but shows partial data until it finishes.

Loading is repeatable. Each loaded file is recorded in the `import_file` table and skipped on later starts, so restarting is quick and an interrupted load resumes where it stopped.

### 3. Open the website

Open http://localhost:9300 and sign in:

| Username | Password | Role |
| --- | --- | --- |
| `admin` | `admin123` | ADMIN |
| `operator` | `operator123` | OPERATOR |
| `viewer` | `viewer123` | VIEWER |

The home page shows whether the website can reach the API and whether the API can reach MySQL.

### How the Docker setup works

- `Dockerfile` is one multi-stage file used for both services (`MODULE` and `PORT` are build arguments). The build stage uses a JDK 21 image and the Maven wrapper; the runtime stage is a JRE 21 Alpine image that runs the jar as a non-root user.
- `docker-compose.yml` defines everything. The API and website are in the `app` profile, which is why they start only with `--profile app`. The API waits until MySQL is healthy and the website waits until the API is healthy.
- Inside the Docker network the services reach each other by name (`mysql:3306`, `api-service:9301`). Only the published host ports are 9300, 9301 and 9302.
- `./data` is mounted read-only into the API container at `/data`. The API loads it when `/data/farms.csv` exists.

## B. Developer mode

MySQL runs in Docker; the two services run on the host.

```bash
docker compose up -d                        # 1. start MySQL only
./mvnw -pl api-service spring-boot:run      # 2. start the API   (terminal 1)
./mvnw -pl web-ui spring-boot:run           # 3. start the site  (terminal 2)
```

Then open http://localhost:9300 and sign in as above.

To load data, start the API with the data folder's path instead (it loads, then keeps running):

```bash
python3 data_generator/generate_data.py --range 6m          # once, if data/ is empty
./mvnw -pl api-service spring-boot:run -Dspring-boot.run.arguments=--app.data-load.dir=../data
```

Do not run both modes at once: they use the same ports and the same database.

### In IntelliJ IDEA

Open the repository folder (or the root `pom.xml`) and let IntelliJ load the Maven project. It creates two modules, `api-service` and `web-ui`. Run configurations are provided in `.run/`: **api-service**, **web-ui**, **Full stack** (both), and **api-service (load data)**. Start MySQL first with `docker compose up -d`.

## The MySQL database

There is no custom database image. Compose pulls the stock `mysql:8.4` image from Docker Hub.

- **First start:** the image's own startup script creates the database (`nea_demo`) and the application user (`nea_app`) from the `MYSQL_*` environment variables set in `docker-compose.yml`. This happens only when the data volume is empty.
- **Tables:** created by the API at startup from its entity classes (Hibernate `ddl-auto: update`). There are no SQL scripts to run.
- **Storage:** the data lives in a named Docker volume, `nea-demo_mysql-data`, so it survives stopping, removing and recreating the container.
- **Reset:** `docker compose --profile app down -v` deletes the volume. The next start creates an empty database, and the data is loaded again.

To open a SQL prompt:

```bash
docker compose exec mysql mysql -unea_app -pnea_dev_password nea_demo
```

MySQL was chosen to stay inside the exercise's time budget. A time-series database (for example TimescaleDB) is what this telemetry would use in production; see `docs/data_model.md`.

## Tests

The tests run on the host and need a JDK and Docker (the database tests start a throwaway MySQL with Testcontainers). They are not run during the Docker image build.

```bash
./mvnw test                                  # all tests
./mvnw -pl api-service test                  # one module
./mvnw -pl web-ui test -Dtest=WebSecurityTest#homeRedirectsToLoginWhenSignedOut   # one test
```

To score anomaly detection against the generator's labels (needs Python 3 and loaded data):

```bash
docker compose exec -T mysql mysql -N -unea_app -pnea_dev_password nea_demo -e \
  "SELECT t.code, a.type, a.started_at, a.ended_at FROM anomaly a JOIN turbine t ON t.id = a.turbine_id" \
  | python3 data_generator/score_detection.py
```

The labels in `data/ground_truth/` are used only by this script. The application never reads them.

## Call the API directly

```bash
curl -H "X-API-Key: dev-web-ui-api-key" http://localhost:9301/api/v1/status
curl http://localhost:9301/actuator/health     # the only endpoint that needs no key
```

The endpoints are described in `docs/api_contract.md`.

## Configuration and security

Each module is configured in its `src/main/resources/application.yml`. Values written as `${NAME:default}` can be overridden with environment variables. In Docker mode, set them in the shell or in a `.env` file next to `docker-compose.yml`; compose passes them to the right containers.

| Variable | Default | Used for |
| --- | --- | --- |
| `WEB_PORT`, `API_PORT`, `DB_PORT` | 9300, 9301, 9302 | Host ports |
| `DB_NAME`, `DB_USER`, `DB_PASSWORD` | `nea_demo`, `nea_app`, `nea_dev_password` | Database and the API's login to it |
| `DB_ROOT_PASSWORD` | `nea_dev_root_password` | MySQL root password |
| `WEB_UI_API_KEY` | `dev-web-ui-api-key` | The website's API key (used by both services) |
| `ADMIN_PASSWORD`, `OPERATOR_PASSWORD`, `VIEWER_PASSWORD` | see the logins table | Website passwords |

Example `.env`:

```
WEB_PORT=8300
WEB_UI_API_KEY=a-long-random-value
ADMIN_PASSWORD=something-better
```

The database name, user and passwords are applied by MySQL only when its volume is first created. To change them later, reset the database with `down -v`.

- **Website login:** users and roles are hard-coded in `web-ui`'s `application.yml`. This is a deliberate simplification for the exercise; a real deployment would use whatever security and authentication mechanism the organisation already has or requires.
- **API authentication:** each client application has its own API key (`app.security.api-clients` in `api-service`), sent in the `X-API-Key` header. The website's key is in its own `application.yml` and must match.
- **Database credentials:** held only by `api-service`.

All passwords and keys in this repository are development defaults. Override them anywhere that is not a developer's machine.

## Stopping and cleaning up

```bash
docker compose --profile app down                 # stop and remove the containers; the database is kept
docker compose --profile app down -v              # the same, and delete the database
docker compose --profile app down -v --rmi local  # the same, and delete the two built images
```

In developer mode, stop the two services with Ctrl+C. `docker compose down` stops MySQL; `--profile app` is harmless there and can be left in.

The generated files in `data/` are ordinary files; delete them by hand if you no longer need them.

## Troubleshooting

- **"port is already allocated" or "address already in use":** something else is using 9300, 9301 or 9302 (possibly this project's other mode). Pick other host ports: `WEB_PORT=8300 API_PORT=8301 DB_PORT=8302 docker compose --profile app up --build`, then open http://localhost:8300. In developer mode, set the same variables for `docker compose` and for both `./mvnw` commands.
- **The API does not start, or fails with a database connection error:** in Docker mode the API is started only after MySQL reports healthy, which takes 10 to 30 seconds on a first start; check `docker compose ps` and `docker compose logs mysql`. In developer mode the API does not wait: start MySQL first, wait until `docker compose ps` shows it as `healthy`, then start the API.
- **The home page shows the API or database as not connected:** the website is running but cannot reach the API, or the API cannot reach MySQL. Check `docker compose --profile app ps` and the API's log.
- **"Access denied" from MySQL after changing `DB_USER` or `DB_PASSWORD`:** the volume was created with the old values. Reset it with `docker compose --profile app down -v`.
- **Data is not loaded:** check that `data/farms.csv` exists, then restart the API (`docker compose --profile app restart api-service`) and watch its log. After regenerating data with `--overwrite`, reset the database first.
- **The load is slow or MySQL is killed during it:** give Docker more memory (Docker Desktop: Settings, Resources). 4 GB or more is recommended for the full 6-month load; the 14-day set needs much less.
- **The image build fails while downloading:** the build stage needs internet access to Maven Central. Run the command again; downloads that completed are cached.

## Synthetic data

`data_generator/generate_data.py` creates telemetry in the seed dataset's format, with the same kinds of data problems (missing and late readings, three types of anomaly). Run it with `--help` for its options. `docs/data_quality_examples.md` describes the problems it reproduces.
