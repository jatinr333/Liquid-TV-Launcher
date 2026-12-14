# 🚀 Liquid TV Launcher — launch kit

Ready-to-paste copy for every platform. **Customise the first line per community**, post at a human pace (not all at once), and always disclose that you built it.

**Canonical links**

- Repo: <https://github.com/jatinr333/Liquid-TV-Launcher>
- Download: <https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest/download/liquid-tv.apk>
- Release: <https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest>
- Hero image: <https://raw.githubusercontent.com/jatinr333/Liquid-TV-Launcher/main/docs/media/hero.png>
- Social card: <https://raw.githubusercontent.com/jatinr333/Liquid-TV-Launcher/main/docs/media/social-preview.png>
- Square / story images: `docs/media/launch-square.png`, `docs/media/launch-story.png`

**Facts to keep accurate**

- Free, open source (MIT for code; PS5 sound excerpts are personal-use only).
- Package `com.xfire.tvhome`; **v1.9.1 (50)**; minSdk 26, targetSdk 30.
- ~500 KB APK, plain Java, no Gradle, no AndroidX, no Play Services, no root, no ads, no telemetry.
- Built and tested on a Xiaomi QLED TV FX Pro 43" Fire TV Edition (Fire OS 8 / Android 11, 32-bit); Fire OS 8 Home takeover uses an AccessibilityService + ADB-granted `WRITE_SECURE_SETTINGS`.
- Home-screen features: frosted glass dock (PS5 or macOS style), 4 expandable rows × 7 apps, family + online wallpapers, Spotify now-playing card with hold-OK song search and 30-second previews, 1×/2×/3× remote button mapper, HDMI/input panel, debloat scripts.
- Honest caveats: Spotify control mirrors the installed Spotify app; previews are 30 seconds; some Fire TV-only shortcuts may no-op on other Android TV brands.

---

## 🧵 One-liners

**Short (bio / Discord topic)**
> Frosted-glass Fire TV launcher. Your photos, Spotify, a 1×/2×/3× remote mapper — 500 KB, open source, no root.

**Medium (X / Mastodon / Threads)**
> Amazon's Fire TV home screen is a billboard. I replaced it with Liquid TV Launcher: frosted glass, family/online wallpapers, Spotify controls, 4-row dock, and a 1×/2×/3× remote button mapper. 500 KB of plain Java. No root, no Play Services, MIT. Free download 👇

**Long (press / directory listing)**
> Liquid TV Launcher is an open-source, ad-free home screen for Fire TV and Android TV. It replaces Amazon's content-first interface with a frosted-glass UI over family photos or curated online wallpapers, adds a built-in Spotify now-playing card with remote media controls and 30-second song previews, and lets you assign independent single/double/triple-tap actions to almost every remote button. It is a ~500 KB plain-Java APK with no Gradle, Play Services, root or telemetry, and includes a reversible ADB debloat toolkit for Fire OS.

---

## 👽 Reddit

> Check each subreddit's self-promotion rules first. Many require account age/karma, flairs, or a 9:1 participation ratio. Post **one** main thread, then answer questions — don't blast the same text into six subs on day one. Space posts out over a week and tweak the opening line each time.

### r/FireTV

**Title:** I got tired of Amazon's ad-filled Fire TV home screen, so I built a frosted-glass replacement (free, open source, no root)

**Body:**

