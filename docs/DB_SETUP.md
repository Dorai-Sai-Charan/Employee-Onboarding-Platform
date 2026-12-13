# Database Setup
## Employee Onboarding Platform (EOP)

Covers how the databases are connected on **this** machine right now, and
how to set them up on a **different** machine (e.g. presenting from another
laptop, or a teammate cloning the repo).

**Post microservices-split note**: `server-java` (referenced by name below) no
longer exists — its MySQL connection is now configured independently in each
of `auth-service/src/main/resources/application.yml`,
`employee-service/src/main/resources/application.yml`, and
`workflow-service/src/main/resources/application.yml` (all 3 use the exact
same `MYSQL_PORT`/`MYSQL_USER`/`MYSQL_PASSWORD` env-var override pattern
described below — set them once, all 3 services pick them up). `server-node`
is renamed `audit-service` but its MongoDB setup is unchanged. See
[`HOW_TO_RUN.md`](HOW_TO_RUN.md) for the current full startup sequence.

---

## 1. This machine's current setup

### MySQL — standalone instance, port 3307, no password
This machine's normal MySQL Windows service (`MySQL84`, port 3306) has a
root password nobody currently knows, and resetting it needs an elevated
admin session. Rather than block on that, `server-java` is configured to
talk to a **second, independent** MySQL server process instead:

| | |
|---|---|
| Data directory | `C:\Users\dorai\eop-mysql-data` |
| Port | `3307` |
| User | `root`, empty password |
| Not a Windows service | it's a plain background process — it does **not** survive a reboot on its own |

**Start it** (once per reboot, before running `server-java`):
```powershell
database\start-mysql.ps1
```
This does not touch the `MySQL84` service or its data — completely separate,
no admin rights needed.

**Connect with DBeaver:** New Connection → MySQL → Host `127.0.0.1`, Port
`3307`, Username `root`, Password *(blank)`, Database `eop_core`.

**Stop it** (if needed): find and end the `mysqld.exe` process whose command
line references `eop-mysql-data` (Task Manager → Details tab → check
"Command line" column, or `Get-CimInstance Win32_Process -Filter
"Name='mysqld.exe'"` in PowerShell) — don't kill *all* `mysqld.exe`
processes, the other two belong to the `MySQL84` service.

### MongoDB — the existing Windows service, as-is
No changes needed — the `MongoDB` service was already running with no auth
configured. `server-node`'s `.env` points at `mongodb://localhost:27017`,
database `eop_audit`, and that's it.

---

## 2. Setting this up on a different PC

### MySQL
1. Install MySQL Community Server. The installer has you set a root password
   during setup — **on a fresh install, you already know this password
   (you just typed it in).** That's the fast path:
   ```powershell
   $env:MYSQL_PORT = "3306"
   $env:MYSQL_USER = "root"
   $env:MYSQL_PASSWORD = "<the password you set in the installer>"
   ```
   then `CREATE DATABASE IF NOT EXISTS eop_core;` once via DBeaver or the
   `mysql` CLI, and skip to step 3.

   (This machine's own root password is a mystery — likely set months ago
   by the installer with no record kept — which is exactly why the
   standalone-instance workaround in §1 exists. On a fresh install this
   isn't a problem you'll actually hit.)

2. Optional, better practice for anything longer-lived than a demo: don't
   reuse `root` for the app. Create a dedicated user:
   ```sql
   CREATE USER 'eop_app'@'localhost' IDENTIFIED BY 'choose-a-password';
   CREATE DATABASE IF NOT EXISTS eop_core;
   GRANT ALL PRIVILEGES ON eop_core.* TO 'eop_app'@'localhost';
   FLUSH PRIVILEGES;
   ```
   (Run this once via DBeaver or the `mysql` CLI, using whatever admin
   credentials that install's installer had you set.)
3. Before starting `server-java`, set:
   ```powershell
   $env:MYSQL_PORT = "3306"          # or whatever port that install uses
   $env:MYSQL_USER = "eop_app"
   $env:MYSQL_PASSWORD = "choose-a-password"
   mvn spring-boot:run
   ```
   (Defaults in `application.yml` are `MYSQL_PORT=3307`, `MYSQL_USER=root`,
   `MYSQL_PASSWORD=` (blank) — matching *this* machine's standalone
   instance, not a general default. Override all three on any other machine.)
4. Tables are created automatically on first run (`ddl-auto: update`) — no
   need to run `database/schema.sql` by hand, though it's there for
   reference/DBeaver browsing.

### MongoDB
1. Install MongoDB Community Server, make sure the service is running
   (`Get-Service MongoDB` should show `Running`).
2. No auth is required by default on a fresh install — `server-node`'s
   `.env.example` → `.env` already points at `mongodb://localhost:27017`
   with database `eop_audit`, created automatically on first write.
3. If that install *does* have auth enabled, update `MONGO_URL` in
   `server-node/.env` to include credentials:
   `mongodb://<user>:<password>@localhost:27017`.

### Quick verification on any machine
```powershell
# MySQL
mysql -h 127.0.0.1 -P <port> -u <user> -p -e "SELECT 1;"

# MongoDB
mongosh --eval "db.runCommand({ ping: 1 })"
```
