<#
kartenbild.ps1 - Standbild-Test im Kartenfenster des Tachos. Nur im Stand benutzen.

  1_PRUEFEN.cmd     liest nur: Kann die Fassung im Auto das Fenster ausleihen?        (NUR LESEN)
  2_ZEIGEN.cmd      zeigt das Testbild 60 s, danach kommt die Karte von selbst wieder (nur /tmp im Auto)
  3_ZURUECK.cmd     beendet das Bild sofort und holt die Karte zurueck

Geschrieben wird nur nach /tmp (Arbeitsspeicher). Ein Neustart (Power-Taste 10 s) entfernt alles.
#>
[CmdletBinding()]
param(
    [switch]$Zeigen,
    [switch]$Zurueck,
    [switch]$Ja,
    [int]$Sekunden = 60,
    [int]$WarteMinuten = 5,
    [string]$Video = 'bild.h264',
    [string]$Zugang = 'mib',
    [string]$Ssh = 'ssh.exe',
    [string]$Scp = 'scp.exe'
)
Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'
$Hier = Split-Path -Parent $MyInvocation.MyCommand.Path
$Opt = @('-o', 'BatchMode=yes', '-o', 'ConnectTimeout=4', '-o', 'ServerAliveInterval=3', '-o', 'ServerAliveCountMax=3')
$Ablage = Join-Path ([Environment]::GetFolderPath('UserProfile')) ('mib-backup\kartenbild_' + (Get-Date -Format 'yyyy-MM-dd_HHmmss'))
$Pfad = 'PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/usr/bin:$PATH; export PATH; '
$script:SshFehler = ''
[void](New-Item -ItemType Directory -Force -Path $Ablage)

function Sag { param([string]$T, [string]$F = 'Gray') $z = (Get-Date -Format 'HH:mm:ss') + '  ' + $T; Write-Host $z -ForegroundColor $F; [IO.File]::AppendAllText((Join-Path $Ablage 'protokoll.txt'), $z + "`r`n") }
function Auto {
    param([string]$Befehl)
    if ($Befehl.Contains('"')) { throw 'Anfuehrungszeichen gehen auf dem Weg zu ssh verloren' }
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    $aus = New-Object System.Collections.Generic.List[string]; $err = New-Object System.Collections.Generic.List[string]
    try { & $Ssh @Opt $Zugang ($Pfad + $Befehl) 2>&1 | ForEach-Object { if ($_ -is [System.Management.Automation.ErrorRecord]) { $err.Add([string]$_) } else { $aus.Add([string]$_) } } }
    finally { $ErrorActionPreference = $alt }
    $script:SshFehler = (($err -join ' ') -replace '\s+', ' ').Trim()
    return ($aus -join "`n")
}
function Kopiere {
    param([string]$Von, [string]$Nach)
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { $t = & $Scp -O -q @Opt $Von $Nach 2>&1 | ForEach-Object { [string]$_ }; if ($LASTEXITCODE -ne 0) { throw ('scp: ' + (@($t) -join ' ')) } }
    finally { $ErrorActionPreference = $alt }
}
function Hole { param([string]$AutoPfad, [string]$Name) Push-Location $Ablage; try { Kopiere ($Zugang + ':' + $AutoPfad) $Name } finally { Pop-Location }; return (Join-Path $Ablage $Name) }
function Enthaelt { param([string]$Datei, [string]$Text) return [Text.Encoding]::GetEncoding(28591).GetString([IO.File]::ReadAllBytes($Datei)).Contains($Text) }
function Warte {
    $bis = (Get-Date).AddMinutes($WarteMinuten); $n = 0
    while ((Get-Date) -lt $bis) {
        if ((Auto 'echo BEREIT') -match 'BEREIT') { return }
        if ($script:SshFehler -match 'Permission denied|Host key verification failed|Bad configuration|Bad owner|Could not resolve hostname') { throw ('Anmeldung am Auto geht nicht: ' + $script:SshFehler) }
        if ($n++ % 15 -eq 0) { Sag 'Auto antwortet noch nicht. Laptop bitte mit dem WLAN des Autos verbinden, ich versuche es weiter.' 'Yellow' }
        Start-Sleep -Seconds 1
    }
    throw 'Keine Verbindung zum Auto.'
}
function Pruefe {
    # Nur lesen. Gibt $true zurueck, wenn alles fuer den Test da ist.
    $gut = $true
    $hook = Hole '/eso/lib/gal_dualscreen/libgal_hook.so' 'libgal_hook.so'
    $player = Hole '/mnt/app/navigation/stream-player' 'stream-player'
    foreach ($p in @(
            @($hook, '/tmp/clustermap.yield', 'Kartenfenster laesst sich ausleihen'),
            @($player, '--no-ack', 'Player laeuft ohne Handy'),
            @($player, '--loop', 'Player spielt eine Datei in Schleife'),
            @($player, 'stock Kombi map restored', 'Player stellt die Karte selbst zurueck'))) {
        if (Enthaelt $p[0] $p[1]) { Sag ('JA    ' + $p[2]) 'Green' } else { Sag ('NEIN  ' + $p[2]) 'Red'; $gut = $false }
    }
    $r = Auto 'for b in pidin awk grep sleep cat rm; do command -v $b >/dev/null 2>&1 || echo FEHLT $b; done; echo BEFEHLE_GEPRUEFT'
    if ($r -notmatch 'BEFEHLE_GEPRUEFT') { Sag 'NEIN  Verbindung beim Pruefen abgerissen' 'Red'; return $false }
    if ($r -match 'FEHLT') { Sag ('NEIN  Im Auto fehlen Befehle: ' + (($r -split "`n" | Where-Object { $_ -match 'FEHLT' }) -join ', ')) 'Red'; $gut = $false } else { Sag 'JA    Alle noetigen Befehle sind im Auto' 'Green' }
    return $gut
}
function Karte-Laeuft { return ((Auto 'pidin ar | grep stream-player | grep tcp:// | grep -v grep') -match 'stream-player') }

