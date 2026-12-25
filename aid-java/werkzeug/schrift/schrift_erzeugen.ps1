# Zeichnet Open Sans in drei Groessen vor und schreibt sie als Java-Klasse (src\golfaid\karte\SchriftDaten.java).
# Das Java im Auto hat keine Schriften und kein AWT. Als Text in einer Klasse braucht es auch keine Zusatzdatei im Jar.
$ErrorActionPreference = 'Stop'
$O = Split-Path -Parent $MyInvocation.MyCommand.Path
Add-Type -AssemblyName PresentationCore, WindowsBase
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @"
using System; using System.Collections.Generic; using System.Drawing; using System.Drawing.Imaging; using System.Drawing.Text;
using System.IO; using System.IO.Compression; using System.Runtime.InteropServices; using System.Text;
public static class Maler {
  static void Kurz(Stream s, int v) { s.WriteByte((byte)(v >> 8)); s.WriteByte((byte)v); }
  public static void Groesse(Stream aus, string datei, FontStyle stil, int px, int[] zeichen, double[] breiten) {
    var pfc = new PrivateFontCollection(); pfc.AddFontFile(datei);
    var f = new Font(pfc.Families[0], px, stil, GraphicsUnit.Pixel);
    int S = px * 3, X = px; var bild = new Bitmap(S, S, PixelFormat.Format32bppRgb); var g = Graphics.FromImage(bild);
    g.TextRenderingHint = TextRenderingHint.AntiAlias;
    var kopf = new MemoryStream(); var punkte = new MemoryStream(); var roh = new byte[S * S * 4];
    Kurz(kopf, px); Kurz(kopf, zeichen.Length);
    for (int n = 0; n < zeichen.Length; n++) {
      g.Clear(Color.Black);
      g.DrawString(((char)zeichen[n]).ToString(), f, Brushes.White, X, X / 2, StringFormat.GenericTypographic);
      var d = bild.LockBits(new Rectangle(0, 0, S, S), ImageLockMode.ReadOnly, bild.PixelFormat); Marshal.Copy(d.Scan0, roh, 0, roh.Length); bild.UnlockBits(d);
      int x0 = S, y0 = S, x1 = -1, y1 = -1;
      for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) if (roh[(y * S + x) * 4 + 1] >= 9) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y; }
      int w = x1 < 0 ? 0 : x1 - x0 + 1, h = x1 < 0 ? 0 : y1 - y0 + 1; if (w == 0) { x0 = X; y0 = X / 2; }
      Kurz(kopf, zeichen[n]); kopf.WriteByte((byte)Math.Round(breiten[n] * px)); kopf.WriteByte((byte)(sbyte)(x0 - X)); kopf.WriteByte((byte)(sbyte)(y0 - X / 2)); kopf.WriteByte((byte)w); kopf.WriteByte((byte)h);
      int halb = -1;
      for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) { int a = (roh[((y0 + y) * S + x0 + x) * 4 + 1] * 15 + 127) / 255; if (halb < 0) halb = a; else { punkte.WriteByte((byte)(halb << 4 | a)); halb = -1; } }
      if (halb >= 0) punkte.WriteByte((byte)(halb << 4));
    }
    kopf.WriteTo(aus); punkte.WriteTo(aus);
  }
  static uint Adler(byte[] b) { uint a = 1, c = 0; foreach (byte x in b) { a = (a + x) % 65521; c = (c + a) % 65521; } return c << 16 | a; }
  public static int Schreibe(byte[] roh, string ziel) {
    var m = new MemoryStream(); m.WriteByte(0x78); m.WriteByte(0xDA);
    using (var d = new DeflateStream(m, CompressionLevel.Optimal, true)) d.Write(roh, 0, roh.Length);
    uint p = Adler(roh); for (int i = 24; i >= 0; i -= 8) m.WriteByte((byte)(p >> i));
    byte[] z = m.ToArray(); var teile = new List<StringBuilder>(); int wert = 0, bits = 0, laenge = 60000; StringBuilder s = null;
    Action<int> zeichen = c => { if (laenge >= 60000) { s = new StringBuilder(); teile.Add(s); laenge = 0; }
      if (c == 34 || c == 92) s.Append('\\').Append((char)c); else if (c < 32 || c == 127) s.Append('\\').Append(Convert.ToString(c, 8).PadLeft(3, '0')); else s.Append((char)c); laenge += c == 0 ? 2 : 1; };
    foreach (byte b in z) { wert = wert << 8 | b; bits += 8; while (bits >= 7) { bits -= 7; zeichen(wert >> bits & 127); wert &= (1 << bits) - 1; } }
    if (bits > 0) zeichen(wert << (7 - bits) & 127);
    var j = new StringBuilder("package golfaid.karte;\n\n/** Erzeugt von werkzeug/schrift/schrift_erzeugen.ps1, nicht von Hand aendern. Open Sans, gepackt, je Zeichen 7 Bit. */\nfinal class SchriftDaten {\n    static final int ROH = " + roh.Length + ";\n    static final int GEPACKT = " + z.Length + ";\n\n    private SchriftDaten() { }\n\n    static String[] teile() {\n        return new String[] {\n");
    foreach (var t in teile) j.Append("            \"").Append(t).Append("\",\n");
    j.Append("        };\n    }\n}\n"); File.WriteAllText(ziel, j.ToString(), new UTF8Encoding(false)); return z.Length;
  }
}
"@
$fett = Join-Path $O 'opensans-bold.ttf'; $normal = Join-Path $O 'opensans-regular.ttf'
$wunsch = @(32..126) + @(161..383) + 399, 416, 417, 431, 432 + @(536..539) + 601 + @(902..974) + @(1024..1119) + 1168, 1169, 7838, 8211, 8212 + @(8216..8222) + 8226, 8230, 8364
$aus = New-Object IO.MemoryStream
foreach ($g in @($fett, 'Bold', 42), @($fett, 'Bold', 28), @($normal, 'Regular', 20)) {
    $t = New-Object Windows.Media.GlyphTypeface (New-Object Uri $g[0]); $k = $t.CharacterToGlyphMap
    $da = [int[]]@($wunsch | Where-Object { $_ -ne 173 -and $k.ContainsKey($_) }); $b = [double[]]@($da | ForEach-Object { $t.AdvanceWidths[$k[$_]] })
    [Maler]::Groesse($aus, $g[0], $g[1], $g[2], $da, $b)
    $fehlt = @($wunsch | Where-Object { $_ -ne 173 -and -not $k.ContainsKey($_) })
    "$($g[1]) $($g[2]): $($da.Count) Zeichen, fehlen $($fehlt.Count): $(($fehlt | Select-Object -First 12 | ForEach-Object { 'U+{0:X4}' -f $_ }) -join ' ')"
}
$n = [Maler]::Schreibe($aus.ToArray(), (Join-Path (Split-Path (Split-Path $O)) 'src\golfaid\karte\SchriftDaten.java'))
"Rohdaten $($aus.Length) Byte, gepackt $n Byte"
$t.Copyrights.Values | Select-Object -First 1; $t.LicenseDescriptions.Values | Select-Object -First 1