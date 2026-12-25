# Briefing for an AI assistant

You are helping someone who may have no technical knowledge. This file is everything we learned while adding a
freely assignable voice key and live lyrics to a VW digital cluster. It separates what was seen in the car from what was
only tested on a laptop. Do not blur that line when you talk to your user.

## Rules that kept this safe

1. **Read before you change.** First find the firmware train, the file now in the car and the existing `golf-aid.conf`.
2. **Ask before every single change to the car**, in plain words: what, where, how to undo it.
3. **Parked only.** Engine running or charger connected for longer sessions.
4. **Rehearse the way back while the screen still works**, before the first restart with a new file.
5. **Never publish firmware**: `lsd.jxe`, `base.jar`, or any jar built here. Those jars contain a patched Volkswagen class.
   `.gitignore` blocks them. Do not work around it.
6. **Keep private data out** of logs, commits and issues: song titles, names, WLAN names, addresses, the VIN.
7. Say what is untested. A green laptop test says nothing about the car's Java, shell or display.

## The setup this ran on

| | |
|---|---|
| Car | VW Golf 7.5, Discover Pro (MIB2.5 High), digital cluster, 800 x 480 map window |
| Firmware | `MHI2_ER_VWG13_P4174` |
| Base package | MacsInSpace/mib-cluster-map v1.2.22 with NavActiveIgnore and `CLUSTERMAP_MUSIC_INFO=1` |
| Phone | Android 17, Android Auto 18.2, Spotify, AAWireless TWO+ adapter |
| Laptop | Windows 11, PowerShell 5.1, OpenSSH, JDK 17 |

## What runs where

| Part | Place | Job |
|---|---|---|
| `VCAndroidAutoMusic.jar` | `/mnt/app/eso/hmi/lsd/jars/` | The **only** file replaced. Loaded by `lsd.sh`, which stays untouched |
| `golf-aid.conf` | SD card, top folder | Key assignment |
| `/tmp/golf-aid.log` | RAM | Our log. Gone after a restart, so fetch it first |
| `/tmp/gal_dualscreen.log` | RAM | Log of mib-cluster-map: look for `focus.yield`, `player.stop`, `player.spawn` |
| AID-Lyrics (`android/`) | Phone | Fetches lyrics from LRCLIB and sends the current line through Android Auto |

### Hooks in the car's Java

| Class | Origin | Method | Call added |
|---|---|---|---|
| `KeyLockServiceFactory` | Firmware | `createKeyLockService`, before the return | `golfaid.Start.huelle` |
| `AndroidAutoTarget` | Music jar | `dsiAndroidAuto2UpdateNowPlayingData`, first statement | `golfaid.KartenLyrics.lied` |
| `AndroidAutoTarget` | Music jar | `dsiAndroidAuto2UpdatePlaybackState`, first statement | `golfaid.KartenLyrics.zustand` |

Every call sits in `try/catch (Throwable)`. Bytecode is inserted, the classes are not recompiled.

### How a lyric line reaches the cluster

1. The phone app reads Spotify's media session, looks up timed lyrics on lrclib.net and presents itself as a media app.
2. The title stays the song title. The line goes into the **artist** field, a long one continues in the **album** field.
   Android Auto fills the album from `DISPLAY_DESCRIPTION`, **not** from `METADATA_KEY_ALBUM`.
3. In the car, `golfaid.karte.Zeile` separates artist and lyrics: what arrives together with a new title is the real
   artist. If the field changes later while the title stays, it is a line. "♪" marks a pause.
   For the very first song after switching on, the artist can be missing.
4. `Bild` paints, `Video` encodes, `Sendung` sends, `Skript` borrows and returns the window. See
   [docs/CLUSTER-WINDOW.md](docs/CLUSTER-WINDOW.md).

No internet connection of the car and no lyrics on the SD card are needed.

## Facts about the head unit

- QNX 6.5, shell pdksh. **Missing here:** `cmp`, `date`. mib-cluster-map lists more commands that not every unit has.
  Compare files by copying them back and hashing them on the laptop.
- Java is IBM J9 with an old class library: class file version **46**, no `StringBuilder`, no `invokedynamic`, no class
  constants, no stack map frames. `Stufe3.java` converts JDK 17 output accordingly.
- `lsd.sh` starts Java with `-noverify`. **Broken bytecode is not noticed at load time.** Check before you install.
- Keys, timers and the watchdog answer share one thread. **Never touch files or wait there.** All file access is in
  background threads for that reason.
- `/tmp` is RAM. The clock restarts in 1970 after a restart, so file dates in the car mean little.
- `mv` over the running jar is fine: the running interface keeps its open file until the restart.
- The music jar brings its own `org.dsi.ifc.androidauto2.Constants` in which all `BUTTON_*` are 0. Hard-code the key
  codes: 84 assistant, 85 play/pause, 87 next, 88 previous.
- Some integers in `VCAndroidAutoMusic.jar` and `NavActiveIgnore.jar` of v1.2.22 are byte-reversed against P4174. In
  this setup it caused no visible fault. Keep it in mind when constants look absurd.
