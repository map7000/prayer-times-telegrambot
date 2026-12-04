# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added

- A `UserClient` that reads and updates prayer-time preferences through
  timeskeeper.
- Prometheus metrics for bot events and rate-limit rejections, exposed at
  `/actuator/prometheus`.
- In-memory rate limiting of 10 requests per minute per chat.
- Tests for update handling and preference calls.

### Changed

- The default timeskeeper URLs now point at its `/api/v1` routes.
- Location updates send coordinates only; method-only updates no longer require
  a stored location.
- The bot uses the user's timezone for "today" and tolerates timeskeeper
  failures.
- Commands strip `@botname` suffixes, bare `/set_method` lists the available
  methods, and the default URLs point at the local timeskeeper API.
- The bot sends `X-Internal-Api-Key` to timeskeeper when configured.

### Removed

- JPA entities, repositories, database-backed counters and the PostgreSQL
  dependency.
- The `RATE_LIMITED` bot event; the rate limiter owns a dedicated counter
  instead.

### Fixed

- Ignore non-message updates instead of dereferencing a null message.
