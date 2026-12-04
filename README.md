# Prayer Times Telegram Bot

The Telegram Prayer Time Bot provides accurate prayer times based on the user's
location and preferred calculation method, directly inside Telegram.

## Features

- **Location-based prayer times** — users share a location and the bot looks up
  the IANA timezone and prayer times.
- **Custom calculation methods** — choose from the supported calculation
  methods.
- **Saved preferences** — the user's location and calculation method are stored
  by timeskeeper and shared across clients.
- **Simple and ad-free** — no additional app to install.
- **Accessible anywhere** — works on any device with Telegram.
- **Prometheus metrics** — user, location and command events are exported as
  Micrometer counters; the bot keeps no database.

## Architecture

The bot calls
[`prayer-times-timeskeeper`](https://github.com/map7000/prayer-times-timeskeeper)
for prayer times, timezone lookups and per-user preferences. User preferences
are keyed by `TELEGRAM:<chatId>` in timeskeeper, so a web client can later link
the same user through the shared identity API. Request/response types come from
[`prayer-times-openapi`](https://github.com/map7000/prayer-times-openapi). The
bot has no database: rate-limit state is kept in memory, and usage is exported
as Prometheus metrics.

Existing bot users must share their location once after upgrading: preferences
that were stored in the bot's old `users` table are not migrated automatically.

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

The bot requires a Telegram bot token. User preferences live in timeskeeper;
the bot itself has no database.

```sh
export BOT_TOKEN=...
export TIMESKEEPER_URL=http://localhost:8080/api/v1/prayer-times
export USERS_URL=http://localhost:8080/api/v1/users

java -jar target/prayer-times-telegrambot-1.0.0-SNAPSHOT.jar
```

| Environment variable | Default | Description |
| --- | --- | --- |
| `BOT_TOKEN` | — (required) | Telegram bot token |
| `SERVER_PORT` | `8080` | Port for the health and Prometheus endpoints |
| `TIMESKEEPER_URL` | `http://localhost:8080/api/v1/prayer-times` | Timeskeeper prayer times endpoint |
| `USERS_URL` | `http://localhost:8080/api/v1/users` | Timeskeeper user preferences endpoint |
| `INTERNAL_API_KEY` | — | Shared key sent to timeskeeper's user endpoints |

## Metrics

The bot exposes Micrometer metrics for Prometheus at `/actuator/prometheus`:

- `prayer_times_bot_events_total{type="..."}` — handled updates by event type
- `prayer_times_bot_rate_limited_total` — requests rejected by the rate limiter

JVM and HTTP metrics are included automatically. The Helm chart annotates the
pod so a Prometheus instance using annotation-based discovery can scrape it.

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
