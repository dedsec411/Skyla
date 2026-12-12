# Skyla — your phone's own AI assistant

Skyla is a full Android assistant + launcher. Say **"Skyla"** and she answers in her own voice, runs your phone, and turns your home screen into a glowing HUD.

- Offline wake word, offline speech recognition and an offline natural voice (no internet needed)
- Online mode: Google speech recognition + an AI brain (Gemini / Groq / any OpenAI-compatible API) for real conversation and multi-step commands
- Home screen launcher, app drawer, HUD-tinted icons, animated core orb, wallpaper for home + lock screen
- Floating HUD bubble when you call her inside other apps
- Quick Settings tile "Talk to Skyla"

Built and tuned for Samsung Galaxy A05s / A17 (Android 13–16). Runs on 64-bit and 32-bit Android phones (Android 8+).

## What's new in 1.3.1

- Skyla lock screen: her reactor screen (big clock, date, battery, the core) now covers your lock screen every time the phone wakes. Swipe up or tap UNLOCK, then your fingerprint, face or PIN opens the phone as usual. Unlocking with the fingerprint sensor straight away also works. Tap the core or say "Skyla" to talk from the lock screen, and tap the "new from…" line to unlock straight into your notifications. Samsung's own secure lock stays underneath, so the phone is exactly as safe as before. It stays out of the way during calls, and you can turn it off in Settings → Lock screen.

## What's new in 1.3

- Arc-reactor core and a new electric-blue and copper look across the home screen, Settings, the floating bubble, the icon, and the home and lock wallpapers.
- Layered orbits: the front ring holds your essentials (WhatsApp, Instagram, Chrome, Phone, Messages, Snapchat, Facebook). Games and banking apps sit on the next layer, then Social, Media and Tools. The next layers sit underneath as tilted plates with greyed icons. Tap a grey icon, or anywhere on a plate's front rim, to bring that layer forward. The dots under the orbit jump straight to any layer.
- Spin an orbit like a gear: drag around the core and it turns with your finger, keeps spinning after a flick, and clicks softly at each app, so a far app comes within reach of your thumb.
- Hold an app in the library or the orbit and pick "Move to <layer>" to change where it lives.
- Big themed clock, date, live weather and a battery figure that updates the moment it changes.
- The wake word is just "Skyla".
- Conversation mode: say "Skyla" and keep going. If you pause, she says "Yes?". After each answer she keeps listening for the next thing, until you say "thanks", "that's all" or "bye", stay quiet, or leave for another app. Background chatter that isn't meant for her ends the conversation quietly instead of triggering a random search.
- With the screen off, "Skyla" wakes the screen and her HUD shows over the lock screen. If a task needs the phone unlocked, she asks you to unlock it and then carries on. If you never unlocked, the screen goes back off when you're done.
- WhatsApp calls: "call Azan on WhatsApp" and "WhatsApp video call Azan" place a WhatsApp call, not a SIM call.
- Inside-app tasks (needs the AI brain and the accessibility permission): "message Ali on Instagram saying hi", "on Facebook, search for…", "open Spotify and play my liked songs". Skyla reads the screen and taps through the app step by step, and always asks you before she sends, posts or calls. She never works inside banking or payment apps and stops at any password field.

## What's new in 1.2 (tested on a Galaxy A05s, Android 15 / One UI 7)

- Bluetooth on/off now works on One UI 7: Skyla taps the right Quick Settings button, checks that it really switched, and falls back to the Bluetooth page if needed.
- Much better battery: the home screen stops animating when you can't see it, and runs at 30 fps when you can. With the screen off only the "Hey Skyla" listener runs.
- A new command cuts off an old reply, so replies never pile up.
- Follow-up questions ("For how long?", "Who should I call?", "What should I write down?") keep working all session.
- If the online AI is slow, busy or rate-limited, Skyla answers offline right away and tries the AI again a minute later.
- Waits longer when a sentence clearly isn't finished ("take a note, ..." / "remind me to ...").
- Fixes: "turn off silent mode", "open you to" (YouTube), "take a note by milk" (buy), "cold mom" (call), keyboard opens ready to type, good-night routine says which day your alarm is.
- Speaks sooner: the first part of a long reply starts while the rest is still being prepared.

## Testing it yourself over USB