$code = 0
try {
    Warte
    if ($Zurueck) {
        $r = Auto 'if [ -f /tmp/aidbild.sh ]; then sh /tmp/aidbild.sh zurueck; else rm -f /tmp/clustermap.yield; echo OHNE_SKRIPT; fi'
        Sag $r
        if ($r -match 'KARTE_ZURUECK') { Sag 'Die Karte laeuft wieder.' 'Green' }
        else { Sag 'Karte nicht bestaetigt. Ist Android Auto verbunden? Sonst Neustart: Power-Taste 10 s.' 'Yellow'; $code = 1 }
    } else {
        $gut = Pruefe
        $laeuft = Karte-Laeuft
        if ($laeuft) { Sag 'JA    Android-Auto-Karte laeuft im Tacho' 'Green' } else { Sag 'NEIN  Android-Auto-Karte laeuft gerade nicht im Tacho (Handy verbinden, Karte im Tacho waehlen)' 'Yellow' }
        if (-not $Zeigen) {
            if ($gut) { Sag 'ERGEBNIS: Der Standbild-Test ist in diesem Auto moeglich. Nichts geaendert.' 'Green' } else { Sag 'ERGEBNIS: So geht der Test nicht. Nichts geaendert.' 'Red'; $code = 1 }
        } else {
            if (-not $gut -or -not $laeuft) { throw 'Voraussetzungen fehlen. Nichts geaendert.' }
            if (-not $Ja) { if ((Read-Host "Auto steht und das Testbild soll jetzt $Sekunden Sekunden im Tacho erscheinen? (ja/nein)") -ne 'ja') { throw 'Abgebrochen, nichts geaendert.' } }
            foreach ($d in @(@($Video, 'aidbild.h264'), @('aidbild.sh', 'aidbild.sh'))) {
                Push-Location $Hier; try { Kopiere $d[0] ($Zugang + ':/tmp/' + $d[1]) } finally { Pop-Location }
                $da = Hole ('/tmp/' + $d[1]) ('uebertragen_' + $d[1])
                if ((Get-FileHash -LiteralPath $da).Hash -ne (Get-FileHash -LiteralPath (Join-Path $Hier $d[0])).Hash) { [void](Auto 'rm -f /tmp/aidbild.h264 /tmp/aidbild.sh'); throw 'Uebertragung fehlerhaft, Testdateien wieder entfernt.' }
            }
            [void](Auto ('sh /tmp/aidbild.sh zeigen ' + $Sekunden + ' </dev/null >/tmp/aidbild.log 2>&1 &'))
            Sag $(if ($Video -eq 'bild.h264') { 'Gestartet. Erst kurz VW-Karte und Startlogo, dann im Wechsel 15 s Entwurf und 10 s Messbild. Bitte beide fotografieren.' } else { 'Gestartet. Erst kurz VW-Karte und Startlogo, dann der Film.' }) 'Cyan'
            Sag 'Sofort beenden: 3_ZURUECK.cmd. Die Karte kommt auch ohne Laptop von selbst zurueck.'
            $bis = (Get-Date).AddSeconds($Sekunden + 75); $gezeigt = 0; $log = @()
            while ((Get-Date) -lt $bis) {
                Start-Sleep -Seconds 2
                $neu = @((Auto 'cat /tmp/aidbild.log') -split "`n" | Where-Object { $_ -match '^aidbild ' })
                if ($neu.Count -gt $gezeigt) { $log = $neu; $log[$gezeigt..($log.Count - 1)] | ForEach-Object { Sag ('Auto: ' + $_.Substring(8)) }; $gezeigt = $log.Count }
                if (($log -join ' ') -match 'aidbild ENDE|ABBRUCH') { break }
            }
            $alles = $log -join ' '
            foreach ($d in 'aidbild_player.log', 'gal_dualscreen.log') { try { [void](Hole ('/tmp/' + $d) $d) } catch { Sag ('Kein Protokoll ' + $d) } }
            if ($alles -match 'KARTE_ZURUECK') { [void](Auto 'rm -f /tmp/aidbild.h264 /tmp/aidbild.sh /tmp/aidbild.log /tmp/aidbild_player.log'); Sag 'Karte laeuft wieder, Testdateien entfernt.' 'Green' }
            if ($alles -match 'ABBRUCH') { [void](Auto 'rm -f /tmp/aidbild.h264 /tmp/aidbild.sh /tmp/aidbild.log /tmp/aidbild_player.log'); Sag 'Das Auto hat den Test selbst abgebrochen.' 'Yellow'; $code = 1 }
            elseif ($alles -match 'FEHLER') { Sag 'Der Player ist vorzeitig ausgestiegen, die Protokolle liegen in der Ablage.' 'Yellow'; $code = 1 }
            elseif ($alles -notmatch 'KARTE_ZURUECK') { Sag 'Rueckkehr der Karte nicht bestaetigt. Bitte 3_ZURUECK.cmd starten.' 'Red'; $code = 1 }
        }
    }
} catch { $code = 1; Sag ('ABBRUCH: ' + $_.Exception.Message) 'Red' }
Sag ('Ablage auf dem Laptop: ' + $Ablage)
exit $code
