# Prueft das Jar der Stufe 3 am Laptop: echte Klassen und echtes Skript gegen ein nachgemachtes Auto (gal, pidin, dmdt, Player).
# Das Auto wird nicht beruehrt. -Fall einzeln oder ohne Angabe alle, je sechs gleichzeitig.
param([string]$Fall = '', [string]$Arbeit = (Join-Path $env:TEMP 'golfaid-stufe3'), [string]$Jdk = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot', [switch]$Vorbereitet)
$ErrorActionPreference = 'Stop'
$A = Split-Path -Parent $MyInvocation.MyCommand.Path
$jar = "$A\ergebnis\stufe3\VCAndroidAutoMusic.jar"
$sh = 'C:\Program Files\Git\bin\bash.exe'
$K = "$Arbeit\pruefklassen"
if (-not $Vorbereitet) {
    [void](New-Item -ItemType Directory -Force $K, "$Arbeit\bilder")
    & "$Jdk\bin\javac.exe" -encoding UTF-8 -nowarn -cp "$jar;$Arbeit\base.jar" -d $K @(Get-ChildItem "$A\test\karte" -Recurse -Filter *.java | ForEach-Object FullName)
    if ($LASTEXITCODE -ne 0) { throw 'Pruefklassen lassen sich nicht uebersetzen' }
    & "$Jdk\bin\java.exe" -cp $K Hilfe skript $jar "$Arbeit\skript.sh"
    if ($LASTEXITCODE -ne 0) { throw 'Skripttext fehlt' }
}
if (-not $Fall) {
    $alle = 'zeilen', 'einklinken', 'normal', 'pause', 'ohnetext', 'getrennt', 'schnell', 'absturz', 'ignoriert', 'keinekarte', 'haenger', 'klemmt', 'skripttot', 'hmitot', 'zaeh'
    & "$Jdk\bin\java.exe" -Xverify:all '-Dfile.encoding=UTF-8' -cp $K Hilfe bilder $jar "$Arbeit\bilder" 2>$null
    $laeuft = @(); $offen = [Collections.Queue]$alle
    while ($offen.Count -or @($laeuft | Where-Object { -not $_.HasExited }).Count) {
        while ($offen.Count -and @($laeuft | Where-Object { -not $_.HasExited }).Count -lt 6) {
            $f = $offen.Dequeue()
            $laeuft += Start-Process powershell -PassThru -WindowStyle Hidden -RedirectStandardOutput "$Arbeit\aus_$f.txt" -ArgumentList "-NoProfile -ExecutionPolicy Bypass -File `"$($MyInvocation.MyCommand.Path)`" -Fall $f -Arbeit `"$Arbeit`" -Vorbereitet"
        }
        Start-Sleep -Milliseconds 300
    }
    foreach ($f in $alle) { "== $f"; Get-Content "$Arbeit\aus_$f.txt" -Encoding UTF8 }
    return
}
[Console]::OutputEncoding = New-Object Text.UTF8Encoding($false)
$S = Join-Path $Arbeit "box_$Fall"
if (Test-Path $S) { Remove-Item -Recurse -Force $S }
foreach ($d in 'tmp', 'stub', 'proc', 'mnt\app\navigation', 'eso\bin\apps') { [void](New-Item -ItemType Directory -Force "$S\$d") }
$u = '/' + $S.Substring(0, 1).ToLower() + $S.Substring(2).Replace('\', '/')
$env:BOX = $u; $env:FALL = $Fall
function W($n, $t) { [IO.File]::WriteAllText("$S\$n", $t.Replace("`r", ''), (New-Object Text.UTF8Encoding($false))) }
W 'skript.sh' ("echo `$`$ > `$BOX/skriptpid`nset -- `"`$1`" `"`$BOX`"`n" + [IO.File]::ReadAllText("$Arbeit\skript.sh"))
W 'stub\pidin' @'
#!/bin/bash
echo "     pid name"
for f in $BOX/proc/*; do p=${f##*/}; [ -f "$f" ] || continue; if kill -0 $p 2>/dev/null; then echo "  $p `cat $f`"; else rm -f $f; fi; done
'@
W 'eso\bin\apps\dmdt' @'
#!/bin/bash
echo "dmdt $*" >> $BOX/dmdt.txt
[ "$1" = dc ] && echo $3 > $BOX/anzeige
exit 0
'@
# "--no-ack" ist unser Player, sonst ist es die Android-Auto-Karte
W 'mnt\app\navigation\stream-player' @'
#!/bin/bash
[ "$1" = --no-ack ] && WER=bild || WER=karte
echo "$0 $*" > $BOX/proc/$$
ende() { [ $FALL = haenger ] && [ $WER = bild ] && return; [ $FALL = zaeh ] && [ $WER = karte ] && sleep 4; echo 33 > $BOX/anzeige; echo "dmdt: stock Kombi map restored"; rm -f $BOX/proc/$$; exit 0; }
trap ende TERM
if [ $WER = karte ]; then
  sleep 1; echo 3k > $BOX/anzeige
  while [ -d $BOX ] && [ ! -f $BOX/schluss ]; do sleep 0.2; done; exit 0
fi
P=${2##*:}
exec 3<>/dev/tcp/127.0.0.1/$P || exit 1
echo "dmdt: cluster switched to the player"; echo 3b > $BOX/anzeige
case $FALL in
absturz) sleep 3; rm -f $BOX/proc/$$; exit 139 ;;
klemmt) while [ -d $BOX ] && [ ! -f $BOX/schluss ]; do sleep 0.2; done ;;
haenger) while [ -d $BOX ] && [ ! -f $BOX/schluss ]; do sleep 0.2; done ;;
*) cat <&3 > $BOX/strom.h264; ende ;;
esac
'@
W 'gal.sh' @'
#!/bin/bash
P=
while [ ! -f $BOX/schluss ]; do
  if [ -f $BOX/tmp/clustermap.yield ] && [ $FALL != ignoriert ]; then
    [ -n "$P" ] && { kill -TERM $P; wait $P; P=; [ $FALL = zaeh ] && { sleep 1.5; echo 33 > $BOX/anzeige; }; }
  elif [ -z "$P" ] || ! kill -0 $P 2>/dev/null; then
    $BOX/mnt/app/navigation/stream-player tcp://127.0.0.1:12346 >/dev/null 2>&1 & P=$!
  fi
  sleep 0.5
