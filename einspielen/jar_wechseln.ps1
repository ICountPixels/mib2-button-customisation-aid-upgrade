<#
jar_wechseln.ps1 - tauscht genau eine Datei im Auto: /mnt/app/eso/hmi/lsd/jars/VCAndroidAutoMusic.jar

  JAR_WECHSELN.cmd                    nur ansehen: Welche Fassung liegt im Auto? Protokolle holen.   (NUR LESEN)
  JAR_WECHSELN.cmd -Stufe 1           Sprachtaste einspielen                                         (ÄNDERT)
  JAR_WECHSELN.cmd -Stufe 2           Sprachtaste + Lyrics einspielen                                (ÄNDERT)
  JAR_WECHSELN.cmd -Stufe 3           Sprachtaste + Lyrics im Kartenfenster einspielen             (ÄNDERT)
  ZURUECK.cmd (Doppelklick)           Original-Jar zurück, auch bei schwarzem Bildschirm             (ÄNDERT)
  JAR_WECHSELN.cmd -Belegung          golf-aid.conf auf die SD-Karte im Auto legen                   (ÄNDERT)

Die neue Fassung gilt erst nach einem Neustart (Power-Taste 10 s). lsd.sh bleibt unberührt.
#>
[CmdletBinding()]
param(
    [ValidateSet(0, 1, 2, 3)][int]$Stufe = 0,
    [switch]$Zurueck,
    [switch]$Belegung,
    [switch]$Ja,
    [int]$WarteMinuten = 10,
    [string]$Zugang = 'mib',
    [string]$SshKonfig = ''
)
Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'
$Hier = Split-Path -Parent $MyInvocation.MyCommand.Path
$Ordner = '/mnt/app/eso/hmi/lsd/jars'
$Jar = "$Ordner/VCAndroidAutoMusic.jar"
$Bekannt = @{
    '8BF78CCE4B59EEE9FFAE0F88393CA3E06127BF8F6EFAB7E5ADE69D501513C69F' = 'Original (nur Titelanzeige)'
    '8F087C5AFC8D7E522C16FE5ABC9B65E77B8A8B10DE919B96AE6AC720CD7576A2' = 'Stufe 1 (Sprachtaste)'
    '582CEC87AA64FA61C3FAD2D0DADE782786E091AC331A30A2E18F9A9D0985EC12' = 'Stufe 2 (Sprachtaste + Lyrics)'
    'B612DF96A76113B247EBA2D5B7629546096F1DEF482DC2E88D775567B3928B13' = 'Stufe 3 (Sprachtaste + Lyrics im Kartenfenster)'
    '11A52111082044867054967513FB962E213CE8EF83BA2E084E6571EE067621A3' = 'Stufe 3, erste Fassung vom 25.12.2026 15:40'
}
$SollOriginal = '8BF78CCE4B59EEE9FFAE0F88393CA3E06127BF8F6EFAB7E5ADE69D501513C69F'
$OriginalBytes = 52202
$script:SshFehler = ''
$Soll = @{ 1 = '8F087C5AFC8D7E522C16FE5ABC9B65E77B8A8B10DE919B96AE6AC720CD7576A2'; 2 = '582CEC87AA64FA61C3FAD2D0DADE782786E091AC331A30A2E18F9A9D0985EC12'; 3 = 'B612DF96A76113B247EBA2D5B7629546096F1DEF482DC2E88D775567B3928B13' }
$Win = ($env:OS -eq 'Windows_NT')
$Ssh = 'ssh'; $Scp = 'scp'; if ($Win) { $Ssh = 'ssh.exe'; $Scp = 'scp.exe' }
$Opt = @('-o', 'ConnectTimeout=4', '-o', 'ServerAliveInterval=3', '-o', 'ServerAliveCountMax=3')
if ($SshKonfig) { $Opt = @('-F', $SshKonfig) + $Opt }
$Ablage = Join-Path ([Environment]::GetFolderPath('UserProfile')) ('mib-backup' + [IO.Path]::DirectorySeparatorChar + 'jar_' + (Get-Date -Format 'yyyy-MM-dd_HHmmss'))
$Pfad = 'PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH; export PATH; '