```
Hey everyone — long-time Fire TV user, first-time launcher builder.

Amazon's home screen is basically a billboard: autoplay ads, rows I never asked for, recommendations for things I don't own. I wanted something calm that looks like a flagship OS, so I built **Liquid TV Launcher** from scratch in plain Java. It's free, open source (MIT), and has no ads, telemetry or Play Services.

What it does on my Xiaomi FX Pro 43 (Fire OS 8):

• Frosted-glass dock — PS5 strip style or a macOS dock with proximity magnification. 4 expandable rows × 7 apps, long-press OK to pin/reorder, borderless icons.
• Wallpapers — my family photos from /sdcard/Pictures/LiquidTV, or online 16:9 wallpapers (Wallhaven, Picsum fallback), crossfaded with Ken Burns and 3-ahead prefetch.
• Spotify card — shows what's playing in the Spotify app, OK = play/pause, ◀ ▶ = previous/next, hold OK = search any song and play a 30-second preview right in the launcher.
• Remote button mapper — independent 1×/2×/3× actions for Home, All Apps, Menu, Back, D-pad, OK, Guide/TV, Settings, TV Input and media keys. Only mapped keys are intercepted.
• HDMI input panel, quick Wi-Fi/Bluetooth toggles, ambient clock mode, PS5 UI sounds (optional).

It's ~500 KB, no root, no Gradle, no AndroidX. Install is ADB-only (sideload + grant two permissions + enable the accessibility service for the Home hijack).

Download / source / screenshots:
https://github.com/jatinr333/Liquid-TV-Launcher

Full disclosure: I built it for my own TV and I'm sharing it because this community has saved me so much time over the years. Happy to answer anything about Fire OS 8 Home hijacking or the accessibility-service quirks. If you try it, tell me what breaks — I'll fix it.
```

**First comment (post immediately):**

```
Install TL;DR:

curl -LO https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest/download/liquid-tv.apk
adb connect <TV-IP>:5555
adb install -r liquid-tv.apk
adb shell pm grant com.xfire.tvhome android.permission.WRITE_SECURE_SETTINGS
adb shell pm grant com.xfire.tvhome android.permission.READ_EXTERNAL_STORAGE

Then enable Settings → Accessibility → Liquid TV Launcher, press Home. The repo has a PowerShell script that does the whole install if you're on Windows. Holding Home still gets you back to Amazon's launcher.
```

### r/AndroidTV

**Title:** I built an open-source frosted-glass Android TV launcher with a Spotify card and a 1×/2×/3× remote mapper

**Body:**

```
I wanted a TV home screen that feels like a modern OS instead of a content billboard, so I built **Liquid TV Launcher** — free, MIT, ~500 KB, plain Java, no Play Services or root.

• Frosted-glass dock, two styles: PS5 strip or macOS dock with magnification (4 expandable rows × 7 apps)
• Family photos + online wallpapers, crossfade + Ken Burns, prefetch
• Spotify now-playing card: media-key controls, hold OK to search songs and preview 30 s in-app, hold OK on a result to open it in Spotify
• Per-button 1×/2×/3× mapper (Home, All Apps, Menu, Back, D-pad, OK, Guide/TV, Settings, TV Input, media)
• HDMI/input panel, quick toggles, ambient clock, selectable particles

It was built and tested on a Fire TV Edition set (Fire OS 8 / Android 11), but it's a normal leanback APK and should install on Android TV 8+. The Home takeover on Fire OS uses the accessibility service; on other boxes you may prefer it as a normal launcher.

Source + APK + install notes: https://github.com/jatinr333/Liquid-TV-Launcher

Disclosure: my project. Feedback and PRs welcome — especially from Nvidia Shield / Chromecast / Sony owners, since I can only test on one TV.
```

### r/AndroidTVApps

**Title:** Liquid TV Launcher — frosted-glass TV home screen with Spotify controls and a 1×/2×/3× remote mapper (free, open source)

**Body:**

```
A TV launcher I built for my own Fire TV, now open source (MIT):

• Frosted glass dock + clock/pills, PS5 or macOS style
• Family photos or online wallpapers with smooth crossfades
• Spotify card + remote media controls + hold-OK song search with 30 s previews
• 1×/2×/3× remote button mapper with "launch any app" actions
• ~500 KB, no root, no Play Services, no ads or telemetry

APK + source: https://github.com/jatinr333/Liquid-TV-Launcher

Happy to answer questions or take feature requests. It requires ADB once for installation and permissions.
```

### r/sideloaded

**Title:** Sideloaded a custom frosted-glass launcher onto my Fire TV — 500 KB, no root, source included

**Body:**