The `SkylaLab` test kit runs about 270 typed and spoken checks on a USB-connected phone in safe mode (no real calls, texts or alarms) and saves logs, screenshots and battery numbers. Turn on USB debugging, plug the phone in, and double-click `Run tests.bat`.

## What's new in 1.1

- New offline speech engine (Kroko): no more lost first words, so "open the flashlight" and "set an alarm" are heard completely
- Listening ends when you stop talking, not on a fixed timer: she waits up to 8 s for you to start, then answers 0.75 s after you stop (both adjustable in Settings › Listening)
- Say it in one breath: "Hey Skyla open YouTube" works without pausing after her name
- Works with the screen off and on the lock screen. Voice-only things (time, calls, texts, flashlight, music, weather, reminders) happen with the screen staying dark. If something needs the screen, she lights it up and asks for your fingerprint, face or PIN, then finishes it
- Can be your phone's digital assistant: assist gesture, long-press Home, side key and lock screen
- New home screen: your favourite apps orbit Skyla's core. Tap the core to open the app library, hold the core to talk
- Faster: common replies are pre-rendered, actions happen before she speaks
- Activity log (Settings › Activity log) shows exactly what she heard, understood and did

---

## 1. Install the APK

1. Copy `Skyla-1.0.apk` to the phone (or download it there) and tap it.
2. If asked, allow **Install unknown apps** for My Files / Chrome.
3. Play Protect may say it doesn't recognise the app (it isn't from the Play Store). Tap **More details → Install anyway**.

## 2. Setup (the first screen)

Tap each card. Required ones: Microphone, Notifications, Battery: Unrestricted.

If Play Protect blocks the install ("can access sensitive information"), install from your PC over USB (Android Studio Run, or `adb install Skyla-1.1.apk`) with Auto Blocker turned off, or temporarily turn off Play Protect scanning.

**Skyla Control (Accessibility)** is her superpower: opening apps from anywhere, flipping Wi‑Fi / Bluetooth / data / hotspot, tapping buttons, scrolling, typing, reading the screen, screenshots, locking, auto‑sending WhatsApps.

Samsung blocks accessibility for apps installed from an APK, so do this first:

1. Settings → Apps → **Skyla** → **⋮** (top right) → **Allow restricted settings**
2. Settings → Accessibility → Installed apps → **Skyla Control** → On

Do the same if **Notification access** is greyed out.

Then:
- **Display over other apps** → On
- **Make Skyla your Home screen** → pick Skyla → Always
- **Make Skyla your digital assistant** → Digital assistant app → Skyla
- **Skyla wallpaper** → Apply
- Type your name and city, then tap **LAUNCH SKYLA**.

Samsung extra: Settings → Battery → Background usage limits → make sure Skyla is **not** in Sleeping / Deep sleeping apps.

## 3. Turn on the AI brain (optional, free)

Skyla Settings (gear icon) → **Online Brain** → **Gemini (free)** → **Get free key** → copy the key from Google AI Studio → paste it → **Test brain**.
Groq and OpenRouter work too. Gemini's free tier often hits its limit (it answers "too many requests"), which pauses the in-app tasks. A free Groq key (console.groq.com) gives much more room. Without a key she still runs the phone, does maths, weather and Wikipedia answers.

## 4. Talking to Skyla

Say **"Skyla"** and keep talking, no need to wait for the beep. She stays in the conversation until you say "thanks" or "that's all". Or hold the glowing core, tap the mic button, use the assist gesture, the Quick Settings tile, the Talk button in her notification, or tap the keyboard button to type.

On the home screen: **tap the core** to open the app library, **hold the core** to talk, **drag around the core** to spin the front orbit, **tap a grey icon or a lower plate** to switch layers, and **hold any app** to move it to another layer.

