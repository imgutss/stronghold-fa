#!/usr/bin/env python3
"""v6: leaves the game's own code exactly as it was.

    python3 patch_smali.py [/tmp/build/dec/smali/org/stronghold/port/GameActivity.smali]

The build that ran (v3) had no hooks in GameActivity at all; the hooks added in v4 and v5 are
what stopped it from starting. This script puts the untouched v3 file back and refuses to
continue if any of the newer calls is still there.
"""
import sys

PATH = sys.argv[1] if len(sys.argv) > 1 else '/tmp/build/dec/smali/org/stronghold/port/GameActivity.smali'
PRISTINE = '/home/user/stronghold-src/smali-v3/org/stronghold/port/GameActivity.smali'

text = open(PRISTINE, encoding='utf-8').read()

for call in ('SpeechGuard;->', 'FullMap;->', 'MapMode;->', 'Wav;->'):
    if call in text:
        raise SystemExit('the pristine GameActivity already calls %s — wrong base file' % call)

cur = ''
try:
    cur = open(PATH, encoding='utf-8').read()
except OSError:
    pass
if cur == text:
    print('GameActivity.smali: already pristine')
    sys.exit(0)

open(PATH, 'w', encoding='utf-8').write(text)
left = sum(cur.count(c) for c in ('SpeechGuard;->', 'FullMap;->'))
print('GameActivity.smali: restored the untouched v3 file (dropped %d hook call(s))' % left)
