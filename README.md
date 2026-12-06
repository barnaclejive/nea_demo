# Wind Fleet Monitor

A take-home exercise: monitoring for a fleet of wind farms. See `docs/` for the brief, the data analysis and the project log.

## Architecture

```
Browser ──login──> web-ui (:9300) ──X-API-Key──> api-service (:9301) ──JPA──> MySQL (:9302)
```

| Part | Port | What it is |
| --- | --- | --- |
| `web-ui` | 9300 | Spring Boot website: Thymeleaf pages styled with Bootstrap 5.3, form login. Has no database; everything comes from the API. |
| `api-service` | 9301 | Spring Boot REST API. The only service that talks to MySQL. Clients authenticate with an API key. |
| MySQL 8.4 | 9302 | Runs in Docker (`docker-compose.yml`). |

The ports are deliberately unusual so they do not collide with other software on the machine. Each can be changed with an environment variable (`WEB_PORT`, `API_PORT`, `DB_PORT`).

## Requirements

- JDK 21 or newer
- Docker

Maven is not required; the project includes the Maven wrapper (`./mvnw`). Python 3 is needed only to regenerate the synthetic data.

## Run it

```bash
docker compose up -d                        # 1. start MySQL
./mvnw -pl api-service spring-boot:run      # 2. start the API   (terminal 1)
./mvnw -pl web-ui spring-boot:run           # 3. start the site  (terminal 2)
```

Open http://localhost:9300 and sign in:

| Username | Password | Role |
| --- | --- | --- |
| `admin` | `admin123` | ADMIN |
| `operator` | `operator123` | OPERATOR |
| `viewer` | `viewer123` | VIEWER |

The home page shows whether the website can reach the API and whether the API can reach MySQL.

### Load data

The API creates its tables automatically at startup. To load a generated data folder, start the API with the folder's path (it loads, then keeps running):

```bash
python3 data_generator/generate_data.py --range 6m          # once, if data/ is empty
./mvnw -pl api-service spring-boot:run -Dspring-boot.run.arguments=--app.data-load.dir=../data
```

Loading is repeatable. At present it loads farms and turbines only; telemetry loading is the next step.

### In IntelliJ IDEA

Open the repository folder (or the root `pom.xml`) and let IntelliJ load the Maven project. It creates two modules, `api-service` and `web-ui`. Run configurations are provided in `.run/`: **api-service**, **web-ui**, **Full stack** (both), and **api-service (load data)**. Start MySQL first with `docker compose up -d`.

## Test

```bash
./mvnw test                                  # all tests; needs Docker (database tests start a throwaway MySQL)
./mvnw -pl api-service test                  # one module
./mvnw -pl web-ui test -Dtest=WebSecurityTest#homeRedirectsToLoginWhenSignedOut   # one test
```

## Call the API directly

```bash
curl -H "X-API-Key: dev-web-ui-api-key" http://localhost:9301/api/v1/status
curl http://localhost:9301/actuator/health     # the only endpoint that needs no key
```

## Configuration and security

Each module is configured in its `src/main/resources/application.yml`. Values written as `${NAME:default}` can be overridden with environment variables.

- **Website login:** users and roles are hard-coded in `web-ui`'s `application.yml`. This is a deliberate simplification for the exercise; a real deployment would use an identity provider.
- **API authentication:** each client application has its own API key (`app.security.api-clients` in `api-service`), sent in the `X-API-Key` header. The website's key is in its own `application.yml` and must match.
- **Database credentials:** held only by `api-service`.

All passwords and keys in this repository are development defaults. Override them with environment variables anywhere that is not a developer's machine.

## Synthetic data

`data_generator/generate_data.py` creates telemetry in the seed dataset's format. See `CLAUDE.md` for its options.
