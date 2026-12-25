# Baut Stufe 3 (Stufe 1 + mitlaufende Lyrics im Kartenfenster) unter Windows, nur mit JDK 17 und Python.
# Ergebnis: ergebnis\stufe3\VCAndroidAutoMusic.jar. Aendert nichts am Auto.
param([string]$Jdk = 'C:\Program Files\Eclipse Adoptium\jdk-17.0.21.10002-hotspot', [string]$Arbeit = (Join-Path $env:TEMP 'golfaid-stufe3'))
$ErrorActionPreference = 'Stop'
$A = Split-Path -Parent $MyInvocation.MyCommand.Path
$P = Split-Path -Parent $A
function Pruefe($datei, $soll) { if ((Get-FileHash $datei).Hash -ne $soll) { throw "Falsche Datei: $datei" } }
function Rufe($exe, [string[]]$arg) { & $exe @arg; if ($LASTEXITCODE -ne 0) { throw "$exe endete mit $LASTEXITCODE" } }
[void](New-Item -ItemType Directory -Force $Arbeit, "$A\ergebnis\stufe3")
foreach ($d in 'klassen', 'attrappe', 'attrappe_klassen', 'werkzeug', 'leer') { if (Test-Path "$Arbeit\$d") { Remove-Item -Recurse -Force "$Arbeit\$d" }; [void](New-Item -ItemType Directory "$Arbeit\$d") }
$basis = "$Arbeit\base.jar"
if (-not (Test-Path $basis)) {
    Copy-Item "$P\firmware\base.jar" $basis   # your own lsd.jxe, converted (docs/BUILD.md)
}
Pruefe $basis '34b60af07e17d52ba8810bc85ea5444c62806488a97c67da1f4b59ae39dcb7a6'
$stufe1 = "$P\einspielen\jars\stufe1.jar"
if ((Get-FileHash $stufe1).Hash -ne (Get-FileHash "$A\ergebnis\stufe1\VCAndroidAutoMusic.jar").Hash) { throw 'stufe1.jar stimmt nicht mit dem Bauergebnis ueberein' }
# Der Compiler verlangt StringBuilder, das Auto hat ihn nicht. Stufe3.java ersetzt ihn danach durch StringBuffer.
[void](New-Item -ItemType Directory "$Arbeit\attrappe\java\lang")
$arten = 'Object', 'String', 'char', 'int', 'long', 'boolean', 'float', 'double'
[IO.File]::WriteAllText("$Arbeit\attrappe\java\lang\StringBuilder.java", "package java.lang; public final class StringBuilder { public StringBuilder() {} public StringBuilder(String s) {} public native String toString(); $(($arten | ForEach-Object { "public native StringBuilder append($_ x);" }) -join ' ') }")
$java8 = '-source', '8', '-target', '8', '-encoding', 'UTF-8', '-Xlint:-options', '-proc:none', '-g:source,lines'
Rufe "$Jdk\bin\javac.exe" ($java8 + '-bootclasspath', $basis, '-extdirs', "$Arbeit\leer", '-d', "$Arbeit\attrappe_klassen", "$Arbeit\attrappe\java\lang\StringBuilder.java")
$quellen = @("$A\src\golfaid\Aktionen.java", "$A\src\golfaid\KartenLyrics.java") + @(Get-ChildItem "$A\src\golfaid\karte\*.java" | ForEach-Object FullName)
Rufe "$Jdk\bin\javac.exe" ($java8 + '-bootclasspath', "$stufe1;$basis;$Arbeit\attrappe_klassen", '-extdirs', "$Arbeit\leer", '-implicit:none', '-d', "$Arbeit\klassen" + $quellen)
$auf = 'org.objectweb.asm', 'org.objectweb.asm.tree', 'org.objectweb.asm.commons' | ForEach-Object { '--add-exports'; "java.base/jdk.internal.$_=ALL-UNNAMED" }
Rufe "$Jdk\bin\javac.exe" ($auf + '-encoding', 'UTF-8', '-d', "$Arbeit\werkzeug", "$A\werkzeug\Stufe3.java")
$ziel = "$A\ergebnis\stufe3\VCAndroidAutoMusic.jar"
Rufe "$Jdk\bin\java.exe" ($auf + '-cp', "$Arbeit\werkzeug", 'Stufe3', $stufe1, "$Arbeit\klassen", $ziel)
"Fertig: $ziel, $((Get-Item $ziel).Length) Byte, SHA256 $((Get-FileHash $ziel).Hash)"
