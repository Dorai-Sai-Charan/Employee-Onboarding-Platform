# Kafka + Apache HTTP Server setup (per-machine runbook)

This is a manual, per-laptop setup — nothing here uses Docker (deliberately,
so it works on machines that don't have it installed). Repeat this whole
document on every machine that needs to run the full stack.

## Why this exists

`server-java` and `server-node` used to talk over a synchronous HTTP call
(`NodeIntegrationService` → `server-node`'s `/internal/*` routes) that
**silently dropped** audit-log entries and emails if `server-node` happened
to be down. They now communicate via Kafka instead — `server-java` publishes
one event per action to a topic, `server-node` consumes it — so a temporarily
down consumer no longer loses data, it just catches up once it's back.
Apache HTTP Server sits in front of everything as a single entry point:
serves the built React app as static files, and reverse-proxies API calls to
both backends, so the browser only ever talks to one origin (no more CORS,
no more two different `VITE_*_BASE_URL`s to keep in sync).

---

## Part 1 — Kafka 4.3.1 (native, no Docker, no ZooKeeper)

Kafka 4.x dropped ZooKeeper entirely — KRaft is the only mode, so there's
nothing to install besides the broker itself. Needs Java 17+ on `PATH`
(`server-java` already requires this).

1. Download and extract to a **short path** — avoid deeply nested folders
   like a synced `Documents\...\Employee Onboarding Platform\` tree, since
   Kafka's log-segment filenames get long and Windows has a legacy 260-char
   path limit:
   ```
   https://downloads.apache.org/kafka/4.3.1/kafka_2.13-4.3.1.tgz
   ```
   Extract so you end up with e.g. `C:\kafka\kafka_2.13-4.3.1\`.

2. In `config\server.properties`, change the default Unix-style log
   directory to a Windows path (the default `/tmp/kraft-combined-logs`
   doesn't work with the native `.bat` scripts):
   ```
   log.dirs=C:/kafka/kraft-combined-logs
   ```

3. One-time storage format (KRaft requires this before the very first
   start — skip this on every subsequent start, only do it once per machine):
   ```powershell
   cd C:\kafka\kafka_2.13-4.3.1
   bin\windows\kafka-storage.bat random-uuid
   REM copy the UUID it prints, then:
   bin\windows\kafka-storage.bat format --standalone -t <UUID> -c config\server.properties
   ```

4. Start the broker (every session — leave this window open, or run it as a
   background/scheduled task if you want it always-on):
   ```powershell
   bin\windows\kafka-server-start.bat config\server.properties
   ```
   Wait for `Kafka Server started` in the log. Listens on `localhost:9092`.

5. Create the topic (one-time per machine):
   ```powershell
   bin\windows\kafka-topics.bat --create --topic eop-events --bootstrap-server localhost:9092 --partitions 1 --replication-factor 1
   ```
   Verify: `bin\windows\kafka-topics.bat --list --bootstrap-server localhost:9092` should print `eop-events`.

Both backends default to `localhost:9092` (`spring.kafka.bootstrap-servers`
in `server-java`'s `application.yml`, `KAFKA_BROKERS` in `server-node`'s
`.env`) — override those if Kafka runs somewhere else on a given machine.

---

## Part 2 — Apache HTTP Server (Windows)

Installed via **winget** (`ApacheLounge.httpd`), not a hand-fetched zip —
winget handles the download, checksum verification, and dependency
(`Microsoft.VCRedist.2015+.x64`) for you, and repeats identically on every
machine:

```powershell
winget install --id ApacheLounge.httpd --silent --accept-package-agreements --accept-source-agreements
```

winget extracts it into a per-user WinGet packages folder; the shipped
`httpd.conf` assumes `C:\Apache24` as its `ServerRoot` (via `Define SRVROOT`),
so copy the extracted `Apache24` folder there to match, rather than editing
that define:

```powershell
Copy-Item -Recurse "$env:LOCALAPPDATA\Microsoft\WinGet\Packages\ApacheLounge.httpd_*\Apache24" "C:\Apache24"
```

### Configure `C:\Apache24\conf\httpd.conf`

1. Uncomment these `LoadModule` lines (needed for reverse proxying + the SPA
   fallback rewrite): `rewrite_module`, `proxy_module`, `proxy_http_module`.
   (`headers_module` is already on by default.)
2. `Listen 8000` instead of `80` — avoids needing an elevated/admin shell and
   avoids clashing with IIS/Skype, which often squat port 80.
3. `ServerName localhost:8000` (suppresses a harmless startup warning).
4. `DocumentRoot` + matching `<Directory>` → the client's **built** output,
   e.g. `client/dist` (run `npm run build` in `client` first — Apache serves
   static files, not the Vite dev server).
5. Inside that `<Directory>` block, add a SPA fallback so a direct link/hard
   refresh on a client-side route (e.g. `/employees/5`) doesn't 404:
   ```apache
   RewriteEngine On
   RewriteCond %{REQUEST_FILENAME} !-f
   RewriteCond %{REQUEST_FILENAME} !-d
   RewriteRule ^ index.html [L]
   ```
6. After the `</Directory>` block, add the reverse-proxy rules:
   ```apache
   ProxyRequests Off
   ProxyPreserveHost On

   ProxyPass "/api/" "http://localhost:8080/api/"
   ProxyPassReverse "/api/" "http://localhost:8080/api/"

   ProxyPass "/audit-api/" "http://localhost:5001/api/"
   ProxyPassReverse "/audit-api/" "http://localhost:5001/api/"
   ```

### Run it

Test the config, then start it (every session):
```powershell
cd C:\Apache24
bin\httpd.exe -t          # "Syntax OK" means the config is valid
bin\httpd.exe             # foreground; Ctrl+C to stop
```
Browse to **http://localhost:8000** — the app should load, log in, and every
HR/Manager/IT/New-Hire action should work exactly as it does at `:5173`.

To make it start automatically instead of running it manually every time,
install it as a Windows service — this needs an **elevated** (Run as
Administrator) terminal:
```powershell
bin\httpd.exe -k install -n "OnboardProApache"
net start OnboardProApache
```

---

## Client build note

The client now defaults to relative API paths (`/api`, `/audit-api`) so the
production build (served by Apache) works with no config. `npm run dev`
(Vite dev server at `:5173`, for frontend-only iteration) still talks to the
backends directly via `client/.env.development` — nothing to change there.

## Verification checklist

1. `bin\windows\kafka-topics.bat --list --bootstrap-server localhost:9092` shows `eop-events`.
2. `server-java` and `server-node` logs both show they connected to Kafka (producer/consumer) with no errors.
3. `npm run build` in `client`, start Apache, browse `http://localhost:8000` — login and an HR action (e.g. creating an employee) work end-to-end through the proxy.
4. `curl http://localhost:5001/internal/anything` returns 404 — the old REST plumbing is gone; everything Java→Node now goes through Kafka.
