# Baut AID-Lyrics unter Windows, ohne Gradle. Gleiche Schritte wie bauen.sh.
#   powershell -ExecutionPolicy Bypass -File bauen.ps1
# Nötig: JDK 17 (javac im Pfad) und ANDROID_HOME mit platforms\android-35 und build-tools 35 (Ordner "35.0.0" oder "android-15").
# Ergebnis: apk\AID-Lyrics-<Version>.apk. Eine vorhandene Datei wird nur mit -Ueberschreiben ersetzt.
param([string]$Sdk = $env:ANDROID_HOME, [switch]$Ueberschreiben)
$ErrorActionPreference = 'Stop'
function Pruefe($was) { if ($LASTEXITCODE -ne 0) { throw "$was fehlgeschlagen ($LASTEXITCODE)" } }
if (-not $Sdk) { throw 'ANDROID_HOME ist nicht gesetzt (oder -Sdk angeben).' }
$BT = '35.0.0', 'android-15' | ForEach-Object { Join-Path $Sdk "build-tools\$_" } | Where-Object { Test-Path $_ } | Select-Object -First 1
$AJ = Join-Path $Sdk 'platforms\android-35\android.jar'
if (-not $BT -or -not (Test-Path $AJ)) { throw "In $Sdk fehlen build-tools 35 oder platforms\android-35." }
$A = Join-Path $PSScriptRoot 'lyricsapp'; $G = Join-Path $PSScriptRoot '..\gemeinsam\src' | Resolve-Path
$version = ([xml](Get-Content "$A\AndroidManifest.xml" -Raw -Encoding UTF8)).manifest.versionName
$ziel = Join-Path $PSScriptRoot "apk\AID-Lyrics-$version.apk"
if ((Test-Path $ziel) -and -not $Ueberschreiben) { throw "$ziel gibt es schon. Version im Manifest erhöhen oder -Ueberschreiben angeben." }
$T = Join-Path ([IO.Path]::GetTempPath()) "aidlyrics_$([Guid]::NewGuid().ToString('N'))"
foreach ($d in 'gen', 'cls', 'dex', 'pc') { New-Item -ItemType Directory "$T\$d" | Out-Null }
$ohneBom = New-Object Text.UTF8Encoding($false)
try {
    # 1. Aufteilung langer Zeilen am PC prüfen
    & javac -nowarn -Xlint:-removal -encoding UTF-8 -d "$T\pc" "$A\java\de\golfaid\lyrics\Zweizeilig.java" "$G\golfaid\lrc\Lrc.java" "$G\golfaid\lrc\Zeilen.java" "$PSScriptRoot\pruefung\de\golfaid\lyrics\Pruefung.java"; Pruefe 'javac Pruefung'
    & java '-Dfile.encoding=UTF-8' -cp "$T\pc" de.golfaid.lyrics.Pruefung | Select-Object -Last 1; Pruefe 'Pruefung'
    # 2. APK bauen
    & "$BT\aapt2.exe" compile --dir "$A\res" -o "$T\res.zip"; Pruefe 'aapt2 compile'
    & "$BT\aapt2.exe" link -o "$T\roh.apk" -I $AJ --manifest "$A\AndroidManifest.xml" --java "$T\gen" --auto-add-overlay -R "$T\res.zip"; Pruefe 'aapt2 link'
    $q = Get-ChildItem "$A\java", "$T\gen", $G -Recurse -Filter *.java | ForEach-Object { '"' + $_.FullName.Replace('\', '/') + '"' }
    [IO.File]::WriteAllLines("$T\quellen", [string[]]$q, $ohneBom)
    & javac '-Xlint:all,-options,-deprecation,-serial,-static,-dep-ann,-rawtypes,-unchecked,-removal' -Werror -source 8 -target 8 -encoding UTF-8 -bootclasspath "$AJ;$BT\core-lambda-stubs.jar" -d "$T\cls" "@$T\quellen"; Pruefe 'javac App'
    [IO.File]::WriteAllLines("$T\klassen", [string[]](Get-ChildItem "$T\cls" -Recurse -Filter *.class | ForEach-Object { $_.FullName }), $ohneBom)
    & "$BT\d8.bat" --release --min-api 26 --lib $AJ --output "$T\dex" "@$T\klassen"; Pruefe 'd8'
    Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
    $z = [IO.Compression.ZipFile]::Open("$T\roh.apk", 'Update')
    [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile($z, "$T\dex\classes.dex", 'classes.dex'); $z.Dispose()
    & "$BT\zipalign.exe" -f -p 4 "$T\roh.apk" "$T\aus.apk"; Pruefe 'zipalign'
    $ks = "$PSScriptRoot\signatur\debug.keystore"
    if (-not (Test-Path $ks)) { [void](New-Item -ItemType Directory -Force (Split-Path $ks)); & keytool -genkeypair -keystore $ks -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"; Pruefe 'keytool' }
    [void](New-Item -ItemType Directory -Force (Split-Path $ziel))
    & "$BT\apksigner.bat" sign --ks "$PSScriptRoot\signatur\debug.keystore" --ks-pass pass:android --ks-key-alias androiddebugkey --v4-signing-enabled false --out $ziel "$T\aus.apk"; Pruefe 'signieren'
    & "$BT\apksigner.bat" verify $ziel; Pruefe 'verify'
    "FERTIG: $ziel  SHA256 $((Get-FileHash $ziel).Hash)"
}
finally { Remove-Item $T -Recurse -Force -ErrorAction SilentlyContinue }
