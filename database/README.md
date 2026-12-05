# Database scripts

Postgres runs the top-level `.sql` files in alphabetical order when it initializes an empty volume.

- `00_init.sql` is the base script.
- Each module has its own script, so feature owners never edit the same file. Prefix it with the next free number: `01_users.sql`, `02_events.sql`, `03_chat.sql`.
- Apply scripts in `migrations/` explicitly to existing volumes. Follow the backup and upgrade instructions in the root README before applying the login and registration migration.

## Calendar connections

For an existing volume, apply the calendar connections migration from the repository root before starting the updated backend. The migration can be rerun and preserves existing rows.

```bash
docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U gettogether -d gettogether < database/migrations/027_add_calendar_connections.sql
```

Apply the pending OAuth state migration to an existing volume before using the Calendar OAuth endpoints. It can be rerun and preserves existing rows.

```bash
docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U gettogether -d gettogether < database/migrations/027_add_calendar_oauth_states.sql
```

For an existing volume that already has the Calendar tables, apply the connection generation migration before starting the updated backend. PostgreSQL assigns each existing connection a UUID used to isolate cached availability across reconnects. Applying the script again preserves those UUIDs and the stored credentials.

```bash
docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U gettogether -d gettogether < database/migrations/027_add_calendar_connection_generation.sql
```
