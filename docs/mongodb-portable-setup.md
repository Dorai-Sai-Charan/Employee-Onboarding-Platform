# Running MongoDB on a locked-down laptop (no admin rights)

The standard MongoDB Community installer (`.msi`) registers a Windows
service, which needs admin rights. This guide uses the **zip**
distribution instead — no installer, no service registration, nothing
that needs elevation. You extract it into your own user folder and run
it as a normal process, the same way we set up a no-admin JDK/Maven
earlier for the `server-java` module.

The trade-off: since it's not a Windows service, MongoDB doesn't
auto-start — you start it manually (one command) at the beginning of
each session, and it runs in the foreground of whatever terminal window
you started it in.

## Step 1 — Download the server (zip, not the installer)

Go to `mongodb.com/try/download/community` in your browser, select
**Windows x64**, and download the **zip** package (not the `.msi`).

Current version (8.3.7) direct link:
```
https://fastdl.mongodb.org/windows/mongodb-windows-x86_64-8.3.7.zip
```

## Step 2 — Download mongosh separately (the shell/CLI)

Since MongoDB 6.0+, the server zip no longer bundles an interactive
shell — `mongosh` is a separate download from
`mongodb.com/try/download/shell`. This step is optional if you'll only
ever talk to MongoDB from Node.js code, but it's handy for poking around
manually.

Current version (2.5.6) direct link:
```
https://downloads.mongodb.com/compass/mongosh-2.5.6-win32-x64.zip
```

## Step 3 — Extract both zips into your user folder

```powershell
Expand-Archive mongodb-windows-x86_64-8.3.7.zip -DestinationPath C:\Users\<you>\mongodb
Expand-Archive mongosh-2.5.6-win32-x64.zip -DestinationPath C:\Users\<you>\mongosh
```

No installer runs and nothing is registered with Windows — it's just
files sitting in your own folder.

## Step 4 — Create your own data folder

MongoDB needs somewhere to store its files; it won't create the folder
for you:

```powershell
New-Item -ItemType Directory -Force "C:\Users\<you>\mongodb-data"
```

## Step 5 — Start the server manually

```powershell
C:\Users\<you>\mongodb\mongodb-windows-x86_64-8.3.7\bin\mongod.exe --dbpath "C:\Users\<you>\mongodb-data" --port 27017
```

Leave this window open — this **is** your database server, running in
the foreground. Closing the window stops it. You'll run this command
again at the start of every session (a `.bat`/`.ps1` shortcut can make
this a double-click instead of retyping the full command).

## Step 6 — Verify it's up

From a **second** terminal window:

```powershell
C:\Users\<you>\mongosh\mongosh-2.5.6-win32-x64\bin\mongosh.exe --port 27017
```

Landing at a `test>` prompt confirms the server is alive and accepting
connections.

## Step 7 — Connect from Node.js code

```bash
npm install mongodb
```

```js
const { MongoClient } = require('mongodb');
const client = await MongoClient.connect('mongodb://localhost:27017');
const db = client.db('practiceDb');
```

---

**Tip:** add both `bin` folders (`...\mongodb\...\bin` and
`...\mongosh\...\bin`) to your user PATH if you'd rather type `mongod`
and `mongosh` instead of the full paths each time — the same approach
used for the no-admin JDK/Maven setup.