```
If you like tinkering with Fire TV, this might be fun: I built **Liquid TV Launcher**, an open-source (MIT) replacement home screen in plain Java.

Why it's nice for sideloaders: no Gradle/AndroidX bloat, ~500 KB APK, no Play Services, no ads, and you can remap every remote button with 1×/2×/3× taps (including "launch app X"). It also has a Spotify card and family/online wallpapers.

The only fiddly part is the Home takeover on Fire OS 8 — it uses an accessibility service plus two ADB grants. The repo has copy-paste commands and a PowerShell installer.

APK: https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest
Source: https://github.com/jatinr333/Liquid-TV-Launcher

Disclosure: I made it. Ask me anything about the sideload/permissions flow.
```

### r/opensource

**Title:** I open-sourced a 500 KB Fire TV launcher written in plain Java (no Gradle, no AndroidX)

**Body:**

```
Sharing a project that might be interesting as a no-dependency Android app example: **Liquid TV Launcher**, an MIT-licensed Fire TV / Android TV home screen.

Technical bits:
• Plain Java + Android framework only — aapt2 + javac + d8 + zipalign + apksigner, no Gradle or AndroidX
• Custom views for the aurora backdrop, frosted-glass drawable (pre-blurred wallpaper + tint/sheen/edge), focus rim, dock magnification
• AccessibilityService for Home-key filtering and the 1×/2×/3× button mapper
• NotificationListenerService for Spotify now-playing metadata
• Online wallpapers via HttpURLConnection + JSON, disk cache, prefetch
• Reversible ADB scripts for Fire OS debloat included

Source: https://github.com/jatinr333/Liquid-TV-Launcher

I'm happy to answer architecture questions or review contributions. MIT licensed; PS5 sound assets are personal-use only and noted separately.
```

### r/software (or r/coolgithubprojects) — shorter

**Title:** Liquid TV Launcher — a frosted-glass, ad-free Fire TV launcher in 500 KB of Java

**Body:**

```
Amazon's Fire TV home screen is ad-heavy, so I built a replacement: frosted-glass dock, family/online wallpapers, Spotify controls, 4-row app dock and a 1×/2×/3× remote mapper. ~500 KB, no root, no Play Services, MIT licensed.

https://github.com/jatinr333/Liquid-TV-Launcher

Feedback welcome. Built and tested on Fire OS 8; the repo includes the ADB setup steps.
```

### r/cordcutters — angle: no ads, no upsells

**Title:** Built an ad-free Fire TV home screen because I was tired of Prime upsells on my own TV

**Body:**

```
Every time I turned on my TV, Amazon used the home screen to sell me something. I replaced it with **Liquid TV Launcher**: my family photos (or online wallpapers), a glass dock, and only the apps I chose. No recommendations, no autoplay promos, no telemetry.

It's open source and free: https://github.com/jatinr333/Liquid-TV-Launcher

It still launches Prime/Netflix/whatever normally — it just doesn't advertise at you. Disclosure: I built it; happy to answer setup questions.
```

---

## 🐦 X / Twitter

**Single post**

> Amazon's Fire TV home screen is a billboard.
>
> I replaced it with Liquid TV Launcher:
> 🧊 frosted glass dock
> 🖼️ family + online wallpapers
> 🎵 Spotify controls + song search
> 🎮 1×/2×/3× remote mapper
> 📦 500 KB of Java, no root, MIT
>
> Free: https://github.com/jatinr333/Liquid-TV-Launcher

**Thread**

1/ Amazon's Fire TV home screen is a billboard. So I built my own.

Liquid TV Launcher — a frosted-glass home screen for Fire TV & Android TV. 500 KB of plain Java. No root, no Play Services, no ads, MIT.

https://github.com/jatinr333/Liquid-TV-Launcher

2/ The dock is real frosted glass: the wallpaper is downscaled and blurred once per photo, then drawn behind an accent tint, top sheen and hairline edge. No RenderEffect required — it runs on API 30 Fire OS.

3/ Two dock styles: a PS5-style strip or a macOS dock with proximity magnification. Four expandable rows × seven apps. Long-press OK to pin, reorder, or open app info.

