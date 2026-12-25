# Malt die zwei Testbilder (800x480) fuer das Kartenfenster: entwurf.png und messbild.png.
# Sicher sichtbar ist laut gal_dualscreen.log (insets=52,82,127,127) nur x 127..672, y 52..397.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$Hier = Split-Path -Parent $MyInvocation.MyCommand.Path
$Aus = Join-Path $Hier 'bilder'
[void](New-Item -ItemType Directory -Force $Aus)

function Neu {
    $b = New-Object Drawing.Bitmap 800, 480, ([Drawing.Imaging.PixelFormat]::Format24bppRgb)
    $g = [Drawing.Graphics]::FromImage($b)
    $g.SmoothingMode = 'AntiAlias'; $g.TextRenderingHint = 'AntiAlias'
    return $b, $g
}
function Farbe([int]$r, [int]$gr, [int]$bl) { return New-Object Drawing.SolidBrush ([Drawing.Color]::FromArgb($r, $gr, $bl)) }
function Schrift([float]$px, [string]$stil = 'Bold') { return New-Object Drawing.Font 'Segoe UI', $px, ([Drawing.FontStyle]$stil), ([Drawing.GraphicsUnit]::Pixel) }

# --- Entwurf
$b, $g = Neu
$g.Clear([Drawing.Color]::FromArgb(10, 12, 18))
$mitte = New-Object Drawing.StringFormat; $mitte.Alignment = 'Center'; $mitte.LineAlignment = 'Center'
$verlauf = New-Object Drawing.Drawing2D.LinearGradientBrush (New-Object Drawing.Rectangle 150, 64, 76, 76), ([Drawing.Color]::FromArgb(70, 130, 230)), ([Drawing.Color]::FromArgb(150, 70, 200)), 45
$g.FillRectangle($verlauf, 150, 64, 76, 76)
$g.DrawString('Cover', (Schrift 18), (Farbe 255 255 255), (New-Object Drawing.RectangleF 150, 64, 76, 76), $mitte)
$g.DrawString('Liedtitel', (Schrift 30), (Farbe 255 255 255), 238, 64)
$g.DrawString('Interpret', (Schrift 22 'Regular'), (Farbe 170 180 195), 240, 102)
$g.DrawString("Hier steht groß`ndie aktuelle Zeile", (Schrift 50), (Farbe 255 255 255), (New-Object Drawing.RectangleF 127, 165, 546, 150), $mitte)
$g.DrawString('und darunter schon die nächste', (Schrift 28 'Regular'), (Farbe 140 150 168), (New-Object Drawing.RectangleF 127, 325, 546, 50), $mitte)
$g.Dispose(); $b.Save((Join-Path $Aus 'entwurf.png'), [Drawing.Imaging.ImageFormat]::Png); $b.Dispose()

# --- Messbild: Raster alle 50 Bildpunkte, beschriftet; gruen = vermutlich sichtbarer Bereich
$b, $g = Neu
$g.Clear([Drawing.Color]::FromArgb(25, 30, 45))
$duenn = New-Object Drawing.Pen ([Drawing.Color]::FromArgb(95, 105, 130)), 1
$dick = New-Object Drawing.Pen ([Drawing.Color]::FromArgb(230, 230, 230)), 2
for ($x = 0; $x -le 800; $x += 50) { $p = $duenn; if ($x % 100 -eq 0) { $p = $dick }; $g.DrawLine($p, $x, 0, $x, 480) }
for ($y = 0; $y -le 480; $y += 50) { $p = $duenn; if ($y % 100 -eq 0) { $p = $dick }; $g.DrawLine($p, 0, $y, 800, $y) }
$g.DrawRectangle((New-Object Drawing.Pen ([Drawing.Color]::FromArgb(60, 230, 90)), 4), 127, 52, 546, 346)
$s = Schrift 18
foreach ($y in 4, 215, 452) { for ($x = 0; $x -lt 800; $x += 100) { $g.DrawString("x$x", $s, (Farbe 255 220 60), ($x + 3), $y) } }
foreach ($x in 3, 353, 753) { for ($y = 100; $y -lt 480; $y += 100) { $g.DrawString("$y", $s, (Farbe 90 220 255), $x, ($y + 2)) } }
$g.DrawString('MESSBILD', (Schrift 40), (Farbe 255 255 255), (New-Object Drawing.RectangleF 127, 255, 546, 44), $mitte)
$g.Dispose(); $b.Save((Join-Path $Aus 'messbild.png'), [Drawing.Imaging.ImageFormat]::Png); $b.Dispose()

# Rohpunkte fuer h264.py
foreach ($n in 'entwurf', 'messbild') {
    $b = New-Object Drawing.Bitmap (Join-Path $Aus "$n.png")
    $d = $b.LockBits((New-Object Drawing.Rectangle 0, 0, 800, 480), 'ReadOnly', 'Format24bppRgb')
    $roh = New-Object byte[] ($d.Stride * 480)
    [Runtime.InteropServices.Marshal]::Copy($d.Scan0, $roh, 0, $roh.Length)
    $b.UnlockBits($d); $b.Dispose()
    if ($roh.Length -ne 1152000) { throw 'unerwartete Zeilenbreite' }
    [IO.File]::WriteAllBytes((Join-Path $env:TEMP "kartenbild_$n.bgr"), $roh)
}
'Bilder fertig'
