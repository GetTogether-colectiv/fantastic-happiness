# GetTogether

Mobile-first web application for discovering events and planning free time: swipeable event carousel, recommendations, maps, per-event chat, calendar integration, day itineraries, friends, reviews and an AI events recap.

## Structure

| Folder | Stack |
| --- | --- |
| `backend/` | Spring Boot 4 + Spring Modulith, Java 21, Gradle, JPA, PostgreSQL |
| `frontend/` | Angular 21, SCSS |

## Getting started

### Prerequisites
- JDK 21
- Node.js (LTS) with npm
- Docker Desktop (running)
- Git

### From clone to running app

```bash
git clone https://github.com/GetTogether-colectiv/fantastic-happiness.git
cd fantastic-happiness
```

1. Start the database (from the repository root):

```bash
docker compose up -d
```

The top-level scripts in `database/` run when PostgreSQL initializes an empty volume. If you have a volume from before login and registration, stop the backend and run this one-time upgrade from the repository root:

```bash
docker compose exec -T db pg_dump -U gettogether -d gettogether > ~/gettogether-before-auth.sql
docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U gettogether -d gettogether < database/migrations/019_add_user_password_hash.sql
```

Keep the backup outside version control. The migration preserves users, related data, and any existing password hashes. It can be run again safely. Seeded accounts get the local demo password. Non-seeded legacy accounts without a password keep their data and receive hashes of discarded random passwords. Those users cannot sign in until a database administrator assigns a BCrypt hash for a password provided securely to that user.

Connect with DBeaver/IntelliJ: `localhost:5432`, database `gettogether`, user `gettogether`, password `gettogether`.