4/ Wallpapers: your family photos from the TV, or curated 16:9 online wallpapers (Wallhaven + Picsum fallback). Three are prefetched at a time so the crossfade + Ken Burns never waits on the network.

5/ Spotify lives on the home screen. It reads the now-playing notification, maps OK/◀/▶ to real media keys, and hold-OK opens keyless song search with 30-second in-launcher previews. Hold OK on a result to open it in Spotify.

6/ The remote mapper is my favourite part: give any button independent 1×/2×/3× actions. Home, All Apps, Menu, Back, D-pad, OK, Guide/TV, Settings, TV Input, media keys — including "launch any app". Only mapped keys are intercepted.

7/ It's ~500 KB because there's no Gradle, no AndroidX, no libraries — just aapt2 + javac + d8 + apksigner. Install over ADB, enable the accessibility service, done. Holding Home still escapes to Amazon's launcher.

Download / source / install guide: https://github.com/jatinr333/Liquid-TV-Launcher

If it makes your TV feel yours again, a ⭐ helps other Fire TV owners find it.

**Alt text for the image:** "Liquid TV Launcher hero: glass dock with seven colourful app tiles, frosted clock and Spotify card over a blue-violet aurora wallpaper."

**Hashtags:** `#FireTV #AndroidTV #OpenSource #Spotify #Java #IndieDev` (use 2–3 max)

---

## 🟠 Hacker News — Show HN

**Title:** Show HN: Liquid TV Launcher – a frosted-glass Fire TV launcher in 500 KB of Java

**URL:** https://github.com/jatinr333/Liquid-TV-Launcher

**Text (optional, if submitting as text post):**

```
I built this for my own Fire TV because the stock home screen is ad-first and I wanted something calmer.

It's an Android launcher in plain Java with no Gradle/AndroidX/third-party libraries: custom views render the aurora backdrop, frosted-glass panels (wallpaper pre-blur + tint + sheen), dock magnification and focus motion. Extension points: an AccessibilityService filters Home/remote keys for the 1x/2x/3x button mapper, a NotificationListenerService reads Spotify's now-playing metadata, and plain HttpURLConnection fetches Wallhaven/Picsum wallpapers with a small disk cache and prefetch.

The constraints were fun: Fire OS 8 / Android 11, 32-bit, 2 GB RAM, API 30 (so no RenderEffect), and Home takeover ignores set-home-activity. The launcher uses its accessibility service plus a WRITE_SECURE_SETTINGS grant to re-arm itself after reboots/updates.

It's MIT, ~500 KB, no root/no Play Services. I'd especially appreciate feedback on the accessibility/Home approach and the no-Gradle build setup. Happy to answer anything.
```

**First comment (technical details to add right after posting):**

```
A few implementation notes people usually ask about:

- Frosted glass: each wallpaper is downscaled and box-blurred twice on a worker thread; GlassDrawable draws that bitmap with a tint, a top sheen and a hairline edge. No RenderEffect (API 30).
- Motion: spring/decelerate interpolators only, no abrupt jumps; dock magnification uses a cosine bell so neighbouring tiles shift smoothly.
- Button mapper: AccessibilityService.onKeyEvent filters only mapped keys. Multi-tap uses a 420 ms window; Home has a zero-delay legacy path when 1× is mapped to Home. Unmapped keys return false and pass through.
- Spotify: NotificationListenerService gives title/artist/art; playback buttons dispatch AudioManager media keys. Search uses the iTunes Search API (no key) for 30 s previews.
- Build: aapt2 compile/link, javac, d8, zipalign (Python fallback on Termux), apksigner. CI builds both APKs on push and publishes releases on v* tags.

Repo: https://github.com/jatinr333/Liquid-TV-Launcher
```

---

## 🐱 Product Hunt

**Name:** Liquid TV Launcher

**Tagline (≤60 chars):** A frosted-glass home screen for Fire TV

**Description (≤260 chars):**
> Replace Amazon's ad-filled Fire TV home screen with frosted glass, family/online wallpapers, Spotify controls, a 4-row dock and a 1×/2×/3× remote mapper. 500 KB of Java. No root, no Play Services, MIT.