done
'@
if ($Fall -notin 'keinekarte', 'zeilen', 'einklinken') { [void](Start-Process $sh -ArgumentList "`"$S/gal.sh`"".Replace('\', '/') -WindowStyle Hidden -PassThru); $n = 0; while (-not (Test-Path "$S\anzeige") -and $n++ -lt 100) { Start-Sleep -Milliseconds 200 } }
$j = $S.Replace('\', '/')
try {
    & "$Jdk\bin\java.exe" '-Xmx46m' '-Xverify:all' '-Dfile.encoding=UTF-8' "-Dgolfaid.wurzel=$j" "-Dgolfaid.log=$j/log" "-Dgolfaid.shell=$sh" '-Dgolfaid.geduld=3000' '-Dgolfaid.fehlerpause=2000' `
        -cp "$K;$jar;$Arbeit\base.jar" golfaid.KartenPruefung $Fall $S "$Arbeit\bilder\lauf.h264" $sh $u
    if ($Fall -eq 'hmitot' -and $LASTEXITCODE -eq 0) {
        $n = 0; $gut = $false
        while (-not $gut -and $n++ -lt 40) { Start-Sleep 1; $gut = (Get-Content "$S\anzeige") -eq '3k' -and -not (Test-Path "$S\tmp\clustermap.yield") }
        "  $(if ($gut) { 'ok    ' } else { 'FEHLER' })  Karte ist ohne die Oberflaeche nach $n s wieder da"
    }
} finally { W 'schluss' '1' }
