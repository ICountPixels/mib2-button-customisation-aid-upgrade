package golfaid.karte;

/**
 * Kleinster H.264-Schreiber für den stream-player, 800x480, Baseline, ohne Bibliothek und ohne Rechnen am Bild:
 * Ein schwarzes Anfangsbild, danach P-Bilder. Geänderte Blöcke stehen roh darin (I_PCM), alle anderen heißen "wie vorher".
 */
final class Video {
    static final int MBW = 50, MBH = 30;

    private byte[] b = new byte[190000];
    private int n;
    private int wert, bits;
    private int nullen;
    private int nummer;
    private final byte[] alt = new byte[Bild.BREITE * Bild.HOEHE];

    /** Was seit leeren() geschrieben wurde: puffer()[0..laenge()-1]. */
    byte[] puffer() { return b; }
    int laenge() { return n; }
    void leeren() { n = 0; }

    // ---- Bits

    /** Ein Byte in die laufende Einheit, mit dem vorgeschriebenen Trennbyte nach zwei Nullen. */
    private void raus(int x) {
        if (n + 2 > b.length) {
            byte[] g = new byte[b.length * 2];
            System.arraycopy(b, 0, g, 0, n);
            b = g;
        }
        if (nullen >= 2 && x <= 3) { b[n++] = 3; nullen = 0; }
        b[n++] = (byte) x;
        nullen = x == 0 ? nullen + 1 : 0;
    }

    private void u(int laenge, int x) {
        for (int i = laenge - 1; i >= 0; i--) {
            wert = wert << 1 | (x >> i & 1);
            if (++bits == 8) { raus(wert); wert = 0; bits = 0; }
        }
    }

    private void ue(int x) {
        x++;
        int l = 0;
        while (x >> l > 1) l++;
        u(l, 0);
        u(l + 1, x);
    }

    private void fuelle() { while (bits != 0) u(1, 0); }

    private void anfang(int kopf) {
        nullen = -9;            // der Startcode selbst wird nicht getrennt
        raus(0); raus(0); raus(0); raus(1);
        nullen = 0;
        raus(kopf);
    }

    private void ende() { u(1, 1); fuelle(); }

    private void aud(int art) { anfang(0x09); u(3, art); ende(); }

    // ---- Bilder

    /** Kennwerte und schwarzes Anfangsbild, zusammen rund 1,5 kB. */
    void beginne() {
        for (int i = 0; i < alt.length; i++) alt[i] = (byte) Bild.SCHWARZ;
        nummer = 0;
        aud(0);
        anfang(0x67);
        u(8, 66); u(8, 0xC0); u(8, 31);
        ue(0);
        ue(4);                  // Bildnummer mit 8 Bit
        ue(2);                  // Reihenfolge = Ausgabereihenfolge
        ue(1); u(1, 0);
        ue(MBW - 1); ue(MBH - 1);
        u(1, 1); u(1, 1); u(1, 0); u(1, 0);
        ende();
        anfang(0x68);
        ue(0); ue(0); u(1, 0); u(1, 0); ue(0); ue(0); ue(0); u(1, 0); u(2, 0); ue(0); ue(0); ue(0);
        u(1, 1); u(1, 0); u(1, 0);
        ende();
        anfang(0x65);
        ue(0); ue(7); ue(0); u(8, 0); ue(0); u(1, 0); u(1, 0); ue(0);
        ue(1);                  // kein Entblocken
        ue(25);
        fuelle();
        for (int i = 0; i < 256; i++) raus(Bild.SCHWARZ);
        for (int i = 0; i < 128; i++) raus(128);
        for (int i = 1; i < MBW * MBH; i++) {
            ue(3);              // Block = Mittelwert der Nachbarn, kein Rest: alles bleibt schwarz
            ue(0);
            ue(0);
            // "Keine Werte" wird neben dem rohen ersten Block anders geschrieben als sonst
            if (i == 1 || i == MBW) u(6, 3); else u(1, 1);
        }
        ende();
    }

    private void pKopf() {
        aud(1);
        anfang(0x41);
        nummer = nummer + 1 & 255;
        ue(0); ue(5); ue(0); u(8, nummer); u(1, 0); u(1, 0); u(1, 0); ue(0); ue(1);
    }

    void wieVorher() {
        pKopf();
        ue(MBW * MBH);
        ende();
    }

    /** Neues Bild des Ausschnitts. Gibt die Zahl der geänderten Blöcke zurück. */
    int zeige(byte[] neu) {
        pKopf();
        int gleich = 0, anders = 0;
        for (int my = 0; my < MBH; my++) for (int mx = 0; mx < MBW; mx++) {
            int o = geaendert(neu, mx - Bild.BX, my - Bild.BY);
            if (o < 0) { gleich++; continue; }
            ue(gleich);
            gleich = 0;
            anders++;
            ue(30);             // I_PCM in einem P-Bild
            fuelle();
            for (int y = 0; y < 16; y++, o += Bild.BREITE) for (int x = 0; x < 16; x++) raus(neu[o + x] & 255);
            for (int i = 0; i < 128; i++) raus(128);
        }
        if (gleich > 0) ue(gleich);
        ende();
        System.arraycopy(neu, 0, alt, 0, alt.length);
        return anders;
    }

    /** Beginn des Blocks im Ausschnitt oder -1, wenn er gleich geblieben ist oder außerhalb liegt. */
    private int geaendert(byte[] neu, int x, int y) {
        if (x < 0 || y < 0 || x >= Bild.BB || y >= Bild.BH) return -1;
        int o = (y * Bild.BREITE + x) * 16;
        for (int i = 0, p = o; i < 16; i++, p += Bild.BREITE) for (int k = 0; k < 16; k++) if (neu[p + k] != alt[p + k]) return o;
        return -1;
    }
}
