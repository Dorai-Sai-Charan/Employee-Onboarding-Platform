# Starts the standalone local MySQL instance used by this project (root, no
# password, port 3307) - separate from any other MySQL installed on this
# machine (e.g. a Windows "MySQL84" service with an unrelated/unknown root
# password). Run this once per reboot before starting server-java.
#
# This does NOT reinitialize the data directory - it just starts the
# already-initialized server so your data persists across restarts.

$ErrorActionPreference = "Stop"

$MysqlBin = "C:\Program Files\MySQL\MySQL Server 8.4\bin"
$DataDir = "C:\Users\dorai\eop-mysql-data"
$Port = 3307

if (-not (Test-Path $DataDir)) {
    Write-Error "Data directory not found at $DataDir - this instance hasn't been initialized. See docs/DB_SETUP.md."
    exit 1
}

$existing = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if ($existing) {
    Write-Output "MySQL is already listening on port $Port - nothing to do."
    exit 0
}

Write-Output "Starting standalone MySQL on port $Port (datadir: $DataDir)..."
Start-Process -FilePath "$MysqlBin\mysqld.exe" -ArgumentList @(
    "--datadir=`"$DataDir`"",
    "--basedir=`"C:\Program Files\MySQL\MySQL Server 8.4`"",
    "--port=$Port",
    "--socket=eop_mysql"
) -WindowStyle Hidden

Start-Sleep -Seconds 4

$check = & "$MysqlBin\mysql.exe" -h 127.0.0.1 -P $Port -u root -e "SELECT 1;" 2>&1
if ($LASTEXITCODE -eq 0) {
    Write-Output "MySQL is up on port $Port (root, no password)."
} else {
    Write-Output "MySQL did not respond yet - check C:\Users\dorai\eop-mysql-data\*.err for details."
}