| You say | She does |
|---|---|
| open YouTube / launch Instagram | opens the app |
| call mom / call Ali Khan / dial 0300… | calls (understands ammi, abbu, bhai, baji…) |
| text Sara I'm on my way | reads it back, sends on "yes" |
| WhatsApp Bilal saying are you coming | opens the chat and taps Send |
| call Azan on WhatsApp / WhatsApp video call Azan | WhatsApp voice or video call |
| message Sara on Instagram saying hi / on Facebook, search for … | works inside the app, asks before sending |
| read my messages / read my notifications | reads them out |
| set an alarm for 7:30 am / wake me up in 20 minutes | sets it silently |
| set a timer for 5 minutes | starts a timer |
| remind me to call mom at 5 pm | reminder notification + she says it |
| take a note buy milk / read my notes | private notes |
| turn on the flashlight / Wi‑Fi off / Bluetooth on | toggles |
| mobile data on / airplane mode / hotspot / dark mode / power saving | toggles via Quick Settings |
| volume to 50 / mute / silent mode / vibrate | sound control |
| brightness 70 / dim the screen / auto brightness | display |
| do not disturb on / auto rotate off | system |
| pause / next song / play despacito / what song is this | music |
| what time is it / date / battery / storage / am I online | status |
| what's the weather / weather in Lahore | weather (online) |
| navigate to Faisal Mosque / nearest petrol pump | Google Maps |
| play shape of you on YouTube / search for … | YouTube / web |
| what is 25 times 4 / 15 percent of 200 | maths, offline |
| take a selfie / record a video | camera |
| go home / go back / recent apps / screenshot / lock the phone | navigation |
| click Send / scroll down / type hello / what's on my screen | hands-free screen control |
| good morning / good night / focus mode | routines |
| my name is … / tell me a joke / how are you | chat |
| stop / repeat that / stop listening / change your voice | control Skyla |

## 5. Voice and look

Settings → **Voice**: 8 voices (one built in, the rest download in seconds over Wi‑Fi), plus speed and pitch. Settings → **Wake word sensitivity** if she wakes too often or not enough.

For the full makeover, install Samsung's **Theme Park** (Galaxy Store) and set the quick panel and keyboard to electric blue `#3FA9FF` and copper `#C8553A`. Samsung doesn't let any app replace the lock screen itself, so Skyla sets her own lock wallpaper (Settings → Apply wallpaper) and shows her HUD over the lock screen whenever you call her.

## 6. Build it yourself (Android Studio)

1. Install a recent Android Studio (Narwhal 2025.1 or newer).
2. **File → Open** → choose this `Skyla` folder. Let Gradle sync (it downloads the libraries once).
3. Phone: Settings → About phone → Software information → tap **Build number** 7 times → Developer options → **USB debugging** On.
4. Plug the phone in, pick it at the top, press **Run ▶**.

All models and native libraries are already inside the project, so it builds without any extra downloads. The signing key `app/skyla-release.jks` (password `skyla2026`) is included, so APKs you build install as updates over the one you already have. **Build → Generate APKs** makes a new APK.

### Where things live

```
app/src/main/java/com/skyla/assistant/
  ears/      wake word, voice activity detection, offline speech recognition (sherpa-onnx), Google speech
  assist/    digital assistant integration (assist gesture, lock screen)
  voice/     offline neural voice (Piper via sherpa-onnx), voice downloads
  brain/     command parser, numbers/time parsing, calculator, AI brain, personality
  actions/   everything Skyla can do on the phone, contacts, apps, reminders, weather
  access/    accessibility control + notification reader
  service/   always-on listening service, Quick Settings tile, boot receiver
  overlay/   floating HUD over other apps
  ui/        home screen launcher, app drawer, setup, settings, wallpaper generator
app/src/main/assets/models/   wake word, speech and voice models
app/src/main/jniLibs/         sherpa-onnx native libraries (v1.12.21)
```

To change her personality lines edit `brain/Persona.kt`. To add commands, add a pattern in `brain/CommandParser.kt` and the action in `actions/Actions.kt`. The AI brain's instructions are in `brain/OnlineBrain.kt`.

## 7. Good to know

- Something not working? Open Settings › Activity log, tap Copy log and send it over. It shows what she heard and what she did.
- The green microphone dot stays on while the wake word is active. That's Android showing the mic is in use, and it's expected.
- Offline speech recognition understands English. Names and accents are recognised much better online (Auto mode switches to Google when connected).
- Android still asks for one tap for a few things no app may do silently: installing apps, payment screens, and toggles when Skyla Control is off.
- Wake word listening uses some battery. "Stop listening" pauses it, and you can still tap the core.

## Credits

Offline speech: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0) with Piper voices, a k2 zipformer wake-word model, the Kroko ASR community model by Banafo (CC-BY-SA) and Silero VAD (MIT). Fonts: Orbitron and Rajdhani (SIL Open Font License). Weather: Open-Meteo. Knowledge: Wikipedia, DuckDuckGo.
