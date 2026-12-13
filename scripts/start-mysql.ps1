<#
.SYNOPSIS
    Starts the standalone MySQL instance this project uses, killing whatever
    is already bound to the port first if needed.

.DESCRIPTION
    If something is already listening on MySqlPort, this script finds the
    owning process and force-kills it before starting a fresh mysqld — that's
    a deliberate choice for local dev convenience (you asked for "if the port
    is already in use, kill it and let me start fresh"), not something you'd
    want on a shared/production box. If the thing holding the port is this
    same instance's own mysqld.exe, that's harmless (it just restarts). If
    it's something else entirely that happens to be squatting the port,
    killing it is exactly as blunt as it sounds — the script prints the PID
    and process name it's about to kill so you can Ctrl+C first if that looks
    wrong.

    Edit the $Config block below once per machine.
#>

$ErrorActionPreference = "Stop"

# ============================================================================
#  EDIT THESE PATHS FOR YOUR MACHINE
# ============================================================================
$Config = @{
    MySqlBinDir  = "C:\Program Files\MySQL\MySQL Server 8.4\bin"
    MySqlDataDir = "C:\Users\$env:USERNAME\eop-mysql-data"
    MySqlPort    = 3307
}
# ============================================================================

function Get-PortOwners {
    param([int]$Port)
    Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique
}

function Stop-PortOwners {
    param([int]$Port)
    $procIds = Get-PortOwners -Port $Port
    foreach ($ownerPid in $procIds) {
        $proc = Get-Process -Id $ownerPid -ErrorAction SilentlyContinue
        if ($proc) {
            Write-Output "  -> Port $Port is held by PID $ownerPid ($($proc.ProcessName)) - killing it."
            Stop-Process -Id $ownerPid -Force -ErrorAction SilentlyContinue
        }
    }
    if ($procIds) {
        Start-Sleep -Seconds 2
    }
}

Write-Output "== MySQL =="

if (-not (Test-Path $Config.MySqlDataDir)) {
    Write-Error "MySQL data dir not found: $($Config.MySqlDataDir) - edit `$Config.MySqlDataDir at the top of this script, or initialize it first (see docs/DB_SETUP.md)."
}

if (Get-PortOwners -Port $Config.MySqlPort) {
    Stop-PortOwners -Port $Config.MySqlPort
} else {
    Write-Output "  -> Port $($Config.MySqlPort) is free."
}

Write-Output "  -> Starting mysqld on port $($Config.MySqlPort) ..."
Start-Process -FilePath "$($Config.MySqlBinDir)\mysqld.exe" -ArgumentList @(
    "--datadir=`"$($Config.MySqlDataDir)`"",
    "--basedir=`"$(Split-Path $Config.MySqlBinDir -Parent)`"",
    "--port=$($Config.MySqlPort)",
    "--socket=eop_mysql"
) -WindowStyle Hidden

Start-Sleep -Seconds 5
if (Get-PortOwners -Port $Config.MySqlPort) {
    Write-Output "  -> MySQL is up on port $($Config.MySqlPort)."
} else {
    Write-Warning "MySQL did not come up - check $($Config.MySqlDataDir)\*.err"
}