function Sag { param([string]$T, [string]$F = 'Gray') $z = (Get-Date -Format 'HH:mm:ss') + '  ' + $T; Write-Host $z -ForegroundColor $F; if (Test-Path -LiteralPath $Ablage) { [IO.File]::AppendAllText((Join-Path $Ablage 'protokoll.txt'), $z + "`r`n") } }
function Auto {
    param([string]$Befehl)
    # Windows PowerShell 5.1 macht aus Fehlertext eines Programms sonst einen Abbruch.
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    $aus = New-Object System.Collections.Generic.List[string]; $err = New-Object System.Collections.Generic.List[string]
    try {
        # Fehlertext und Warnungen von ssh getrennt halten, sonst stehen sie mitten in der Antwort.
        & $Ssh @Opt $Zugang ($Pfad + $Befehl) 2>&1 | ForEach-Object { if ($_ -is [System.Management.Automation.ErrorRecord]) { $err.Add([string]$_) } else { $aus.Add([string]$_) } }
    } finally { $ErrorActionPreference = $alt }
    $script:SshFehler = (($err -join ' ') -replace '\s+', ' ').Trim()
    return ($aus -join "`n")
}
function Kopiere {
    param([string]$Von, [string]$Nach)
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try {
        $t = & $Scp -O -q @Opt $Von $Nach 2>&1 | ForEach-Object { [string]$_ }
        if ($LASTEXITCODE -ne 0 -and (@($t) -join ' ') -match 'unknown option|illegal option') { $t = & $Scp -q @Opt $Von $Nach 2>&1 | ForEach-Object { [string]$_ } }
        if ($LASTEXITCODE -ne 0) { throw ('scp: ' + (@($t) -join ' ')) }
    } finally { $ErrorActionPreference = $alt }
}
function Summe { param([string]$D) return (Get-FileHash -LiteralPath $D -Algorithm SHA256).Hash }
function Hole-Summe {
    param([string]$AutoPfad, [string]$Name)
    $z = Join-Path $Ablage $Name
    Push-Location $Ablage
    try { Kopiere ($Zugang + ':' + $AutoPfad) $Name } finally { Pop-Location }
    return (Summe $z)
}
function Klage {
    # Fehler, die auch in zehn Minuten nicht von selbst verschwinden
    if ($script:SshFehler -match 'Permission denied|Host key verification failed|Bad configuration|Bad owner') { throw ('Anmeldung am Auto geht nicht: ' + $script:SshFehler) }
    if ($script:SshFehler -match 'Could not resolve hostname') { throw ("Der SSH-Zugang '" + $Zugang + "' ist auf diesem Laptop nicht eingerichtet: " + $script:SshFehler) }
}
function Warte {
    $bis = (Get-Date).AddMinutes($WarteMinuten); $n = 0
    while ((Get-Date) -lt $bis) {
        if ((Auto 'echo BEREIT') -match 'BEREIT') { return }
        Klage
        if ($n++ % 20 -eq 0) { Sag ('Auto antwortet noch nicht (' + $script:SshFehler + '). Laptop ins Auto-WLAN bringen, ich versuche es laufend weiter.') 'Yellow' }
        Start-Sleep -Seconds 1
    }
    throw 'Keine Verbindung zum Auto.'
}
function Frage { param([string]$T) if ($Ja) { return }; $a = Read-Host ($T + ' (ja/nein)'); if ($a -ne 'ja') { throw 'Abgebrochen, nichts geändert.' } }
# Legt $Quelle (liegt schon im Auto) an die Stelle des Jars. Umbenennen statt Überschreiben: Die laufende
# Oberfläche behält ihre geöffnete Datei bis zum Neustart.
function Tausche {
    param([string]$Quelle)
    $b = 'mount -uw /mnt/app && mv -f ' + $Quelle + ' ' + $Jar + ' && sync && echo TAUSCH_OK; mount -ur /mnt/app 2>/dev/null || echo NOCH_SCHREIBBAR; ls -l ' + $Ordner
    return (Auto $b)
}

