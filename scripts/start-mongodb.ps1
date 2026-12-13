<#
.SYNOPSIS
    Starts MongoDB for this project, killing whatever is already bound to the
    port first if needed.

.DESCRIPTION
    If something is already listening on MongoPort, this script kills it
    before starting fresh — see start-mysql.ps1's header comment for why
    that's a deliberate local-dev choice, not something to run on a shared box.

    Set MongoUseWindowsService = $true if `Get-Service MongoDB*` shows a real
    Windows service on this machine; otherwise this starts mongod.exe as a
    portable process (docs/mongodb-portable-setup.md). Edit the $Config block
    below once per machine.
#>

$ErrorActionPreference = "Stop"

# ============================================================================
#  EDIT THESE PATHS FOR YOUR MACHINE
# ============================================================================
$Config = @{
    # This machine has MongoDB installed as a real Windows service (confirmed
    # via `Get-Service MongoDB*` showing "MongoDB Server (MongoDB)" - Running),
    # so this must be $true here. Only flip to $false if you're on a machine
    # using the no-admin-rights portable zip install instead (see
    # docs/mongodb-portable-setup.md) - in that case also fix MongoBinDir/
    # MongoDataDir below to match where you extracted it.
    MongoUseWindowsService = $true
    MongoBinDir            = "C:\Users\$env:USERNAME\mongodb\mongodb-windows-x86_64-8.3.7\bin"
    MongoDataDir           = "C:\Users\$env:USERNAME\mongodb-data"
    MongoPort              = 27017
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

Write-Output "== MongoDB =="

if ($Config.MongoUseWindowsService) {
    # Unlike the raw mysqld/kafka processes below, a Windows service doesn't
    # need a kill-and-restart cycle to recover from "wrong thing on the port" -
    # there's only ever one thing that can be listening under this service's
    # control in the first place. So: leave it alone if it's already running
    # (this also sidesteps Stop-Service requiring an elevated/Administrator
    # PowerShell session, which Start-Service needs too but you're far less
    # likely to need the stop half in normal use).
    $svc = Get-Service -Name "MongoDB*" -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $svc) {
        Write-Error "No MongoDB* Windows service found. Set MongoUseWindowsService = `$false to use the portable mongod.exe path instead."
    }
    if ($svc.Status -eq "Running") {
        Write-Output "  -> Service '$($svc.Name)' is already running - leaving it alone."
    } else {
        Write-Output "  -> Starting service '$($svc.Name)' ..."
        try {
            Start-Service $svc.Name
        } catch {
            Write-Error "Could not start the MongoDB service - this needs an elevated (Run as Administrator) PowerShell window. Re-open PowerShell as Administrator and re-run this script, or start it once yourself via: Start-Service $($svc.Name)"
        }
        Start-Sleep -Seconds 3
    }
    if (Get-PortOwners -Port $Config.MongoPort) {
        Write-Output "  -> MongoDB service is up on port $($Config.MongoPort)."
    } else {
        Write-Warning "MongoDB service did not come up - check Windows Services (Get-Service MongoDB*)."
    }
} else {
    if (Get-PortOwners -Port $Config.MongoPort) {
        Stop-PortOwners -Port $Config.MongoPort
    } else {
        Write-Output "  -> Port $($Config.MongoPort) is free."
    }

    if (-not (Test-Path $Config.MongoDataDir)) {
        New-Item -ItemType Directory -Force -Path $Config.MongoDataDir | Out-Null
    }

    Write-Output "  -> Starting mongod on port $($Config.MongoPort) ..."
    Start-Process -FilePath "$($Config.MongoBinDir)\mongod.exe" -ArgumentList @(
        "--dbpath", "`"$($Config.MongoDataDir)`"",
        "--port", "$($Config.MongoPort)"
    ) -WindowStyle Hidden

    Start-Sleep -Seconds 4
    if (Get-PortOwners -Port $Config.MongoPort) {
        Write-Output "  -> MongoDB is up on port $($Config.MongoPort)."
    } else {
        Write-Warning "MongoDB did not come up - check `$Config.MongoBinDir at the top of this script."
    }
}
