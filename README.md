# MIB2 Button Customisation & AID Upgrade

**Voice key remapping and live lyrics on the VW digital cluster (AID), MIB2.5 High**

Shared for information and free to use, at your own risk. I cannot offer support, but issues are open so that users can
help each other.

An add-on for [MacsInSpace/mib-cluster-map](https://github.com/MacsInSpace/mib-cluster-map), which puts the phone's
Google Maps on the digital cluster. This repository adds two things on top of it:

1. **The voice key on the steering wheel can be freely assigned.** Short, long and double press each get their own
   action: play/pause, next track, Gemini, lyrics, your own script and more.
2. **Your own picture in the cluster's map window.** Here it shows live lyrics with the song title. One double press
   borrows the window from Google Maps, another one gives it back.

![Double press on the voice key: Google Maps, stock map, player logo, live lyrics](media/demo.gif)

[Full video, 18 s, no sound](media/demo.mp4). The map and the surroundings are blurred on purpose. In the video the
Google map looks almost white because the camera overexposed it. Up close, with the map content removed and the position
dot redrawn, only the Google logo is original:

<img src="media/google-maps-on-cluster.jpg" width="560" alt="Google Maps on the cluster, map content removed">

A video of Google Maps in action on the cluster is coming soon. For privacy reasons I had to make the map unrecognisable
for now.

## Disclaimer

**Legal requirements and personal health conditions always take precedence over anything described here.** Please check
what applies to you before using it, for example traffic law, vehicle approval, insurance and warranty.

Moving text on the cluster can be very distracting for some people, especially with ADHD. Everyone decides for themselves
whether to use it, at their own risk.

This modifies software in the car. Even if you do everything correctly, some risk always remains. In the worst case the
centre screen stays black, so test the way back first and work on it only while parked.

**About this project**

- **I have no programming skills.** I made the decisions, pressed the buttons in the car and took the videos.
- **Everything that had not already been tested by others was built, tested and safeguarded by Claude Opus 5.6.**
- I worked only with Astra 6.3, Opus 5.5 and Opus 5.6. In my opinion Opus 5.6 could have done all of it alone.
- One car, one firmware: VW Golf 7.5, Discover Pro, digital cluster, train **`MHI2_ER_VWG13_P4174`**,
  mib-cluster-map **v1.2.22**, Android Auto over an AAWireless TWO+ adapter. Other trains need their own check.

The point of this repository: **someone without technical knowledge can do this too**, by giving an AI assistant the
right information. [AGENTS.md](AGENTS.md) is written for that assistant and holds everything we learned.

## What works

| | Status |
|---|---|
| Short press: play/pause | Works in the car |
| Long press: Gemini | Works in the car |
| Double press: lyrics in the map window on/off | Works in the car |
| Song title always visible, long lines wrapped | Works in the car |
| Google Maps comes back afterwards | Works in the car |
| Shorter switching time (no fixed 3 s wait) | Installed, tested on the laptop, not yet measured in the car |
| While driving, during a phone call | Not tested |
| Any other firmware than P4174 | Not tested |

Switching to lyrics takes several seconds, because Google Maps has to let go of the window first. The first run in the
car took 6.3 s from the key press to the first picture sent, plus the player's start-up logo. Once it runs, a new line
is drawn in under 0.1 s.

## Assign the voice key

The assignment is a plain text file, `golf-aid.conf`, in the top folder of the SD card in the car. A change is picked
up after about 3 seconds, without a restart. Keywords are German, because the code is:

```ini
kurz=playpause     # short press
lang=gemini        # long press (0.6 s)
doppelt=lyrics     # double press
```

| Action | What it does |
|---|---|
| `playpause` | Play / pause |
| `weiter`, `zurueck` | Next / previous track |
| `gemini` | The phone's assistant through Android Auto |
| `lyrics` | Live lyrics in the map window on/off |
| `karte` | Force the map window back to the Google map |
| `skript:/fs/sda0/name.sh` | Run your own script from the SD card |
| `aus` | Nothing |

**Emergency off:** put an empty file named `golf-aid-aus` in the top folder of the SD card. The key then behaves as it
left the factory, for as long as the card stays in. All settings: [docs/VOICE-KEY.md](docs/VOICE-KEY.md).

## The map window: sizes and why

The window is **800 x 480** pixels, but the round dials cover its sides. We measured what stays visible with a test
picture, a grid shown in the car and filmed:

![Safe areas in the 800 x 480 map window](docs/cluster-window.svg)

| Area | x | y | Size |
|---|---|---|---|
| Whole window | 0..800 | 0..480 | 800 x 480 |
| Visible with **large** dials | 200..590 | 62..375 | 390 x 313 |
| Visible with **small** dials | 115..685 | 62..375 | 570 x 313 |
| Lyrics text | 214..582 | 64..374 | 368 x 310 |
| Google Maps' own safe area | 127..673 | 52..398 | 546 x 346 |

The lyrics stay inside the **large** dials' area so that nobody has to shrink the dials. The text is centred on
x = 398 and not on 400, because the free area is not quite symmetrical and the widest line nearly touched the left
dial in our test film. Details and the reasoning: [docs/CLUSTER-WINDOW.md](docs/CLUSTER-WINDOW.md).

## How to do this without technical knowledge

You need the car above (or patience to check another firmware), a working
[mib-cluster-map](https://github.com/MacsInSpace/mib-cluster-map) install, SSH access to the head unit, a laptop and an
AI coding assistant that can run commands on that laptop.

1. Install mib-cluster-map and make sure Google Maps shows on the cluster. Switch on its music info
   (`CLUSTERMAP_MUSIC_INFO=1`), because this add-on extends that file.
2. Download this repository and open the folder with your assistant.
3. Give it this prompt:

   ```text
   Read AGENTS.md completely, then README.md and the docs folder.
   I have no programming skills. My car is: <make, model, firmware train>.
   Goal: remap my voice key and show lyrics in the cluster's map window.
   First only read from the car and tell me whether my firmware matches.
   Ask me before every single change to the car. Explain in simple words.
   Do not restart the head unit before we have tested the way back.
   Never upload firmware files anywhere.
   ```

4. Let it build the file from **your own** firmware. No ready-made file is offered here, because it would contain
   Volkswagen code. The steps are in [docs/BUILD.md](docs/BUILD.md).
5. Rehearse the way back first, then install: [docs/INSTALL.md](docs/INSTALL.md).

## What is in here

| Folder | Content |
|---|---|
| [AGENTS.md](AGENTS.md) | Complete briefing for an AI assistant: facts, traps, open points |
| `docs/` | Voice key, map window, build, install |
| `aid-java/` | The code that runs in the car, its build and tests |
| `einspielen/` | Script that swaps the file in the car, with backup and checksums, and the way back |
| `kartenbild/` | Shows a still test picture in the map window, writes only to RAM |
| `android/`, `gemeinsam/` | The phone app that supplies the lyrics, and shared code |
| `pruefskripte/` | Checks a jar against a firmware |

Folder names, comments and log messages are German. AGENTS.md has a glossary.

## Credits and license

- **[MacsInSpace/mib-cluster-map](https://github.com/MacsInSpace/mib-cluster-map)** and everyone credited there. The
  map on the cluster, the player and the yield file that makes borrowing the window possible are their work.
- **[adi961/mib2-android-auto-vc](https://github.com/adi961/mib2-android-auto-vc)** and
  [MacsInSpace's fork](https://github.com/MacsInSpace/mib2-android-auto-vc): the music jar this add-on extends (MIT).
- **[luka-dev/jxe2jar](https://github.com/luka-dev/jxe2jar)**: reads the unit's own classes.
- **[LRCLIB](https://lrclib.net)**: the lyrics. No lyrics files are stored in this repository. The demo video
  shows a few lines of a song on the display. Song and lyrics belong to their owners.
- **Open Sans** (Apache License 2.0, see `aid-java/werkzeug/schrift/`).

Free for everyone to use, change and share: GPL-3.0, like mib-cluster-map. See [LICENSE](LICENSE). Not affiliated with or endorsed by Volkswagen AG, Harman, Google
or Spotify. All trademarks belong to their owners.