$code = 0
try {
    if ($Zurueck) {
        # Bei schwarzem Bildschirm kann das Zeitfenster kurz sein: Jeder Versuch ist EINE Verbindung, die alles erledigt.
        [void](New-Item -ItemType Directory -Force -Path $Ablage)
        $laptopOriginal = Join-Path (Join-Path $Hier 'jars') 'original.jar'
        $laptopSumme = ''; try { $laptopSumme = Summe $laptopOriginal } catch { }
        if ($laptopSumme -ne $SollOriginal) { Sag 'WARNUNG: jars\original.jar auf dem Laptop fehlt oder ist beschädigt. Es bleibt nur die Sicherung im Auto.' 'Red'; $laptopOriginal = $null }
        Sag ('Rückweg: Original-Jar zurücklegen. Ich versuche es bis zu ' + $WarteMinuten + ' Minuten lang im Sekundentakt.') 'Cyan'
        $neu = $Ordner + '/zurueck.neu'
        $befehl = 'echo BEREIT; mount -uw /mnt/app; S=`wc -c < ' + $Jar + '.original | sed ''s/ //g''`; if [ x$S = x' + $OriginalBytes + ' ]; then cp -p ' + $Jar + '.original ' + $neu + ' && mv -f ' + $neu + ' ' + $Jar + ' && sync && echo TAUSCH_OK; else echo SICHERUNG_FEHLT; fi'
        $bis = (Get-Date).AddMinutes($WarteMinuten); $n = 0; $fertig = $false; $vomLaptop = $false
        while (-not $fertig -and (Get-Date) -lt $bis) {
            $r = ''
            try {
                if (-not $vomLaptop) {
                    $r = Auto $befehl
                    if ($r -notmatch 'BEREIT') {
                        Klage
                        if ($n++ % 20 -eq 0) { Sag ('Auto antwortet noch nicht (' + $script:SshFehler + '). Laptop muss im Auto-WLAN sein.') 'Yellow' }
                        Start-Sleep -Seconds 1; continue
                    }
                    if ($r -match 'SICHERUNG_FEHLT' -and $laptopOriginal) { Sag 'Die Sicherung im Auto fehlt oder ist unvollständig. Ich nehme das Original vom Laptop.' 'Yellow'; $vomLaptop = $true; continue }
                } else {
                    [void](Auto 'mount -uw /mnt/app')
                    Push-Location (Split-Path -Parent $laptopOriginal); try { Kopiere 'original.jar' ($Zugang + ':' + $neu) } finally { Pop-Location }
                    if ((Hole-Summe $neu 'zurueck.jar') -ne $SollOriginal) { throw 'Übertragung unvollständig' }
                    $r = Auto ('mv -f ' + $neu + ' ' + $Jar + ' && sync && echo TAUSCH_OK')
                }
                if ($r -match 'TAUSCH_OK') { Sag 'Tausch gemeldet, ich prüfe.' }
                $s = Hole-Summe $Jar 'nachher.jar'
                if ($s -eq $SollOriginal) {
                    # Zurücklesen kann aus dem Zwischenspeicher kommen: Erst ein bestätigtes sync zählt.
                    if ((Auto 'sync && echo SYNC_OK') -match 'SYNC_OK') { $fertig = $true } else { Sag 'Datei stimmt, das endgültige Schreiben ist noch nicht bestätigt. Weiter.' 'Yellow'; Start-Sleep -Seconds 1 }
                }
                elseif ($laptopOriginal) { Sag ('Falsche Prüfsumme (' + $s.Substring(0, 16) + '...). Ich nehme das Original vom Laptop.') 'Yellow'; $vomLaptop = $true }
            } catch {
                if ($_.Exception.Message -match '^(Anmeldung am Auto|Der SSH-Zugang)') { throw }
                Sag ('Versuch gescheitert (' + $_.Exception.Message + '), weiter.') 'Yellow'
                Start-Sleep -Seconds 1
            }
        }
        if (-not $fertig) { throw 'Das Original liegt nicht nachweislich im Auto. Noch einmal starten, sonst rettung.ps1 benutzen.' }
        [void](Auto 'mount -ur /mnt/app')
        Sag 'Original liegt wieder im Auto (Prüfsumme stimmt). Jetzt neu starten: Power-Taste 10 s.' 'Green'
    } else {
        [void](New-Item -ItemType Directory -Force -Path $Ablage)
        Warte
        $jetzt = Hole-Summe $Jar 'vorher.jar'
        $name = 'UNBEKANNT'; if ($Bekannt.ContainsKey($jetzt)) { $name = $Bekannt[$jetzt] }
        Sag ('Im Auto liegt: ' + $name + '  ' + $jetzt.Substring(0, 16) + '...') 'Cyan'
        $zeile = Auto ('grep -c VCAndroidAutoMusic.jar /mnt/app/eso/hmi/lsd/lsd.sh')
        Sag ('Startzeilen in lsd.sh mit diesem Jar: ' + $zeile.Trim())
        foreach ($p in @('/tmp/golf-aid.log', '/tmp/VCAndroidAuto.log')) {
            try { [void](Hole-Summe $p ($p.Substring(5))); Sag ('Protokoll geholt: ' + $p) } catch { Sag ('Kein Protokoll ' + $p) }
        }
        if ($Belegung) {
            Frage 'golf-aid.conf auf die SD-Karte in Schacht 1 (/fs/sda0) schreiben?'
            [void](Auto 'mount -uw /fs/sda0; if [ -f /fs/sda0/golf-aid.conf ]; then cp /fs/sda0/golf-aid.conf /fs/sda0/golf-aid.alt; fi')
            Push-Location $Hier; try { Kopiere 'golf-aid.conf' ($Zugang + ':/fs/sda0/golf-aid.conf') } finally { Pop-Location }
            if ((Hole-Summe '/fs/sda0/golf-aid.conf' 'golf-aid.conf') -ne (Summe (Join-Path $Hier 'golf-aid.conf'))) { throw 'Belegung kam nicht richtig an.' }
            [void](Auto 'sync')
            Sag 'Belegung liegt auf der Karte (Prüfsumme stimmt).' 'Green'
        }
        if ($Stufe -gt 0) {
            $datei = Join-Path (Join-Path $Hier 'jars') ('stufe' + $Stufe + '.jar')
            if ((Summe $datei) -ne $Soll[$Stufe]) { throw ('Die Datei auf dem Laptop ist beschädigt: ' + $datei) }
            if ($name -eq 'UNBEKANNT') { throw 'Im Auto liegt ein unbekanntes Jar (vielleicht nach einem Paket-Update). Nichts geändert, bitte erst klären.' }
            if ($jetzt -eq $Soll[$Stufe]) { throw ('Stufe ' + $Stufe + ' liegt schon im Auto. Nichts geändert.') }
            if ($zeile -notmatch '(?m)^\s*1\s*$') { throw 'lsd.sh lädt das Jar nicht genau einmal. Nichts geändert.' }
            Frage ('Jetzt "' + $name + '" durch Stufe ' + $Stufe + ' ersetzen?')
            $r = Auto ('mount -uw /mnt/app && rm -f ' + $Ordner + '/golfaid.neu && df -k /mnt/app | tail -1')
            Sag ('Platz: ' + $r.Trim())
            Push-Location (Join-Path $Hier 'jars'); try { Kopiere ('stufe' + $Stufe + '.jar') ($Zugang + ':' + $Ordner + '/golfaid.neu') } finally { Pop-Location }
            if ((Hole-Summe ($Ordner + '/golfaid.neu') 'uebertragen.jar') -ne $Soll[$Stufe]) { [void](Auto ('rm -f ' + $Ordner + '/golfaid.neu; mount -ur /mnt/app')); throw 'Übertragung fehlerhaft, neue Datei gelöscht. Im Auto gilt weiter die alte Fassung.' }
            # Sicherung: unter anderem Namen anlegen, zurücklesen, prüfen, dann erst umbenennen. Eine gute bleibt unberührt.
            $sicherung = $Jar + '.original'
            $sich = ''; if ((Auto ('ls ' + $sicherung)) -match 'original') { try { $sich = Hole-Summe $sicherung 'sicherung.jar' } catch { } }
            if ($sich -ne $SollOriginal) {
                if ($jetzt -eq $SollOriginal) { [void](Auto ('cp -p ' + $Jar + ' ' + $sicherung + '.neu && sync')) }
                else { Push-Location (Join-Path $Hier 'jars'); try { Kopiere 'original.jar' ($Zugang + ':' + $sicherung + '.neu') } finally { Pop-Location } }
                $sich = ''; try { $sich = Hole-Summe ($sicherung + '.neu') 'sicherung.jar' } catch { }
                if ($sich -ne $SollOriginal) { [void](Auto ('rm -f ' + $sicherung + '.neu ' + $Ordner + '/golfaid.neu; mount -ur /mnt/app')); throw 'Die Sicherung ließ sich nicht anlegen. Nichts getauscht, im Auto gilt weiter die alte Fassung.' }
                if ((Auto ('mv -f ' + $sicherung + '.neu ' + $sicherung + ' && sync && echo SICHER_OK')) -notmatch 'SICHER_OK') { throw 'Die Sicherung ließ sich nicht umbenennen. Nichts getauscht, im Auto gilt weiter die alte Fassung.' }
            }
            Sag 'Sicherung des Originals liegt im Auto und stimmt.'
            $r = Tausche ($Ordner + '/golfaid.neu')
            Sag $r
            # Ab hier kann getauscht sein. Reißt die Verbindung ab, so lange nachsehen, bis es klar ist.
            $nach = ''; $sicher = $false; $bis = (Get-Date).AddMinutes($WarteMinuten)
            while (-not ($nach -and $sicher) -and (Get-Date) -lt $bis) {
                try { $nach = Hole-Summe $Jar 'nachher.jar'; $sicher = ((Auto 'sync && echo SYNC_OK') -match 'SYNC_OK') } catch { $nach = '' }
                if (-not ($nach -and $sicher)) { Sag ('Verbindung unterbrochen, ich sehe weiter nach, was im Auto liegt (' + $script:SshFehler + ').') 'Yellow'; Start-Sleep -Seconds 2 }
            }
            if (-not $nach) { throw 'UNKLAR, ob getauscht wurde. NICHT neu starten. Laptop ins Auto-WLAN bringen und JAR_WECHSELN.cmd doppelklicken: Es zeigt, welche Fassung im Auto liegt.' }
            if (-not $sicher) { throw 'Das Auto bestätigt das endgültige Schreiben nicht. NICHT neu starten, JAR_WECHSELN.cmd noch einmal starten.' }
            if ($nach -eq $jetzt) { throw 'Der Tausch hat nicht geklappt. Im Auto liegt unverändert die alte Fassung, ein Neustart ist unbedenklich.' }
            if ($nach -ne $Soll[$Stufe]) { throw 'Im Auto liegt eine falsche Datei. NICHT neu starten, sofort ZURUECK.cmd starten.' }
            if ($r -match 'NOCH_SCHREIBBAR') { Sag 'Hinweis: /mnt/app ist noch schreibbar. Das ändert sich mit dem Neustart.' 'Yellow' }
            Sag ('Stufe ' + $Stufe + ' liegt im Auto, Sicherung liegt daneben (beide Prüfsummen stimmen). Neustart: Power-Taste 10 s.') 'Green'
            Sag 'Bleibt der Bildschirm nach 3 Minuten schwarz: ZURUECK.cmd doppelklicken.' 'Yellow'
        }
    }
} catch {
    $code = 1
    Sag ('ABBRUCH: ' + $_.Exception.Message) 'Red'
}
Sag ('Ablage auf dem Laptop: ' + $Ablage)
exit $code
