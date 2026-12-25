# Building the file for your car

There is no ready-made download. The finished jar contains one Volkswagen class with an added call, and firmware code
does not belong in public. You build it from **your own** unit's files. They stay on your computer.

## 1. Files you need

| File | Where from | Put it at |
|---|---|---|
| `lsd.jxe` | Your head unit, `/ifs/lsd.jxe` (about 55 MB), over SSH, read only | anywhere, only for step 2 |
| `base.jar` | Made from `lsd.jxe` in step 2 | `firmware/base.jar` |
| `VCAndroidAutoMusic.jar` | The mib-cluster-map release **installed in your car** (`thirdparty/mib2-android-auto-vc/`) | `aid-java/original/VCAndroidAutoMusic.jar` and `einspielen/jars/original.jar` |
| `NavActiveIgnore.jar` | Same release (`thirdparty/mib2-toolbox/`), only for the stage 1 tests | `firmware/NavActiveIgnore.jar` |

SHA-256 of the files we used:

```text
base.jar (P4174)                    34b60af07e17d52ba8810bc85ea5444c62806488a97c67da1f4b59ae39dcb7a6
VCAndroidAutoMusic.jar (v1.2.22)    8bf78cce4b59eee9ffae0f88393ca3e06127bf8f6efab7e5ade69d501513c69f
```

The build stops if these differ. A newer jxe2jar can produce a different `base.jar` from the same firmware. Then have
your assistant verify the classes before it changes the expected value.

## 2. Convert the firmware classes

With [luka-dev/jxe2jar](https://github.com/luka-dev/jxe2jar):

```sh
python3 src/jxe2jar.py lsd.jxe base.jar
```

## 3. Stage 1: voice key

Linux or WSL, with JDK 8, a newer JDK and the ASM library (`asm`, `asm-tree`):

```sh
cd aid-java
JAVA8=/path/to/jdk8 ASM=/path/asm.jar:/path/asm-tree.jar ./bauen.sh
JAVA8=/path/to/jdk8 ASM=/path/asm.jar:/path/asm-tree.jar ./pruefen.sh
```

This also builds "stage 2", an earlier variant that never ran in the car. Ignore it. Copy
`ergebnis/stufe1/VCAndroidAutoMusic.jar` to `einspielen/jars/stufe1.jar`.

Not repeated from exactly this public folder layout, only the input path was changed since our last build.

## 4. Stage 3: lyrics in the map window

Windows, JDK 17:

```powershell
powershell -ExecutionPolicy Bypass -File aid-java\bauen_stufe3.ps1 -Jdk "C:\path\to\jdk-17"
```

Stage 3 is stage 1 plus the new classes. Copy `aid-java/ergebnis/stufe3/VCAndroidAutoMusic.jar` to
`einspielen/jars/stufe3.jar`. With our input files the result is the file that is in our car:

```text
stage 1   8f087c5afc8d7e522c16fe5abc9b65e77b8a8b10de919b96ae6ac720cd7576a2
stage 3   b612df96a76113b247eba2d5b7629546096f1def482dc2e88d775567b3928b13
```

If your hashes differ, enter them in `einspielen/jar_wechseln.ps1` (`$Bekannt` and `$Soll`).

## 5. Test before the car

```powershell
powershell -ExecutionPolicy Bypass -File aid-java\stufe3_pruefen.ps1 -Jdk "C:\path\to\jdk-17"
python pruefskripte\refcheck.py aid-java\ergebnis\stufe3\VCAndroidAutoMusic.jar firmware\base.jar
```

The first command plays through 15 cases against an imitation of the car: normal use, pause, disconnect, crashes, hangs.
It needs a POSIX shell on Windows, for example the one that comes with Git. The second one looks for classes and methods
your firmware does not have. Both must be clean. The car's own Java, shell and player are not imitated.

## 6. The phone app

Windows, JDK 17, Android SDK with `platforms;android-35` and `build-tools;35.0.0`:

```powershell
powershell -ExecutionPolicy Bypass -File android\bauen.ps1 -Sdk "C:\path\to\android-sdk"
```

This was repeated from a fresh copy of this folder and works. The APK lands in `android/apk`. It is signed with a debug key that is created on the first build. Keep that key,
otherwise you have to uninstall the app before an update.
