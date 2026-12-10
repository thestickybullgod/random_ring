# Random Ring v1.0.0 - Stable Release & Feedback Thread

Hey everyone! 👋

**Random Ring v1.0.0 is now available.** This is the first stable release of an Android app that does something pretty simple but powerful: **after every call, it cuts a random clip from one of your songs and sets that as your ringtone, so the next call plays a different part.**

## What's new in v1.0.0

- ✅ Fully tested on Moto G 5G 2024 (Android 15)
- ✅ Support for MP3, M4A/AAC, FLAC, OGG, Opus, WAV
- ✅ Dual SIM / eSIM support (SIM 1, SIM 2, or both)
- ✅ Flexible shuffle triggers: after every call, missed calls only, every Nth ring, or on a timer
- ✅ Configurable clip length (10–60 seconds, with auto-shorten for short songs)
- ✅ No internet permission, no tracking, no ads—fully open source (GPL-3.0)

## Get it

- **GitHub Release:** [Download APK from v1.0.0 release](https://github.com/thestickybullgod/random-ring/releases/tag/v1.0.0)
- **Website:** https://planetarchives.org/random-ring/
- **F-Droid:** Coming soon

## Key features

**Pick your song(s)**
- One song or a whole list (up to 100)
- Pull from your phone, cloud apps (OneDrive, Drive, Dropbox), or anywhere

**Shuffle control**
- After every incoming ring (default)
- After every call (answered + outgoing)
- After missed calls only
- Every Nth ring (2, 3, 5, 10)
- Or on a timer (15 min to 24 h)

**Dual SIM**
- Set SIM 1, SIM 2, or both independently
- Separate song lists per line
- Calls only shuffle their own line

**Audio quality**
- MP3: frame-perfect copying, no re-encoding
- M4A/AAC: re-muxed to new `.m4a` files
- Others (FLAC, OGG, Opus, WAV): decoded and re-encoded to AAC (192 kbps)

**Privacy & freedom**
- No internet permission
- No ads, tracking, or accounts
- Free software under GPL-3.0-or-later
- Open source: build it yourself

## Known quirks

- **Battery savers** (Xiaomi, Huawei, Oppo, OnePlus, Vivo) may block the call broadcast; turn on the timer as backup
- **Samsung** caches ringtones; we write each clip as a new entry to work around it
- **"Ring gradually"** (Vibration & haptics) keeps the ring silent for ~6 seconds—turn it off to hear your clips from the start
- **Cloud songs** are copied on every shuffle; download to your phone for reliability
- **Motorola SIM 2** tries the ringtone twice (ringer, then a fallback player ~0.5s later); both play

## Test it & give feedback

This is v1.0.0, so there's definitely room to improve:

- ❓ **Does it work on your phone?** Different manufacturers and battery savers can behave differently
- 🐛 **Found a bug?** Tell us here or open an issue
- 💡 **Have an idea?** We'd love to hear it
- ⭐ **Enjoying it?** A star on the repo means the world

Just reply in this thread or open an issue if you run into problems.

## What's coming

- Fade-in over the first 2 seconds (smoother transitions)
- Start clips at quiet moments or on a beat (less mid-word starts)
- Per-contact ringtones (call-specific sounds)

---

**Thanks for trying Random Ring!** Let us know how it goes.

Made by [Planet Archives](https://www.planetarchives.org/)
