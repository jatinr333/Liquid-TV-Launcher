# Liquid TV Launcher UI sounds

The focus tick, confirm and back cues are PS5 menu recordings sourced from
Myinstants:

- `ps5_tick.wav` — "Ps5 Scroll" (`/en/instant/ps5-scroll-78882`)
- `ps5_select.wav` — "Ps5 Selection Button" (`/en/instant/ps5-selection-button-64765`)
- `ps5_back.wav` — "Ps5 Back Button" (`/en/instant/ps5-back-button-97156`)
- `ps5_start.mp3` — the startup cue played over the splash wordmark
  (user-supplied short excerpt of the PS5 system startup sound), played
  through `MediaPlayer` on `USAGE_MEDIA` and gated by the UI sounds toggle.

They are decoded to 44.1 kHz / 16-bit / mono PCM, trimmed, and peak-normalised
to about -3 dBFS so the three cues sit together. Playback uses Android's
`SoundPool` on `USAGE_MEDIA`, so the TV remote's media volume controls them and
the in-app **UI sounds** toggle can mute them.

The recordings are short excerpts of the PlayStation 5 system interface.
PlayStation and PS5 are trademarks of Sony Interactive Entertainment. These
files are included for personal, non-commercial use with this family launcher;
they are not licensed or endorsed by Sony. Replace them with your own or
CC0-licensed cues before redistributing commercially.