**Topics:** Android, Open Source, TV, Productivity, Design Tools

**Maker's first comment:**

```
Hi Product Hunt 👋

I built Liquid TV Launcher for my own Fire TV because the stock home screen felt like a store shelf. I wanted something quiet and beautiful that still launched all my apps.

What's inside:
• Liquid Glass dock in two styles (PS5 strip / macOS magnification), 4 expandable rows of 7 apps
• Family photos or curated online wallpapers, smooth crossfades and Ken Burns
• Spotify card: now-playing, remote media keys, hold-OK song search with 30 s previews
• 1×/2×/3× remote button mapper, including "launch any app"
• HDMI input panel, quick toggles, ambient clock, selectable particles
• ~500 KB, no Gradle/AndroidX/Play Services, MIT licensed

It's a garage project, not a company. If you have a Fire TV or Android TV, I'd love your feedback — especially on install friction. The repo has copy-paste ADB commands and a Windows installer script.

Thanks for looking! ⭐ https://github.com/jatinr333/Liquid-TV-Launcher
```

---

## 🐘 Mastodon

> Amazon's Fire TV home screen is a billboard. I replaced it with **Liquid TV Launcher**: frosted glass, family/online wallpapers, Spotify controls, 4-row dock, and a 1×/2×/3× remote mapper. 500 KB of plain Java, no root, no Play Services, MIT.
>
> https://github.com/jatinr333/Liquid-TV-Launcher
>
> #FireTV #AndroidTV #OpenSource #Java #IndieDev

**Alt text:** "Liquid TV Launcher hero image with a frosted glass dock, Spotify card and aurora wallpaper."

---

## 🦊 Lemmy

**Title:** Liquid TV Launcher — open-source frosted-glass replacement for the Fire TV home screen

**Body:**

```
I built an ad-free Fire TV / Android TV launcher in plain Java and open-sourced it (MIT).

Highlights: frosted-glass dock (PS5 or macOS style), 4 expandable rows of 7 apps, family photos + online wallpapers, Spotify now-playing card with search/30 s previews, and a 1×/2×/3× remote button mapper.

~500 KB, no root, no Play Services, no telemetry. Built/tested on Fire OS 8; install is ADB + accessibility service.

Source and APK: https://github.com/jatinr333/Liquid-TV-Launcher

Feedback welcome — especially if you run it on a non-Amazon Android TV box.
```

---

## 💼 LinkedIn

> I finally got tired of my TV advertising at me.
>
> Amazon's Fire TV home screen is designed to sell content — autoplay promos, rows of recommendations, sponsored tiles. So as a side project I built **Liquid TV Launcher**, an open-source replacement home screen for Fire TV and Android TV.
>
> It's a ~500 KB Android app written in plain Java — no Gradle, no AndroidX, no Play Services, no root. It renders a frosted-glass dock and clock over your family photos or online wallpapers, adds a Spotify now-playing card with remote controls and 30-second song previews, and includes a 1×/2×/3× remote button mapper so every button can do something useful.
>
> The most interesting engineering constraints: Fire OS 8 / Android 11, 32-bit, 2 GB RAM, API 30 (no RenderEffect), and an OS that ignores set-home-activity. The launcher self-heals its Home redirect using an AccessibilityService and a one-time ADB grant.
>
> It's MIT licensed and free: https://github.com/jatinr333/Liquid-TV-Launcher
>
> I'd love feedback from anyone who has shipped Android TV or accessibility-service apps. #AndroidTV #FireTV #OpenSource #Java #SideProject

---

## 💬 Discord / Telegram / WhatsApp / Signal

**Short:**

```
Made a thing: **Liquid TV Launcher** — a frosted-glass Fire TV home screen with family/online wallpapers, Spotify controls and a 1×/2×/3× remote mapper. 500 KB, open source, no root.

https://github.com/jatinr333/Liquid-TV-Launcher

Works on Fire OS 8 / Android TV. Would love feedback if you try it 👀
```

