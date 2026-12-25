# Installing, using and going back

At your own risk, parked only. Have your assistant read [AGENTS.md](../AGENTS.md) first.

## Before you start

- mib-cluster-map works, including Google Maps on the cluster and the song title in the media view.
- SSH to the head unit works from the laptop. The scripts expect the host name `mib` in `~/.ssh/config`.
- The laptop is charged and in the car's WLAN, and it stays there until the car has restarted properly.
- `einspielen/jars/` holds `original.jar`, `stufe1.jar` and `stufe3.jar` ([BUILD.md](BUILD.md)).

## Install

Run these from the `einspielen` folder. The script asks before it changes anything.

| Step | Command | What happens |
|---|---|---|
| 1 | `.\JAR_WECHSELN.cmd` | **Reads only.** Shows which version is in the car, fetches the logs |
| 2 | `.\JAR_WECHSELN.cmd -Stufe 1` | Installs the voice key. Do **not** restart yet |
| 3 | `.\ZURUECK.cmd` | Rehearses the way back: the original is in place again |
| 4 | `.\JAR_WECHSELN.cmd -Stufe 1` | Installs it again |
| 5 | Hold the power button for about 10 s | Restart. Check the voice key |
| 6 | `.\JAR_WECHSELN.cmd -Stufe 3`, then restart | Adds the lyrics in the map window |

The script keeps the original in the car as `VCAndroidAutoMusic.jar.original`, copies the new file under another name,
reads it back, compares SHA-256 and only then swaps.

`.\JAR_WECHSELN.cmd -Belegung` copies `einspielen/golf-aid.conf` to SD slot 1 and keeps the old one as `golf-aid.alt`.
Look at the file that is already on the card first.

## The phone

1. Install the AID-Lyrics app. The first button in the app opens the notification access setting. Allow it. The app only
   uses it to see what is playing, it does not read notifications.
2. Set its battery use to "unrestricted".
3. In Android Auto's developer settings allow unknown sources, then reconnect. Without this the app does not show up in
   Android Auto's app list. In our car the lyrics also worked while it was off, once the app had been picked up as the
   active player.
4. If lines come too early or too late, change the time offset in the app.

The app sends title, artist, album and length of the running Spotify song to lrclib.net, also when you are not in the
car. Remove the notification access to stop that.

## Use

1. Put the cluster on its map view. Play a song through AID-Lyrics.
2. Double press the voice key. The stock map, then the player's logo, then the lyrics appear.
3. Double press again and Google Maps comes back.

After every restart the lyrics are off. They also end by themselves after 20 s without lyrics or in pause, and return
when there is text again.

## Going back

| Problem | What to do |
|---|---|
| The key misbehaves, the screen works | Empty file `golf-aid-aus` in the top folder of the SD card, wait 3 s |
| You want the original | `ZURUECK.cmd`, then restart |
| **Black screen for more than 3 minutes** | `ZURUECK.cmd` with the laptop in the car's WLAN. It retries every second for 10 minutes. Then restart |

`ZURUECK.cmd` was rehearsed with a working screen and took about 4 s. **It was never tried with a black screen.** We
only know from the unit's program code that SSH should be reachable then. That is the remaining risk.

After an update of mib-cluster-map its own music jar is back in the car, and this add-on has to be installed again.

## Something does not work

Do not restart. The logs are in RAM and would be gone. Run `.\JAR_WECHSELN.cmd`: it copies `/tmp/golf-aid.log` to
`mib-backup` in your user folder. Lines with `Kartenlyrics` tell what happened. The log contains song titles and lyrics,
so do not post it unread.