2. Start the backend (from the repository root, http://localhost:8080):

```bash
cd backend
export APP_JWT_SECRET="$(openssl rand -base64 32)"
bash ./gradlew bootRun
```

### Admin account

The backend creates an admin at startup. To set it up, copy `.env.example` to `.env` in the repository root and choose a password. `.env` is ignored by git and read on every start, so nothing has to be exported. Real environment variables with the same names take precedence. Without these settings no account is created. Registration always creates normal users.

More admins: set `role = 'ADMIN'` on any user in the database. They see the admin pages after signing in again.

| Variable | Meaning |
|---|---|
| `ADMIN_EMAIL` | Sign-in email of the admin. It must not belong to an account that registered itself: such an account is never promoted. |
| `ADMIN_PASSWORD` | Follows the registration password rules. Changing it updates the admin's password at the next start. |
| `ADMIN_NAME` | Optional, `Administrator` by default. |

A database created before roles existed needs this once, from the repository root:

```bash
docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U gettogether -d gettogether < database/migrations/070_add_users_role.sql
```

`APP_JWT_SECRET` must be standard Base64 and decode to at least 32 bytes. Keep the same secret across local restarts if you want existing sessions to remain valid. Keep it out of version control.

3. Start the frontend (in a new terminal, from the repository root, http://localhost:4200; `/api` is proxied to the backend):

```bash
cd frontend
npm install
npm start
```

For local development only, every seeded user signs in at `/login` with the password `password1`. Useful demo accounts:

| Account | Email | What it shows |
|---|---|---|
| Ana (user 1) | `alexandra.pop@gettogether.test` | Main account: many friends, past events, posts, ratings, pending requests and notifications |
| Night owl (user 15) | `carina.cristea@gettogether.test` | Prefers nightlife and music; posts about those get 5 stars, everything else 3 |
| Sports fan (user 16) | `oana.neagu@gettogether.test` | Prefers sports and outdoors; posts about those get 5 stars, everything else 3 |
| Traveler (user 17) | `catalin.enache@gettogether.test` | Has events in all eight cities |
| Brand-new user (user 18) | `silviu.popescu@gettogether.test` | No friends, events or posts |

The large demo data set (60 users, about 300 events in eight cities) is generated. It sits at the end of `database/01_users.sql` to `07_notifications.sql`, below the line `-- >>> GENERATED DEMO DATA ... >>>`. Never edit that part by hand: change `database/tools/generate_seed.py` instead. `./gradlew bootRun` and `./gradlew test` (in `backend/`) rerun the generator first, or run it yourself with `python database/tools/generate_seed.py`. The photos used by seeded posts are committed in `backend/src/main/resources/demo-photos` (`demo-photo-<photographer>-<Pexels id>.jpg`, from Pexels); the generator only checks that they exist. The backend checks the configured uploads directory first, then serves bundled demo photos from the classpath. User uploads remain in `app.uploads.dir` (default `./uploads`, relative to the backend working directory).

## End-to-end and real-model tests

`npm run e2e` (in `frontend/`) drives the app in a browser. It needs Docker, Java and a free port 5433, 8180, 8199 and 4300, and starts its own seeded database, backend, frontend and a fake Gemini, so it needs no key and leaves your data alone. It uses the installed Edge on Windows; elsewhere run `npx playwright install chromium` once.

When `GEMINI_API_KEY` is set, `./gradlew test` also runs the `RealGemini*Tests`, which ask the real model. They spend that key's quota and can take a few minutes.

## AI event moderation

A new or changed event is `PENDING` and only its creator and the admins can see it. An AI model checks it in the background: an ordinary event becomes `PUBLISHED`, anything suspicious waits in the admins' **Review events** page with the reason. Admins approve or reject; the model never rejects. It uses the same providers as AI Wrapped (below), and `GEMINI_API_KEY` can also be set in `.env`.

- Without a working model every event goes to the admins, so set up an admin account.
- Only Gemini can look at cover pictures. An event with an uploaded picture that was checked by Ollama alone goes to the admins.
- Changing anything but the capacity of an event, including its ticket link, checks it again, and hides it meanwhile. The model cannot open a link, so it only judges the address. A rejected event can only be published again by an admin.
- Editing an event keeps the people who joined it, but they don't see it until it is published again.

A database created before moderation existed needs this once, from the repository root (existing events count as published):

```bash
docker compose exec -T db psql -X -v ON_ERROR_STOP=1 -U gettogether -d gettogether < database/migrations/080_add_events_review.sql
```

## AI Wrapped (test feature)

The **Your Wrapped** button in the header opens a story about the events you attended this calendar year (during January, the year that just ended), written by an AI model from your statistics and the titles and descriptions of a few of your events. You need to have attended at least 3 events in that year (the demo accounts have).

The feature stays off, and the endpoint answers `503`, until a model is configured. Set these environment variables before starting the backend:

| Variable | Meaning |
|---|---|
| `GEMINI_API_KEY` | A free key from [Google AI Studio](https://aistudio.google.com/apikey). Gemini is asked first. |
| `WRAPPED_OLLAMA_ENABLED=true` | Use a local [Ollama](https://ollama.com) (`ollama pull llama3.1:8b`) when Gemini is not configured, fails or has run out of free quota. |
| `APP_AI_GEMINI_MODEL`, `APP_AI_GEMINI_BASE_URL`, `APP_AI_OLLAMA_MODEL`, `APP_AI_OLLAMA_BASE_URL` | Optional overrides of the models and server addresses, which are set under `app.ai` in `backend/src/main/resources/application.yml`. |

Google offers no way to read the remaining free quota, so the app reacts to a quota error instead: that provider is skipped for an hour (`app.ai.quota-pause`) and the next one is used. The wrapped is written as a background job on the server (a local model can take minutes): leaving the page does not stop or restart it, asking again joins the running job, and the finished result is kept for 30 minutes per user. "Write it again" can regenerate it at most once a minute.

Event titles and descriptions are written by other users, so they are cleaned (no links or markup, shortened) and sent to the model as marked data, the answer is checked (format, length, only your own events cited, no links, and only the tags `<b>`, `<i>` and `<span color="gold|coral|mint|sky|pink">` for highlights) and retried on failure, and the page turns those tags into styled text itself, never into HTML. The model gets no tools.

Tests: `bash ./gradlew test` in `backend/` (the backend tests use isolated PostgreSQL containers and need Docker), `npm test` in `frontend/`. Lint: `npm run lint` in `frontend/`.

API base URL: `http://localhost:8080/api`, Swagger UI: `http://localhost:8080/api/swagger-ui.html`. Every error response has the shape `{ "status", "message" }`, plus `fieldErrors` for validation errors.

HTTP request examples live in `backend/http/` (IntelliJ HTTP Client). Select the `dev` environment and run the sign-in request in `users.http` first to set the Bearer token for protected requests.

### Google Calendar OAuth configuration

Google credentials are optional for backend startup. To configure Google Calendar OAuth, set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` from the GetTogether Google Cloud web application OAuth client in the backend process environment before running `bootRun`. Use a private local IDE run configuration or a secret manager to supply the values. Keep both values out of source control, shared configuration, and logs.

The local redirect URI defaults to `http://localhost:8080/api/calendar/oauth/callback` using the backend port and servlet context path. Set `GOOGLE_REDIRECT_URI` in the backend environment to override it. The resulting URI must exactly match an authorized redirect URI on the Google Cloud OAuth client.

After Google returns to the callback, the backend redirects to `/profile` on `http://localhost:4200`. Set `GOOGLE_FRONTEND_ORIGIN` for a deployment with a different frontend origin. For local browser testing, use `localhost` for both frontend and backend so they share the OAuth cookie. Call the connect URL endpoint through the existing `/api` frontend proxy, or use a credentialed request from an allowed frontend origin when calling port `8080` directly.

Configure access logs to omit the callback query string, which contains the authorization code and state. Keep OAuth request and response headers and bodies out of diagnostic logs.

To diagnose a callback failure, start the backend with `LOGGING_LEVEL_COM_GETTOGETHER_CALENDAR_OAUTH=DEBUG` and start a fresh consent attempt. Look for a `Calendar OAuth callback` line with a stage and reason code. An HTTP rejection also includes Google's numeric status. `STATE_NOT_CONSUMED` means the state record was missing, expired, already used, or paired with a different browser. Remove the setting after testing.

The configured Google Cloud scopes are:

- `https://www.googleapis.com/auth/calendar.freebusy`
- `https://www.googleapis.com/auth/userinfo.email`

In External Testing mode, only accounts on the test-user list can authorize these scopes. Google allows up to 100 listed test users and displays a warning during consent. Authorization and any refresh token expire seven days after consent, so testers will need to authorize again. [Google OAuth audience documentation](https://support.google.com/cloud/answer/15549945?hl=en)

### Calendar busy slots

With a GetTogether bearer token, call `GET /api/calendar/busy?from=2030-01-01T10:00:00Z&to=2030-01-01T16:00:00Z`. The existing `/api/calendar/busy-slots` path also works. The time window includes `from` and excludes `to`. The response is a JSON array of `{ "start": "...", "end": "..." }` intervals from your connected Google primary calendar, sorted by start time and clipped to the window. An empty array indicates a successful lookup with no busy intervals.

A missing or invalid range returns `400`. A disconnected calendar, a connection change during lookup, or Google authorization requiring reconnection returns `409`. Google API failures return `502`. If a token needs refreshing and the backend lacks Google credentials, the endpoint returns `503`.

The backend refreshes on lookup when the access token has less than one minute remaining. It caches successful FreeBusy results per user, connection generation, and UTC day for 10 minutes. A disconnect, reconnect, or confirmed revocation discards the previous connection's cached availability. See the [database upgrade instructions](database/README.md) for existing volumes.

#### Calendar module API for issue #28

Inject `com.gettogether.calendar.CalendarService` and call `calendarService.busySlots(userId, from, to)` with a trusted GetTogether user ID and a pair of `Instant` bounds. The return type is `List<BusySlot>`. Each interval contains only an inclusive start and exclusive end. Two intervals overlap when `eventStart.isBefore(slot.end()) && slot.start().isBefore(eventEnd)`.

Handle `CalendarAvailabilityException.reason()` separately from an empty list. `DISCONNECTED` and `RECONNECT_REQUIRED` indicate missing or expired authorization, `CONNECTION_CHANGED` allows a fresh lookup, and `GOOGLE_UNAVAILABLE`, `UPSTREAM_FAILURE`, and `STORAGE_FAILURE` mean availability could not be determined. The calling module owns its fallback behavior.

## Modules

Each feature is a Spring Modulith module: a direct sub-package of `com.gettogether` (`users`, `events`, `participation`, `chat`, `posts`, `social`, `notifications`, `recommendation`, `calendar`, `planner`, `recap`, `ai`, `moderation`). `shared` holds what every module may use (exceptions, error handler, config).

- **Root package of a module** (e.g. `com.gettogether.events`): the module's public API: services other modules may call, DTOs, and events.
- **`internal` sub-package** (e.g. `com.gettogether.events.internal`): entities, repositories and everything else that is private to the module.
- **Never import another module's `internal` package.** Talk to other modules through their root package or through events.

`ModularityTests` fails the build on violations and writes the module documentation to `backend/build/spring-modulith-docs`.

## Git rules

### Branches
- Nothing is pushed to `main`, only merged.
- Each feature has an epic branch named `#<ticket>/<title>` (e.g. `#10/chat`), merged into `main` when the whole feature is done.
- Each ticket has its own branch from the epic branch (e.g. `#123/multichat-user-add-button`), merged back into the epic branch when done.
- Every PR has one specific ticket. Anyone can create tickets (bugs, missed feature details).
- Merge into an epic branch: **one** review from a colleague.
- Merge into `main`: **two** reviews, one from the tech lead or project manager.
- After a merge into `main`, every dev updates their own epic branches.

### Commits
[Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/), with the ticket number on the following line:

```
fix: UI message for chat when the user is offline
#213
```

### Pull requests
- Must contain the link to the ticket and a short description of the work done (see the PR template).
- Reviewer: reads and understands the code, comments or requests changes, and manually tests the features on the target branch.
- If a merged branch has bugs, the developer and the reviewer are both partially responsible.

## Coding rules
- No dead code.
- Comments only where needed (hard-to-understand parts, or language/framework specifics).
- No AI-generated code that is impossible to understand.
- No hardcoded constants, especially if used in more than one place: declare them once (e.g. `Integer MAXIMUM_LENGTH = 200;`).
- No redundant debugging logs merged into `main`.
- A linter will be added.
