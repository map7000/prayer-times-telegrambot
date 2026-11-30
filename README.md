# Prayer Times Telegram Bot

The Telegram Prayer Time Bot provides accurate prayer times based on the user's
location and preferred calculation method, directly inside Telegram.

## Features

- **Location-based prayer times** — users share a location and the bot looks up
  the IANA timezone and prayer times.
- **Custom calculation methods** — choose from the methods exposed by the
  timeskeeper API.
- **Simple and ad-free** — no additional app to install.
- **Accessible anywhere** — works on any device with Telegram.
- **Usage events** — user, location and command events are persisted to
  PostgreSQL for later analysis.

## Architecture

The bot calls
[`prayer-times-timeskeeper`](https://github.com/map7000/prayer-times-timeskeeper)
for prayer times and timezone lookups. Request/response types come from
[`prayer-times-openapi`](https://github.com/map7000/prayer-times-openapi).

## Build

Install the shared OpenAPI models first:

```sh
# in ../prayer-times-openapi
./mvnw install
```

Then build the bot:

```sh
./mvnw verify
./mvnw package
```

## Run

The bot requires a Telegram bot token and a PostgreSQL database.

```sh
export BOT_TOKEN=...
export DATABASE_URL=jdbc:postgresql://localhost:5432/postgres
export DATABASE_USERNAME=postgres
export DATABASE_PASSWORD=postgres
export TIMESKEEPER_URL=http://localhost:8080/api/prayer-times
export LOCATION_URL=http://localhost:8080/api/location

java -jar target/prayer-times-telegrambot-1.0.0-SNAPSHOT.jar
```

| Environment variable | Default | Description |
| --- | --- | --- |
| `BOT_TOKEN` | — (required) | Telegram bot token |
| `TIMESKEEPER_URL` | `http://localhost:8080/api/prayer-times` | Timeskeeper prayer times endpoint |
| `LOCATION_URL` | `http://localhost:8080/api/location` | Timeskeeper location endpoint |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/postgres` | PostgreSQL JDBC URL |
| `DATABASE_USERNAME` | `postgres` | Database user |
| `DATABASE_PASSWORD` | `postgres` | Database password |

## Container

```sh
./mvnw package
docker build -t prayer-times-telegrambot .
```

Deployment assets (Helm chart) are maintained in
[`prayer-times-infrastructure`](https://github.com/map7000/prayer-times-infrastructure).

## Future enhancements

- Daily prayer time notifications.
- Qibla direction.
- Multi-language support.

## License

Apache-2.0. See [LICENSE](LICENSE).