**Even shorter (status / group chat):**

```
Replaced my Fire TV's ad-filled home screen with a 500 KB open-source launcher I built. Frosted glass, Spotify card, remappable remote. Free: https://github.com/jatinr333/Liquid-TV-Launcher
```

---

## 📘 Facebook groups (Fire TV / Android TV / cord-cutting)

> Post as yourself, not a page, and ask a question at the end. Groups hate link-drops; lead with the story and a photo.

```
I got tired of Amazon using my TV's home screen as a storefront, so I built a replacement launcher for Fire TV. It's called Liquid TV Launcher — free and open source.

It shows my family photos (or online wallpapers) behind a frosted-glass dock, has a Spotify card so I can see/control what's playing, and lets me remap the remote buttons with single/double/triple taps. It's only ~500 KB, no root and no Play Services.

I'm not selling anything — I just wanted a calmer TV and thought this group might appreciate it. Install needs ADB once (the repo has the commands and a Windows script).

https://github.com/jatinr333/Liquid-TV-Launcher

Has anyone else replaced their Fire TV launcher? What did you use?
```

---

## 📸 Instagram / Threads / TikTok captions

**Instagram / Threads:**

> My TV was advertising at me, so I built my own home screen. 🧊
>
> Liquid TV Launcher: frosted glass, family photos + online wallpapers, Spotify controls, 4-row dock, and a 1×/2×/3× remote mapper. 500 KB of Java. No root. Free + open source.
>
> Link in bio → github.com/jatinr333/Liquid-TV-Launcher
>
> #FireTV #AndroidTV #OpenSource #HomeScreen #Setup #TechDIY #Java

**TikTok / Reels:**

> POV: your Fire TV stops selling you things.
>
> I replaced Amazon's home screen with a frosted-glass launcher I built — family photos, Spotify on the home screen, and every remote button remappable with 1×/2×/3× taps.
>
> 500 KB. No root. Free + open source. Search "Liquid TV Launcher" on GitHub.

---

## 🎥 30-second demo script (Reels / Shorts / TikTok / X video)

| Time | Shot | On-screen text |
|---|---|---|
| 0–3 s | Stock Fire TV home with a promo tile | "My TV was a billboard." |
| 3–6 s | Cut to Liquid TV home, glass dock | "So I built my own home screen." |
| 6–10 s | D-pad across dock, focus pill glides | "Frosted glass dock. 4 rows of apps." |
| 10–14 s | Down expands a row; hold OK opens context menu, pin | "Expand. Pin. Reorder." |
| 14–18 s | Spotify card, press OK/◀ ▶ | "Spotify lives on the home screen." |
| 18–22 s | Hold OK → keyboard → search → result plays with art | "Hold OK. Search any song. Preview it." |
| 22–26 s | Settings → Remote button mapper, show 1×/2×/3× | "Every button. Three actions." |
| 26–30 s | Hero card + repo URL | "Liquid TV Launcher — 500 KB, MIT, no root." |

**Voiceover:** "Amazon's Fire TV home screen is an ad. So I built Liquid TV Launcher: frosted glass, my photos, Spotify controls, and a remote mapper that gives every button three actions. It's five hundred kilobytes of plain Java, open source, no root. Link in the description."

**YouTube description:**

```
Liquid TV Launcher is a free, open-source, ad-free home screen for Fire TV and Android TV. Frosted-glass dock (PS5 or macOS style), family photos + online wallpapers, Spotify now-playing card with 30-second song previews, 4 expandable rows of 7 apps, and a 1×/2×/3× remote button mapper.

Download: https://github.com/jatinr333/Liquid-TV-Launcher/releases/latest
Source + install guide: https://github.com/jatinr333/Liquid-TV-Launcher

Requires ADB for installation and two permission grants; Fire OS 8 Home takeover uses the launcher's accessibility service. Built/tested on a Xiaomi FX Pro 43 Fire TV Edition. Not affiliated with Amazon, Google, Spotify or Sony. Music previews via the iTunes Search API; wallpapers via Wallhaven/Picsum. Code MIT; PS5 sound excerpts personal-use only.
```

