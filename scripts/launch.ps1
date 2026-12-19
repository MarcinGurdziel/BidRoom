param([ValidateSet('Start','Server','Client','Stop')][string]$Action='Start')
$ErrorActionPreference='Stop'
. "$PSScriptRoot/env.ps1"

function Get-LanIpv4Addresses {
    $ips = @()
    foreach ($nic in [Net.NetworkInformation.NetworkInterface]::GetAllNetworkInterfaces()) {
        if ($nic.OperationalStatus -ne [Net.NetworkInformation.OperationalStatus]::Up) { continue }
        if ($nic.NetworkInterfaceType -eq [Net.NetworkInformation.NetworkInterfaceType]::Loopback) { continue }
        if ($nic.Name -match 'vEthernet|WSL|Hyper-V|Virtual|Loopback|Bluetooth') { continue }
        foreach ($ua in $nic.GetIPProperties().UnicastAddresses) {
            if ($ua.Address.AddressFamily -eq [Net.Sockets.AddressFamily]::InterNetwork) {
                $ip = $ua.Address.IPAddressToString
                if ($ip -notlike '169.254.*' -and $ip -ne '127.0.0.1') { $ips += $ip }
            }
        }
    }
    return $ips | Select-Object -Unique
}

if($Action -eq 'Client') {
    $targetHost = '127.0.0.1'
    $targetPort = 5001
    $localReady = $false
    try {
        & "$PSScriptRoot/assert-server.ps1" -ServerHost '127.0.0.1' -Port 5001 -TimeoutMs 500
        $localReady = $true
    } catch { }
    if (!$localReady) {
        Write-Output 'Brak serwera na tym komputerze — szukam serwera BidRoom w sieci lokalnej (Wi-Fi/LAN/hotspot)...'
        $libPath = Join-Path $ProjectRoot 'client/target/lib/*'
        if (!(Test-Path -LiteralPath (Join-Path $ProjectRoot 'client/target/client-1.4.0.jar'))) {
            throw 'Brak zbudowanego klienta. Uruchom najpierw 0-Przygotuj-projekt.cmd (lub scripts/build-project.ps1).'
        }
        $discovered = (& "$env:JAVA_HOME/bin/java.exe" -cp $libPath pl.edu.bidroom.common.LanDiscovery 1800 | Select-Object -First 1)
        if ($discovered -and $discovered -match '^([^:]+):(\d+)$') {
            $targetHost = $Matches[1]
            $targetPort = [int]$Matches[2]
            Write-Output "Wykryto serwer BidRoom w sieci lokalnej: ${targetHost}:${targetPort}"
            & "$PSScriptRoot/assert-server.ps1" -ServerHost $targetHost -Port $targetPort -TimeoutMs 2500
        } else {
            Write-Output 'Nie wykryto serwera automatycznie (router lub hotspot moze blokowac broadcast UDP).'
            $manual = Read-Host 'Wpisz adres IP komputera z serwerem (np. 192.168.1.25) lub nacisnij Enter, aby przerwac'
            if ([string]::IsNullOrWhiteSpace($manual)) {
                throw 'Nie znaleziono serwera BidRoom. Uruchom 1-Start-serwera.cmd na jednym z komputerow w tej samej sieci.'
            }
            $trimmed = $manual.Trim()
            if ($trimmed -match '^([^:]+):(\d+)$') {
                $targetHost = $Matches[1]
                $targetPort = [int]$Matches[2]
            } else {
                $targetHost = $trimmed
            }
            & "$PSScriptRoot/assert-server.ps1" -ServerHost $targetHost -Port $targetPort -TimeoutMs 3000
        }
    }
    & "$PSScriptRoot/start-client.ps1" -ServerHost $targetHost -Port $targetPort
    return
}
if($Action -eq 'Stop') {
    & "$PSScriptRoot/stop-server.ps1"
    & "$PSScriptRoot/stop-db.ps1"
    Write-Output 'Zatrzymano usługi BidRoom. Okno klienta można zamknąć osobno.'
    return
}
& "$PSScriptRoot/start-db.ps1"
Import-BidRoomSecrets
if ([string]::IsNullOrWhiteSpace($env:BIDROOM_BIND_HOST)) { $env:BIDROOM_BIND_HOST = '0.0.0.0' }
$serverIdFile=Join-Path $env:BIDROOM_DATA_DIR 'server.pid'
$running=$false
if(Test-Path -LiteralPath $serverIdFile) {
    $savedId=[int](Get-Content -LiteralPath $serverIdFile)
    $process=Get-Process -Id $savedId -ErrorAction SilentlyContinue
    if($process -and $process.ProcessName -eq 'java') {
        $information=Get-CimInstance Win32_Process -Filter "ProcessId=$savedId"
        $running=$information.CommandLine.Contains($env:BIDROOM_DATA_DIR)
    }
}
if($running) {
    $builtJar = Join-Path $ProjectRoot 'server/target/server-1.4.0.jar'
    if (Test-Path -LiteralPath $builtJar) {
        $jarTime = (Get-Item -LiteralPath $builtJar).LastWriteTime
        if ($jarTime -gt $process.StartTime) {
            Write-Output 'Wykryto nowsza kompilacje serwera BidRoom — restartuje serwer...'
            & "$PSScriptRoot/stop-server.ps1"
            $running = $false
        }
    }
}
if($running) {
    try { & "$PSScriptRoot/assert-server.ps1" -ExpectedVersion '1.4.0' -RequireDirectChat }
    catch {
        Write-Output 'Wykryto starsza wersje serwera BidRoom — restartuje do aktualnej wersji 1.4.0...'
        & "$PSScriptRoot/stop-server.ps1"
        $running=$false
    }
}
if ($running -and $env:BIDROOM_BIND_HOST -eq '0.0.0.0') {
    $listeningLan = Get-NetTCPConnection -LocalPort 5001 -State Listen -ErrorAction SilentlyContinue |
        Where-Object { $_.LocalAddress -eq '0.0.0.0' -or $_.LocalAddress -eq '::' }
    if (!$listeningLan) {
        Write-Output 'Wykryto serwer nasluchujacy tylko na 127.0.0.1 — restartuje z obsluga sieci lokalnej (LAN)...'
        & "$PSScriptRoot/stop-server.ps1"
        $running = $false
    }
}
if(!$running){& "$PSScriptRoot/start-server.ps1"}
& "$PSScriptRoot/assert-server.ps1" -ExpectedVersion '1.4.0'
$lanIps = Get-LanIpv4Addresses
Write-Output 'SERWER GOTOWY (1.4.0). PostgreSQL i serwer BidRoom dzialaja.'
Write-Output 'Lokalnie: 127.0.0.1:5001'
if ($lanIps.Count -gt 0) {
    Write-Output ('Siec lokalna (Wi-Fi/LAN/hotspot): ' + (($lanIps | ForEach-Object { "${_}:5001" }) -join ', ') + ' (automatyczne wykrywanie wlaczone)')
}
Write-Output 'Mozesz teraz uruchomic 2-Start-klienta.cmd na tym lub na innym komputerze w tej samej sieci.'
if($Action -eq 'Server'){return}
& "$PSScriptRoot/start-client.ps1"
