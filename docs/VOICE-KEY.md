# The voice key

## How it works

On this firmware every hard key passes through one Java method before voice control, Android Auto or the menus see it:

```text
DSIKeyPanel -> AslTargetSystemKeyPanelHandling.processKeyEvent
            -> KeyLockService.processKeyEvent      <- we sit here
            -> SystemKeyUtil -> VW voice control / Android Auto
```

`KeyLockServiceFactory.createKeyLockService` creates that service. The build adds one call at its end, which wraps the
service in `golfaid.Tastenfilter`. The filter handles only key **50**, the voice key, and passes every other key through
untouched. If anything fails while wrapping, the original service is returned, so the keys keep working.

Key states from the car: 1 pressed, 0 released after a short press, 3 long, 4 very long, 100 released after a long
press. On P4174 "long" is 600 ms and "very long" 2000 ms.

- **Short** fires 0.35 s after release, because it has to wait for a possible second press. With `doppelt=aus` it fires at once.
- **Long** fires after 0.6 s, while the key is still held.
- **Double** fires on the second press.
- While Gemini is listening, any press ends it first (`gemini_beenden=1`).
- When the keys are locked (valet mode, factory reset), the press goes to the stock code.

With the add-on active, the built-in VW voice control no longer starts from this key. Use the emergency-off file to get
it back.

## Settings: `golf-aid.conf`

Looked up in this order, the first file found wins: `/tmp`, SD slot 1 (`/fs/sda0`), SD slot 2 (`/fs/sdb0`),
`/mnt/app/eso/hmi/lsd`. Checked every 3 s. During the first 20 s or so after start-up the built-in defaults apply:
`kurz=playpause`, `lang=lyrics`, `doppelt=tacho`.

| Key | Meaning | Value in our car |
|---|---|---|
| `kurz` | Action for a short press | `playpause` |
| `lang` | Action for a long press | `gemini` |
| `doppelt` | Action for a double press | `lyrics` |
| `doppelt_ms` | How long to wait for a second press | 350 (default) |
| `gemini_beenden` | 1 = any press ends a running assistant first | `1` |
| `protokoll` | 1 = write `/tmp/golf-aid.log` | `1` |
| `tasten_mitschreiben` | 1 = log every key, to find out what a button sends | `0` |

Actions: `playpause`, `weiter` (next), `zurueck` (previous), `gemini`, `lyrics`, `karte` (map window back to Google
Maps), `skript:<path>`, `aus` (nothing). `tacho` was meant to switch the cluster between its map and media view. It is
in the code, but **it had no effect in our car**.

The remaining keys in the file belong to an earlier variant ("Stufe 2", lyrics in the media view fed from the SD card).
That variant was built and tested on a computer, but never ran in the car.

**Check the file that is already in the car before you install anything.** We once overlooked that ours still said
`lang=gemini` while we expected `lang=lyrics`. Nothing was broken, but the lyrics never started.

## Emergency off

An empty file `golf-aid-aus` (or `golf-aid-aus.txt`) in the top folder of the SD card returns the key to its factory
behaviour within about 3 s, or about 20 s after a restart. It counts for as long as the card is inserted. The same file
in `/mnt/app/eso/hmi/lsd/` works without a card.

## Adding your own action

Add a line in `aid-java/src/golfaid/Aktionen.java`. It runs in the car's main interface thread, so it must return
at once. Start a thread for anything slow. For something simple, `skript:` needs no build at all.
