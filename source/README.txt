Stronghold FA launcher extras — sources (v6, versionCode 40)

Why v6 exists: v4 and v5 were both reported to throw the player out as soon as «شروع» was
pressed, while the earlier build (v3) started fine and only closed after about two minutes of
play. v6 therefore puts the game's own code back exactly as v3 had it — GameActivity.smali is
byte-identical to the v3 file, nothing is hooked into the game at all — and moves everything
that has to happen into the launcher.

src/org/stronghold/port/
  LauncherExtras.java   launcher cards: Persian pack, online room, map view, crash notice
  Dubbing.java          full err0r.ir dubbing installer (file scan + SAF)
  DubbingActivity.java  themed overlay for the installer
  SpeechGuard.java      (v5) speech-folder gate, session record, crash watchdog
  Wav.java              (v5) WAV reader/writer used by SpeechGuard (IMA/MS-ADPCM/G.711/PCM)
  FullMap.java          (v5) enlarged internal resolution = full map without rotating
  MapMode.java          pure arithmetic for FullMap (testable on the JVM)
  Theme.java, GameFiles.java, PersianPack.java   compile-time stubs only (NOT packaged)

tools/
  patch_smali.py        v6: restores the untouched smali-v3/GameActivity.smali (no hooks)
  zipdir.py             reads a remote ZIP through HTTP Range requests (speech originals)

test/org/stronghold/port/
  SpeechGuardTest.java  59 checks, ALL PASS (needs assets/voice_fa and the English fx/speech)
  MapModeTest.java      11 checks, ALL PASS
  DumpPcm.java          dumps decoded PCM for inspection

What v6 does *not* change: nothing in the game. No hooks, no extra calls, no crash-monitor
environment variable, exactly the start-up path of the build that ran.

What v6 does in the launcher instead:
  1. SpeechGuard.prepareAll — on every resume the speech folder is rebuilt into the layout of
     its English originals, in the background, under a lock shared with the dubbing
     installer. The voice card shows "هم‌سان می‌شوند… ٪" while it runs; playing before it
     reaches 100 % is what could still crash the engine on a clip.
  2. SpeechGuard.check — after a game session the launch marker the game itself writes
     (filesDir/launch-<edition>.pending) plus ApplicationExitInfo tell the launcher whether
     the game ended badly and why (Java exception, native SIGSEGV, ANR, low memory). A
     Persian voice is switched back to English once, with a Persian notice the player can
     copy and send.
  3. The map-view card is hidden (FullMap.HOOKED = false); this build runs the game at the
     resolution the game itself picks.

What the engine accepts (measured on the shipped libstronghold_sh.so, 0.3.1-eng121)
  * the interface-layer allocation checks widths 800..1600 and heights 600..1800 and 4:3 modes
    only; 2400x1200 (the v4 default at map level 2) is outside all of them, which is the most
    likely reason v4 closed at once. Hence level 0 by default.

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
    (Stronghold/<userdata>/stronghold-crash.txt) and ApplicationExitInfo. A failed start with
    a Persian voice switches the voice back to English and tells the player once; a failed
    start with an enlarged map goes back to level 0.

Signing key for all future builds (keep it!):
  /path/to/keystore.jks   alias: stronghold   store/key pass: YOUR_PASSWORD
Using the same key lets the next APK install over this one without uninstalling.
