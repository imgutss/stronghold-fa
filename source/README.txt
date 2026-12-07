Stronghold FA launcher extras — sources (1.0.0, versionCode 41)

The game's own code is left exactly as shipped: GameActivity.smali is byte-identical to the
original decompile, nothing is hooked into the game, and everything the localization needs
happens in the launcher.

src/org/stronghold/port/
  LauncherExtras.java   launcher cards: Persian pack, dubbing, online room, map view, crash notice
  Dubbing.java          full dubbing installer (file scan + SAF)
  DubbingActivity.java  themed overlay for the installer
  SpeechGuard.java      speech-folder normalization, session record, crash watchdog
  Wav.java              WAV reader/writer used by SpeechGuard (IMA/MS-ADPCM/G.711/PCM)
  FullMap.java          enlarged internal resolution = full map without rotating
  MapMode.java          pure arithmetic for FullMap (testable on the JVM)
  Theme.java, GameFiles.java, PersianPack.java   compile-time stubs only (NOT packaged)

tools/
  patch_smali.py        verifies GameActivity.smali is the untouched original (no hooks)
  zipdir.py             reads a remote ZIP through HTTP Range requests (speech originals)

test/org/stronghold/port/
  SpeechGuardTest.java  59 checks, ALL PASS (needs assets/voice_fa and the English fx/speech)
  MapModeTest.java      11 checks, ALL PASS
  DumpPcm.java          dumps decoded PCM for inspection

What the launcher does instead of touching the game:
  1. SpeechGuard.prepareAll — on every resume the speech folder is rebuilt into the layout of
     its English originals, in the background, under a lock shared with the dubbing
     installer. The voice card shows "هم‌سان می‌شوند… ٪" while it runs.
  2. SpeechGuard.check — after a game session the launch marker the game itself writes
     (filesDir/launch-<edition>.pending) plus ApplicationExitInfo tell the launcher whether
     the game ended badly and why (Java exception, native SIGSEGV, ANR, low memory). A Persian
     voice is switched back to English once, with a Persian notice the player can copy and send.
  3. The map-view card is hidden (FullMap.HOOKED = false); the build runs the game at the
     resolution the game itself picks.

Interface-layer limits (measured on libstronghold_sh.so, 0.3.1-eng121)
  * widths 800..1600, heights 600..1800, 4:3 modes only — the launcher therefore starts at
    map level 0 and lets the game choose.

How the speech guard works
  * Every file in fx/speech is rebuilt into the exact layout of its English original
    (same codec, rate, channels, block size, chunk order); unreadable files go to
    fx/speech_bad, and a file that cannot be converted goes back to the English original.
    Files are replaced atomically (temp file + rename), so the engine never reads half a file.
  * Two stamps per folder: one over all clips (a dubbing pack owns them) and one that ignores
    the ten clips the built-in Persian voice copies again at every start.
  * Each game session is recorded (filesDir/sg-session-<edition>, plus the launcher's
    launch-<edition>.pending marker); a Java failure is written to filesDir/sg-java-<edition>.
    On the next launcher resume the cause is read from that record, the engine's own journal
    (Stronghold/<userdata>/stronghold-crash.txt) and ApplicationExitInfo.

Signing key for all future builds (keep it!):
  /path/to/keystore.jks   alias: stronghold   store/key pass: YOUR_PASSWORD
Using the same key lets the next APK install over this one without uninstalling.