---

## 📝 Dev.to / Hashnode / Medium article

**Title:** I replaced my Fire TV's ad-filled home screen with 500 KB of Java

**Tags:** android, java, opensource, tv

**Body:**

```
Every time I turned on my TV, Amazon tried to sell me something. The home screen wasn't mine — it was a rotating storefront. So I built Liquid TV Launcher: a calm, frosted-glass home screen for Fire TV and Android TV, in plain Java, with no Gradle and no third-party libraries.

## The constraints

The target device is a Xiaomi QLED TV FX Pro 43" Fire TV Edition: Fire OS 8, Android 11, 32-bit, 2 GB RAM, API 30. That rules out RenderEffect, most modern AndroidX assumptions, and anything that needs Play Services. Also, Fire OS ignores set-home-activity, so a normal launcher can't simply claim Home.

## What it does

- **Frosted glass everywhere.** Each wallpaper is downscaled and box-blurred twice on a worker thread. GlassDrawable paints that bitmap with a tint, a top sheen and a hairline edge. No blur effect API needed.
- **Two docks.** A PS5-style strip and a macOS dock with a cosine-bell magnification curve. Four expandable rows of seven apps, long-press for pin/reorder/app info.
- **Wallpapers.** Family photos from the TV, or online 16:9 wallpapers from Wallhaven with Picsum as a no-key fallback. Three are prefetched into the cache so the crossfade and Ken Burns never wait on the network.
- **Spotify on the home screen.** A NotificationListenerService reads Spotify's now-playing metadata; AudioManager dispatches real media keys. Hold OK opens a keyless song search (iTunes Search API) and plays 30-second previews in-app.
- **Remote button mapper.** An AccessibilityService filters only the keys you map, with independent 1×/2×/3× actions and a 420 ms tap window. Unmapped keys pass straight through.
- **Home takeover.** The launcher's accessibility service brings it forward after Home; a one-time ADB grant of WRITE_SECURE_SETTINGS lets it re-arm after reboots and updates. Holding Home still escapes to Amazon's launcher.

## The build

No Gradle: aapt2 compile/link, javac, d8, zipalign (a Python fallback for Termux/aarch64) and apksigner. CI rebuilds both APKs on every push and publishes a release with the APK when a v* tag is pushed. The whole launcher is ~500 KB.

## Try it

It's MIT licensed and free. The repo has copy-paste ADB commands, a Windows installer, and the reversible debloat scripts I used to prepare the TV:
https://github.com/jatinr333/Liquid-TV-Launcher

If you've fought Fire OS's Home handling or built no-dependency Android UI, I'd love to compare notes.
```

---

## ✅ Launch checklist

- [ ] Post the GitHub Discussion announcement (already seeded in **Announcements**).
- [ ] Upload `docs/media/social-preview.png` in **Repo Settings → Social preview**.
- [ ] Add the repo link to your GitHub bio/pinned repos.
- [ ] Post the **Show HN** on a weekday morning US time; stay online for 2–3 hours to answer comments.
- [ ] Post **r/FireTV** first, then space r/AndroidTV / r/sideloaded / r/opensource over the following days.
- [ ] Publish the X thread with the hero image; quote-tweet it 24 h later with a feature close-up.
- [ ] Schedule the 30-second demo for TikTok/Reels/Shorts; pin a comment with the repo link.
- [ ] Submit to Product Hunt (schedule 12:01 AM PT); ask 5–10 friends for honest feedback, not upvotes.
- [ ] Reply to **every** comment for the first 48 hours — launch posts live or die on replies.
- [ ] Track `github.com/jatinr333/Liquid-TV-Launcher` referrers in **Insights → Traffic**; double down on the channel that converts.
- [ ] After a week, post a "what I learned / v1.9.2" follow-up with fixes from feedback.

**Golden rules:** disclose you're the maker, don't crosspost identical copy, don't buy upvotes, don't argue with criticism, and turn every bug report into a visible fix. That's what makes a launch compound.