- SSH from Windows: the unit only speaks old algorithms. In `~/.ssh/config` for the car's host:
  `HostKeyAlgorithms +ssh-rsa`, `PubkeyAcceptedAlgorithms +ssh-rsa`, `MACs +hmac-sha1`,
  `KexAlgorithms +diffie-hellman-group14-sha1,diffie-hellman-group1-sha1`, `Ciphers +aes128-cbc,aes256-cbc,aes128-ctr`.
  Copy with `scp -O`.
- Windows PowerShell 5.1 strips double quotes from arguments to `ssh.exe`. Use commands without double quotes.
- The car's WLAN can drop in the middle of a copy. It did. Always copy under another name, read back, compare, then `mv`.

## Android Auto picks the media app in an odd way

If two apps play (Spotify and the lyrics app), Android Auto takes the **first playing one in a list** it got from
Android. Who pressed play last does not matter, and the list is not re-sent on play. So it kept jumping back to Spotify.
Fix in the app: make its own session briefly inactive and active again, which makes Android send the list anew with the
app in front. Confirmed with Android Auto 18.2. Google does not document this, so an update can change it.

## Measured in the car

| What | Value |
|---|---|
| Google Maps player gone after creating the yield file | 0.56 to 0.61 s |
| Hook starts its player again after the file is removed | about 0.02 s, video 0.5 s later |
| Key press to first picture sent, first build (with fixed 3 s wait) | 6.3 s |
| Start-up logo of the player | 2.5 s nominal |
| Drawing a line | 10 to 15 ms, first picture 84 ms |
| Sending a line | 1 to 5 ms, 33 to 81 KB |
| Long press / very long press | 600 ms / 2000 ms |

The second build drops the fixed 3 s wait in the normal case. It was copied to the car and its checksum verified, but
its switching time has not been measured there.

## Status, honestly

**Seen in the car:** short, long and double press; lyrics in the map window in time with a song; title always visible;
Google Maps returning; the emergency way back with a working screen (about 4 s).

**Laptop only:** the 15 failure cases of `stufe3_pruefen.ps1` (player crashes, hangs, ignores the stop, the script is
killed, the interface is killed, the phone disconnects, no map running, slow release and so on).

**Not tested:** driving, phone calls, long-term use, CPU load, any other firmware, SSH while the screen stays black,
building stage 1 from exactly this folder layout (the build of stage 3 from it was repeated and gave the same file as in the car).

**Did not work:** switching the cluster between map and media view from Java (`tacho`). The display ignores the request.

## Porting to another firmware

1. Get the user's own `lsd.jxe`, convert it ([docs/BUILD.md](docs/BUILD.md)). It never leaves the user's computer.
2. Check that these exist with the same signatures: the three hook methods above, `KeyLockService.processKeyEvent(int,int,int)`,
   everything `AidZugang.java` uses. The build stops if a hook method is missing or ambiguous.
3. Run `pruefskripte/refcheck.py <new jar> <base.jar>`: zero missing classes and members.
4. The build scripts check the SHA-256 of P4174's `base.jar` and of the music jar. For other files you must change those
   values. That is the moment to verify, not to click through.
5. Show the still picture from `kartenbild/` first and measure the visible area. Then adjust `Bild.java`
   (`MITTE`, `PLATZ`, `OBEN`, `UNTEN`, block area `BX BY BB BH`). Other clusters have other sizes, for example
   1010 x 376 on SEAT and Skoda or 1440 x 455 on many Audis. The displayable, context and display numbers (3 / 70 / 4,
   stock map 33) can differ too. `Video.java` is written for 800 x 480.
6. Adjust the known hashes in `einspielen/jar_wechseln.ps1` to your own build.

## Traps we walked into

- The config on the car's SD card differed from the one on the laptop. The feature seemed broken but was just not assigned.
- `static final` strings are copied into other classes by the compiler. That is why `Skript.text()` is a method.
- The player shows a frame only when more data follows. Hence the six empty frames after each line.
- Closing the stream is the reliable way to end the player. It restores the stock map itself.
- After a restart of the head unit the Google map can show a wrong position. That came from the car's own old position and
  had nothing to do with this add-on. Moving the car a few metres fixed it here.

## Glossary (the code is German)

| German | English | German | English |
|---|---|---|---|
| Sprachtaste, Taste | voice key, key | Zeile | line (of lyrics) |
| kurz / lang / doppelt | short / long / double | Lied, Titel | song, title |
| Tacho, Kombi, AID | digital cluster | Bild | picture |
| Karte, Kartenfenster | map, map window | Schrift | font |
| Stufe 1 / 2 / 3 | stage 1 voice key / 2 lyrics in media view (never in the car) / 3 lyrics in map window | Sendung | one borrowed session |
| Konfig, Belegung | settings, key assignment | Skript | shell script |
| einspielen | install in the car | zurueck | back |
| Aktionen | actions | Vorhalt | lead time (show earlier) |
| pruefen | check, test | bauen | build |
| Not-Aus | emergency off | leihen | borrow |
