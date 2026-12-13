<#
.SYNOPSIS
    Starts the Kafka broker for this project, killing whatever is already
    bound to the port first if needed, then ensures both required topics exist.

.DESCRIPTION
    If something is already listening on port 9092, this script kills it
    before starting fresh — see start-mysql.ps1's header comment for why
    that's a deliberate local-dev choice, not something to run on a shared box.
    Killing a running Kafka broker this way is a hard kill (not a graceful
    shutdown) - fine for local dev with KRaft, not something to do to a
    broker holding data you care about.

    Assumes Kafka's one-time KRaft storage format has already been run once
    on this machine (see docs/kafka-apache-setup.md) - this script does not
    redo that step. Edit the $Config block below once per machine.
#>

$ErrorActionPreference = "Stop"

# ============================================================================
#  EDIT THIS PATH FOR YOUR MACHINE
# ============================================================================
$Config = @{
    KafkaDir = "C:\kafka\kafka_2.13-4.3.1"
    Port     = 9092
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

Write-Output "== Kafka =="

if (Get-PortOwners -Port $Config.Port) {
    Stop-PortOwners -Port $Config.Port
} else {
    Write-Output "  -> Port $($Config.Port) is free."
}

Write-Output "  -> Starting broker in its own window (leave it open) ..."
Start-Process powershell -ArgumentList @(
    "-NoExit", "-Command",
    "cd '$($Config.KafkaDir)'; bin\windows\kafka-server-start.bat config\server.properties"
) -WindowStyle Normal | Out-Null

Start-Sleep -Seconds 8
if (Get-PortOwners -Port $Config.Port) {
    Write-Output "  -> Kafka is up on port $($Config.Port). Ensuring topics exist ..."
    & "$($Config.KafkaDir)\bin\windows\kafka-topics.bat" --create --if-not-exists --topic eop-events --bootstrap-server "localhost:$($Config.Port)" --partitions 3 --replication-factor 1 | Out-Null
    & "$($Config.KafkaDir)\bin\windows\kafka-topics.bat" --create --if-not-exists --topic employee-completion-events --bootstrap-server "localhost:$($Config.Port)" --partitions 1 --replication-factor 1 | Out-Null
    Write-Output "  -> Topics ready (eop-events, employee-completion-events)."
} else {
    Write-Warning "Kafka doesn't appear to be up yet - topics not verified, check its window for errors."
}
