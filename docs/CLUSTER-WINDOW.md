# The cluster's map window

How we found the sizes, why the text sits where it sits, and how to put your own picture there.
Everything here was measured on one car: VW Golf 7.5, 800 x 480 cluster window, firmware `MHI2_ER_VWG13_P4174`.

![Safe areas](cluster-window.svg)

## Sizes

All numbers are pixels in the 800 x 480 picture, origin top left. The visible areas were read from a video of a test
grid (`kartenbild/bilder/messbild.png`) and are good to about 5 pixels.

| Area | x | y | Where it comes from |
|---|---|---|---|
| Whole window | 0..800 | 0..480 | Displayable 3, the size the player draws |
| Visible, large dials | 200..590 | 62..375 | Filmed test grid |
| Visible, small dials | 115..685 | 62..375 | Filmed test grid |
| Google Maps safe area | 127..673 | 52..398 | mib-cluster-map: insets top 52, bottom 82, left 127, right 127 (setting `auto`), 138 dpi |
| Drawing area of the lyrics | 192..608 | 48..384 | `Bild.java`: 26 x 21 blocks of 16 pixels, from block 12/3 |
| Text | 214..582 | 64..374 | `Bild.java`: centre 398, width 368 |
| Text actually painted by the test | 216..579 | 73..334 | Measured by the automatic test |

## Why it was done this way

- **Fit the large dials, not the small ones.** In the map view the driver can shrink the dials, in the media view not.
  The owner wanted to keep the dials large. What fits between large dials also fits between small ones.
- **Black outside the text.** The dials cover the edges anyway, and black blends into the cluster.
- **Centre at x = 398.** The free area is 200..590, so its exact centre is 395. The first film was centred there, and
  the widest line nearly touched the left dial. Three pixels to the right and a slightly narrower column (380 to 368)
  fixed that.
- **The drawing area starts at a multiple of 16.** H.264 works in blocks of 16 x 16 pixels. Aligning to them means only
  the changed blocks have to be sent.
- **Google's insets differ from ours.** They only tell the phone where to keep its own map elements. The map itself
  fills the whole window, so it may run under the dials. Text may not.

## Text layout

Title on top, up to two lines, always visible (28 px bold). Artist below, one line (20 px). The lyric line gets the
rest, centred, 42 px bold. If it does not fit, it drops to 28 px bold. Too long even then: shortened with "…".
A pause in the song shows three dots.

The font is pre-rendered (Open Sans) and stored as text inside the Java source, because the add-on brings its own font
and does not rely on one in the car.

## How the picture gets there

```text
golfaid.karte.Bild    paints title, artist, line into a grey picture
golfaid.karte.Video   writes it as H.264: one black key frame, then only changed blocks
   │  TCP 127.0.0.1:<port>
   ▼
stream-player         the player from mib-cluster-map, started with --no-ack
   │  displayable 3, context 70, display 4
   ▼
cluster
```

The head unit has no video encoder we could use from Java, so `Video.java` writes the stream itself. Changed blocks are
sent uncompressed (I_PCM). That is large per block, but simple and quick: 85 to 205 changed blocks gave 33 to 81 KB per
line in the car. Drawing took 10 to 15 ms, 84 ms for the very first picture. Sending took 1 to 5 ms.
After each line six tiny "nothing changed" frames follow, so the player shows the line at once. When nothing happens,
one such frame per second keeps the connection alive.

## Borrowing the window from Google Maps

This uses mib-cluster-map's
[yield file](https://github.com/MacsInSpace/mib-cluster-map/blob/main/docs/Development.md#yield-file). Do it in this order:

1. Refuse if `/tmp/clustermap.yield` already exists or no Android Auto player runs.
2. Create `/tmp/clustermap.yield`.
3. Wait until the other `stream-player` is gone. In the logs of our car it needed 0.56 to 0.61 s.
4. Only if it took 3 s or longer: wait another 3 s. The hook then had to kill its player and puts the stock map back a
   moment later, which would cover your picture.
5. Start your own `stream-player --no-ack tcp://127.0.0.1:<port>`.
6. Touch the yield file every 60 s. After 10 minutes without a touch the hook takes the window back.
7. To finish: close the video stream. The player ends and restores the stock map by itself. Then delete the yield file,
   and Google Maps returns.

The add-on also returns the window after 20 s without lyrics or in pause, when the phone disconnects, and after three
errors. If the Java side dies, the shell script still cleans up.

## Try a still picture first

`kartenbild/` shows a test picture for a minute and gives the window back. It writes only to `/tmp`, which is RAM, so a
restart removes everything. `1_PRUEFEN.cmd` only reads, `2_ZEIGEN.cmd` shows the picture, `3_ZURUECK.cmd` ends it early.
Put the cluster on its map view first. This is the safest first step on a new car, and it also gives you the
measurements for a cluster with other sizes.
