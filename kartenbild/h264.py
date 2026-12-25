"""Macht aus den Testbildern ein H.264-Video fuer den stream-player, ohne Codec-Bibliothek.

Jedes Bild: ein IDR aus I_PCM-Bloecken (verlustfrei), danach lauter P-Bilder "alles wie vorher".
Baseline, 800x480, 30 Bilder/s, ohne Umsortieren. Farben: BT.601, 16..235, so zeichnet der Player ohne Angabe.
"""
import os
import sys
import tempfile

W, H = 800, 480
MBW, MBH = W // 16, H // 16


class Bits:
    def __init__(self):
        self.b = bytearray()
        self.v = 0
        self.n = 0

    def u(self, n, x):
        for i in range(n - 1, -1, -1):
            self.v = self.v << 1 | (x >> i & 1)
            self.n += 1
            if self.n == 8:
                self.b.append(self.v)
                self.v = self.n = 0

    def ue(self, x):
        x += 1
        n = x.bit_length()
        self.u(n - 1, 0)
        self.u(n, x)

    def se(self, x):
        self.ue(2 * x - 1 if x > 0 else -2 * x)

    def fuell(self):
        while self.n:
            self.u(1, 0)

    def ende(self):
        self.u(1, 1)
        self.fuell()
        return bytes(self.b)


def nal(kopf, rbsp):
    aus = bytearray(b"\0\0\0\1" + bytes([kopf]))
    nullen = 0
    for x in rbsp:
        if nullen >= 2 and x <= 3:
            aus.append(3)
            nullen = 0
        aus.append(x)
        nullen = nullen + 1 if x == 0 else 0
    return bytes(aus)


def sps():
    b = Bits()
    b.u(8, 66)          # Baseline
    b.u(8, 0xC0)        # constraint_set0/1
    b.u(8, 31)          # Level 3.1
    b.ue(0)
    b.ue(4)             # frame_num mit 8 Bit
    b.ue(2)             # Reihenfolge = Ausgabereihenfolge
    b.ue(1)             # ein Referenzbild
    b.u(1, 0)
    b.ue(MBW - 1)
    b.ue(MBH - 1)
    b.u(1, 1)           # nur Vollbilder
    b.u(1, 1)
    b.u(1, 0)           # kein Beschnitt
    b.u(1, 0)           # keine VUI
    return nal(0x67, b.ende())


def pps():
    b = Bits()
    b.ue(0)
    b.ue(0)
    b.u(1, 0)           # CAVLC
    b.u(1, 0)
    b.ue(0)
    b.ue(0)
    b.ue(0)
    b.u(1, 0)
    b.u(2, 0)
    b.se(0)
    b.se(0)
    b.se(0)
    b.u(1, 1)           # Entblocken je Bild abschaltbar
    b.u(1, 0)
    b.u(1, 0)
    return nal(0x68, b.ende())


def aud(art):
    b = Bits()
    b.u(3, art)
    return nal(0x09, b.ende())


def idr(y, u, v, kennung):
    b = Bits()
    b.ue(0)
    b.ue(7)             # I
    b.ue(0)
    b.u(8, 0)
    b.ue(kennung)
    b.u(1, 0)
    b.u(1, 0)
    b.se(0)
    b.ue(1)             # kein Entblocken
    for my in range(MBH):
        for mx in range(MBW):
            b.ue(25)    # I_PCM
            b.fuell()
            for z in range(16):
                o = (my * 16 + z) * W + mx * 16
                b.b += y[o:o + 16]
            for f in (u, v):
                for z in range(8):
                    o = (my * 8 + z) * (W // 2) + mx * 8
                    b.b += f[o:o + 8]
    return nal(0x65, b.ende())


def wie_vorher(nummer):
    b = Bits()
    b.ue(0)
    b.ue(5)             # P
    b.ue(0)
    b.u(8, nummer & 255)
    b.u(1, 0)
    b.u(1, 0)
    b.u(1, 0)
    b.se(0)
    b.ue(1)
    b.ue(MBW * MBH)     # alle Bloecke uebernehmen
    return nal(0x41, b.ende())


def yuv(bgr):
    y = bytearray(W * H)
    u = bytearray(W * H // 4)
    v = bytearray(W * H // 4)
    for i in range(W * H):
        b, g, r = bgr[3 * i], bgr[3 * i + 1], bgr[3 * i + 2]
        y[i] = int(16.5 + 0.256788 * r + 0.504129 * g + 0.097906 * b)
    for j in range(H // 2):
        for i in range(W // 2):
            b = g = r = 0
            for o in (0, 1, W, W + 1):
                k = 3 * (j * 2 * W + i * 2 + o)
                b += bgr[k]
                g += bgr[k + 1]
                r += bgr[k + 2]
            b, g, r = b / 4, g / 4, r / 4
            u[j * W // 2 + i] = int(128.5 - 0.148223 * r - 0.290993 * g + 0.439216 * b)
            v[j * W // 2 + i] = int(128.5 + 0.439216 * r - 0.367788 * g - 0.071427 * b)
    return bytes(y), bytes(u), bytes(v)


def main():
    ziel = sys.argv[1]
    aus = bytearray()
    for kennung, (name, sekunden) in enumerate((("entwurf", 15), ("messbild", 10))):
        with open(os.path.join(tempfile.gettempdir(), "kartenbild_%s.bgr" % name), "rb") as f:
            y, u, v = yuv(f.read())
        with open(os.path.join(tempfile.gettempdir(), "kartenbild_%s.yuv" % name), "wb") as f:
            f.write(y + u + v)
        aus += aud(0) + sps() + pps() + idr(y, u, v, kennung)
        for n in range(1, sekunden * 30):
            aus += aud(1) + wie_vorher(n)
    with open(ziel, "wb") as f:
        f.write(aus)
    print(len(aus), "Bytes")


main()
