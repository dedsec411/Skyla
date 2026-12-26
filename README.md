## What's new in 6.0.0 (build 27)

Ten features for everyday life in Pakistan, and a small install. All of it was tested on a simulated phone. None of it has run on a real one yet.

- "Skyla, kahan ho?": she answers, then rings on the alarm volume with the torch and vibration for 30 seconds, even on silent and with the phone locked. Say "Skyla" again or tap to stop.
- "Skyla, pehra do": put the phone down and it locks. If someone moves it or pulls the charger she beeps for 5 seconds, then sounds a siren for a minute and goes back on guard. Unlocking stops it. It needs a screen lock, and nothing can stop a thief from switching the phone off.
- Quiet phone at jamaat: goes to vibrate (or silent) at the times you set for your mosque and comes back by itself. Friday Zuhr stays quiet for an hour.
- Fraud guard: checks SMS and WhatsApp notifications on the phone and warns about code requests, prizes, fake BISP messages, blocked accounts, parcel fees and remote-control apps. It also warns if a code arrives while you are on a call. Messages are never sent or logged. On a set of 15 made-up scams written after the rules were finished it caught 14, and it wrongly flagged 2 of 35 made-up normal messages. Those two were then fixed. Real scams will differ, so some will be missed.
- Hands-free calls: she says who is calling, you say haan or nahi. It needs notification access and, for phone calls, permission to answer. Off, headphones only, or always.
- Study mode: "8 baje tak parhna hai" or "2 ghante parhna hai". Opening a blocked app brings up a scolding instead. You can choose the apps, take a break or stop early. It needs accessibility access. Calls and messages are never blocked.
- Ammi Report: your week on the phone as a school report card with ammi's remarks, a grade and a chart. Share the picture or her voice telling you off. It needs usage access, and nothing leaves the phone unless you share it.
- Party mode: sach ya himmat, team quiz, bait bazi and roast battle, all offline.
- Bills: a photo of a bill gives the amount and last date, which you check before saving. She reminds you two days before and on the day. "Bijli ka bill de diya" marks it paid. Only English print can be read, and the layouts were tried on made-up bills, not real photos.
- Small install: 77 MB instead of 370. The wake word, the quick Urdu ear and her Urdu voice are inside. The full Urdu ear, English ear, English voice and voice lock download later over Wi-Fi, resume after a break and are checked against a SHA-256 list. They come from this repository at a fixed commit, which is fine for testing. A real launch needs proper hosting.
- Build the small version with `./gradlew assembleRelease -PskylaSmall=true`.
- The report card's handwriting is Kalam by the Indian Type Foundry (OFL).
- Fraud guard, hands-free calls, the jamaat silence and the weekly report are off until you turn them on.

## What's new in 5.0.0 (build 26)

Speed. Nothing here has been measured on a phone yet. The activity log now has SPEED lines with the real times.

- Quick ear: a 3 million parameter Urdu ear (the big one has about 120 million) that runs in every short pause. Fixed, harmless commands such as "torch on karo", "awaz kam karo" or "whatsapp kholo" act as soon as it is sure, without waiting for the big ear. With "Ask before calling" on, "ammi ko call karo" is quick too, because she checks first. Messages, alarms and anything unclear still go to the big ear.
- What the quick ear would do, measured on a PC: on the owner's 30 instant commands it acted on 29 with none wrong (7 before it was tuned on his recordings; 4 of 5 takes kept out of tuning were right). On 660 clips from three synthetic voices it had never heard, 130 of 158 instant commands were caught and one action was wrong. On 301 clips of ordinary Urdu speech it did nothing. A new person's real voice will be caught less often until it is trained on more real people, and then falls back to the big ear. Decisions came about 0.1 seconds after the last word in a replay.
- Her fixed replies are made once in the background and kept on the phone, so they play at once.
- After "Skyla" she beeps and listens straight away. The spoken "Yes?" is off by default.
- Say "Skyla" while she is talking and she stops and listens.
- The app list and contacts refresh in the background. Before, a command could wait while the app list was rebuilt every 30 minutes.
- The big Urdu ear is woken as soon as you call her, so it is not cold when you finish speaking.
- Online answers: Google's quickest model is asked first and the chosen one after 1.5 seconds. She says a short filler after half a second if the line is ready.
- Live talk (optional, off by default): a real-time voice conversation through Google's Live API with your own Gemini key. Say "live" or "baat karo". Microphone sound goes to Google while it is on. Safe phone actions work inside it. Calls and messages leave Live and ask for a yes on the phone. Reading messages, notifications or the screen is refused.
- Live talk was tested against a mock server, not Google's.

## What's new in 4.1.0 (build 25)

Fixes traced from a phone log of 4.0.

- Online answers work again. 3.1 asked Gemini for "minimal" thinking, which its newer Flash models refuse, and the fallback then used full thinking and ran past the 9 second limit. She now asks for "low", and if there is no answer after 1.8 seconds the quicker gemini-flash-lite-latest is asked as well. The first answer wins. After two late answers the quick model goes first for 30 minutes. Both use the same Google key. Settings, Test shows the model and time.
- Fewer false wake-ups. A second check listens to the last 2.5 seconds again before she reacts. On synthetic calls it kept 237 of 247, and on real Urdu speech it dropped 25 of 29 false wakes. Two calls within 8 seconds always get through. Settings, Double-check my name turns it off.
- A leftover piece of the wake word is no longer treated as a command.
- When she hears speech but no words, she asks once more instead of going quiet.
- A follow-up as loud as the first command is answered instead of ignored.
- The screen stays on while you talk to her on the lock screen.
- The wake word loads first, before the other models, and the voice loads last.
- The Skyla lock screen is not opened a second time when it is already there.
- A notification says so when Android turns off Skyla's accessibility access.
- The log now says why a conversation was cancelled.
- Not measured on a phone, and not tried against Google's real servers.

## What's new in 4.0.0 (build 24)

- Her own Pakistani Urdu voice, built in, so Google's voice is no longer needed. About 7,600 words have their pronunciation spelled out, and Urdu and English now play at the same volume. Settings, Urdu voice switches back to Google.
- Ammi Abbu mode: a big-button home screen, medicine reminders that ask again after 15 and 30 minutes unless you say "le li", and Madad. Madad counts down 8 seconds, then texts your location to the family list and calls the first person.
- Ride mode: one large hands-free screen for the bike or car.
- Student mode: timetable from a photo, and spoken quizzes from your notes.
- Ramadan: sehri alarm and iftar countdown. Dates follow the calculated calendar, so the local moon sighting can differ by a day.
- Cricket: live scores with your own free cricketdata.org key. Without one she searches the web.
- Five colour themes, short "talk to Skyla" clips to share, and a second wake name, "Meri Jaan". Other names either missed too often or woke her by mistake.
- Photos are read on the phone with Google ML Kit. Google says ML Kit may send usage and diagnostic data, not the photo.
- Not tried on a phone: photo reading, the Madad text message, and how fast the new voice runs.
- Before Skyla is sold: retrain the Urdu ear without the non-commercial voices (see 3.0.0), and settle eSpeak NG, which is GPL and is part of both voices.

## What's new in 3.1.0 (build 23)

Fixes traced from a phone log of 2.3.

- The Skyla lock screen, the assistant screen over the lock and the unlock prompt could never open: the launcher refused everything while the phone was locked, including these. Present since 1.4.0.
- An unclear follow-up no longer ends the conversation straight away. She listens once more, and a repeated line is always treated as meant for her.
- Online answers: Gemini is asked for minimal thinking, the connection opens as soon as she wakes, she says something after 2 seconds, a web lookup stands by, and one slow answer no longer turns the online brain off for 30 seconds.
- Faster Urdu ear: about half a second less audio per command, higher thread priority, and clear English commands skip it. The owner's takes scored 71 of 74 word-perfect with the shorter audio, against 70. The English shortcut was never triggered by 3,121 misheard Roman Urdu clips.
- Room noise can no longer keep her waiting 20 seconds when nobody speaks.
- After a restart or update she starts listening by herself when she is the default assistant.
- The activity log shows loudness, waiting time and which AI model answered. Settings, Activity log, Include what was said adds the words. It is off by default.

## What's new in 3.0.0 (build 22)

- Skyla answers in Urdu. Settings, Urdu replies: Auto follows the language you spoke, or pick Urdu or English. Moods: Polite, Funny, Strict ammi. It uses Google's own Urdu (Pakistan) voice on the phone, which has to be installed once and then works offline. Without it she answers in English.
- Voice notes to text: share a WhatsApp voice note to Skyla to read it in Roman or Urdu script, offline. Copy it, hear it, or set a reminder for a time it mentions. On compressed notes made from real Pakistani speakers kept out of training, about 32 percent of words were wrong, so treat it as the gist.
- Two optional online buttons in that screen, never automatic: "Make it short" sends the text to your AI provider, and "Better text" sends the recording to Groq if you added a Groq key.
- Prayer times for about 30 Pakistani towns, worked out offline (Karachi method, Hanafi or Shafi Asr), with optional alerts.
- Udhaar and kharcha: "Ali ko 500 udhaar diye", "udhaar batao", "kharcha likho 250 chai".
- Load shedding: "bijli do baje se chaar baje tak jati hai" gives a warning 15 minutes before.
- None of this was measured on a phone. The Urdu ear was trained partly with three voice sources licensed for non-commercial use (Piper priyamvada and pratham, and MMS), so it must be retrained without them before Skyla is sold.

## What's new in 2.3.0 (build 21)

- The Urdu ear takes about 40 percent less time for the same sentence, measured on a PC. One convolution near its input used 45 percent of the time, so it was split into two small ones. Accuracy held: 89.7 percent on hidden synthetic voices (was 89.5), 80.0 percent on real Pakistani speakers (was 79.2) and 71 of the owner's 74 takes (was 70).

## What's new in 2.2.0 (build 20)

- Wake word: it now knows 16 ways of saying Skyla, including how Urdu and Hindi speakers say it. On 138 clips of synthetic Pakistani and Indian voices it caught 111, against 74 before, with no false triggers on 60 recorded commands.
- Faster answers: room noise can't keep her waiting any more, the Urdu ear starts the moment you stop, and finished commands run without the extra pause. Replaying 74 real takes, the typical wait dropped by about 40 percent and none hung (3 did before).
- The Urdu ear no longer reads the seconds before you spoke, skips outdated work and rests when the phone is low on memory.
- If Android closes Skyla in the background, a notification says so and wakes her with one tap.

## What's new in 2.1.0 (build 19)

- The Urdu ear was trained further on 74 takes recorded by the owner in Teach my voice. The recordings are not in this repository.
- On those takes, the original model got 36 word-perfect, 2.0 got 59 and 2.1 gets 70. 2.1 was trained on them. In a separate test that hid a third of the lines each time, personal training scored 60 against 59, so expect the gain mostly on recorded lines and names.
- More of the owner's mishearings are repaired: message, quiz, LinkedIn, easypaisa, Swat and Quetta.
- Teach my voice now stops after a line even with room noise, and dims the line until the microphone is ready.

## What's new in 2.0.0 (build 18)

- A second ear for Urdu, offline. It is AI4Bharat's IndicConformer (120M parameters), trained further on Skyla's Roman Urdu commands and on real Pakistani speakers from Mozilla Common Voice. The English ear still handles English. The Urdu ear reads every command too, and Skyla keeps whichever transcript fits.
- On 680 clips from four synthetic voices kept out of training, whole sentences right went from 64 to 89 percent and word errors from 12 to 3 percent. On 260 clips from real Pakistani speakers kept out of training, near-perfect sentences went from 76 to 82 percent.
- Those transcripts run through Skyla's command matching: 84 percent ran the right command straight away, 10 percent after "Did you mean", and about 1 percent ran the wrong one without asking. None of this was measured on a phone.
- Names and cities with a lost or wrong first letter are now matched, and she asks before acting on them.
- Teach my voice: Settings, Teach my voice shows 60 short commands and records them hands-free. Recordings stay on the phone until you save the zip yourself.
- The APK is about 137 MB bigger. The ear loads only when enough memory is free and turns itself off if the phone is too slow for it. Settings, Conversation, Roman Urdu commands turns it off by hand.
- The model is stored as `ear/model.part00` to `part02` because of GitHub's file size limit. The build joins them.
- `training/urdu-ear/` holds the training scripts.

## What's new in 1.9.0 (build 17)

- Classes and deadlines: type or say "DAA Monday 9 to 10:30 C-12" or "I have a CN quiz tomorrow at 10". Ask "what's my next class" or "what's due". Reminders come before class, the evening before a deadline and again close to it.
- Morning briefing: "good morning" gives weather, classes, deadlines, reminders, missed calls and unread WhatsApp chats. It can run by itself on the first unlock of the morning.
- Good night turns on Do Not Disturb with alarms allowed, dims the screen and asks for a wake-up time if none is set. Good morning puts the screen and sound back.
- Custom routines in Settings: choose a phrase and list the commands.
- Eco mode: calmer animation, and wake word only while the screen is on. Automatic from 20 percent.
- Email drafts and opening a ride app. Sending and booking stay with you.

## What's new in 1.8.0 (build 16)

- A small trained model (212 KB, `assets/models/heard.bin`) turns the English recogniser's mishearings of Roman Urdu into commands. It was trained on about 3,000 synthetic clips. On a voice left out of training the right command ran straight away 47 to 84 percent of the time, up from 22 to 52 percent.
- A Roman Urdu grammar: filler words (yaar, zara, bhai), short spellings (kro, bje, krdo, msg), alarms with sarhe, sawa and paune, timers, reminders, notes, expenses, directions, weather by city, music and lookups.
- World clock: "what time is it in London".
- Fixed: "remind me tomorrow to" lost part of the word, and "off" can no longer be matched to "on".
- `training/` holds the phrases and scripts. The scripts expect the original workspace paths and the Piper Urdu and Hindi voices.

## What's new in 1.7.0 (build 15)

- WhatsApp read and reply. New messages are read aloud over headphones or Bluetooth, then she asks if you want to reply. Settings, WhatsApp changes this to Off or Always, and adds groups or reading while locked.
- Ask any time: "read my WhatsApp", "read the message from Ammi", "reply to Ammi saying I'm coming", "message parho", "jawab do".
- Replies use the notification's own reply button, so WhatsApp does not open. Every reply is read back with the person's name and needs a yes. Replying needs an unlocked phone.
- Message text is only read out. It is never run as a command or sent to the online AI. Muted chats and Do Not Disturb stay quiet.

## What's new in 1.6.0 (build 14)

- Roman Urdu commands, offline: "ammi ko call karo", "torch on karo", "whatsapp kholo", "subah saat baje ka alarm lagao". The English recogniser's mishearings are matched by sound. When it is close but not certain she asks "Did you mean" and remembers your pronunciation after a yes. Replies stay in English. Turn it off in Settings, Conversation.
- Learned names: Settings, Names, or say "learn a name", then say "call" and the name three times. She also learns whenever you confirm an uncertain call. Learned names stay on the phone and can be forgotten one by one.
- Uncertain Roman Urdu calls always ask first.

## What's new in 1.5.0 (build 13)

- Smoother: the background is drawn once, icons and the core move as layers, animation slows when idle and stops when hidden. The accessibility service only listens to other apps while a WhatsApp send is pending. Release builds are now optimised.
- Better hearing: the recogniser gets enough trailing silence to finish the last word, and contact and app names are matched by sound. Close matches ask "Did you mean".
- She keeps listening after an answer until you say thanks or go quiet. Turn it off in Settings, Conversation.
- Calls go through without a yes when the name is a sure match. "Ask before calling" brings the question back. Messages and deletions always ask.
- Private commands on the lock screen are finished after you unlock, within 60 seconds. The lock screen shows the heard words, the reply and which apps have notifications.
- In-app tasks only ask before the final or risky tap. Payment and account buttons stay blocked.
- `installer/` updates a phone in place using the signing key already on the PC.

## What's new in 1.4.0 (build 12)

- Owner Voice checks the wake word and spoken commands against a locally enrolled profile. Set it up in Settings under Admin.
- The launcher has a brighter, larger core, a closer app ring and two lower rings. Tap the core for apps or hold it to speak. The keyboard is in the Library.
- The offline recognizer loads models in parallel and accounts for silence already detected after a complete command.

- The lock overlay requests launch on screen-off and retries when the system is still locked on screen-on. Its logs distinguish a request from focus. Samsung handles authentication.
- Layer dots have larger touch targets and accessible names. New selections interrupt the previous layer animation.
- Unlock the phone and repeat private commands. Skyla discards pending approvals when the screen turns off. Calls, messages, manual button clicks, and clearing notes, reminders or notifications require an explicit confirmation. A partial speech result cannot approve a request.
- AI keys are encrypted with a device-bound Android Keystore key. Existing saved keys migrate on startup. Settings, notes, reminders and credentials share a preferences file excluded from cloud backup and device transfer. Plan to re-enter your keys on a new phone.
- Screen sharing starts off for each AI endpoint. In-app AI tasks require separate consent, stop when consent is withdrawn or the device locks, and check the target screen before acting. Password detection and banking app filters are safeguards and can miss sensitive content.
- Quick Settings automation requires a unique matching system control and a known current state. Otherwise Skyla opens the panel for you to check.
- The [USB lab](lab/README.md) requires a debug build. The release APK excludes its test receiver.

# Skyla — your phone's own AI assistant

Skyla is a full Android assistant + launcher. Say **"Skyla"** and she answers in her own voice, runs your phone, and turns your home screen into a glowing HUD.

- Offline wake word, offline speech recognition and an offline natural voice (no internet needed)
- Online mode: Google speech recognition + an AI brain (Gemini / Groq / any OpenAI-compatible API) for real conversation and multi-step commands
- Home screen launcher, app drawer, HUD-tinted icons, animated core orb, wallpaper for home + lock screen
- Floating HUD bubble when you call her inside other apps
- Quick Settings tile "Talk to Skyla"

Built and tuned for Samsung Galaxy A05s / A17 (Android 13–16). Runs on 64-bit and 32-bit Android phones (Android 8+).

## What's new in 1.3.1

- The optional Skyla lock overlay shows the time, date and battery. Swipe up or tap UNLOCK to use Android authentication. Notification details stay hidden. Tap the core or say “Skyla” for limited commands while locked.

## What's new in 1.3

- Arc-reactor core and a new electric-blue and copper look across the home screen, Settings, the floating bubble, the icon, and the home and lock wallpapers.
- Layered orbits: the front ring holds your essentials (WhatsApp, Instagram, Chrome, Phone, Messages, Snapchat, Facebook). Games and banking apps sit on the next layer, then Social, Media and Tools. The next layers sit underneath as tilted plates with greyed icons. Tap a grey icon, or anywhere on a plate's front rim, to bring that layer forward. The dots under the orbit jump straight to any layer.
- Spin an orbit like a gear: drag around the core and it turns with your finger, keeps spinning after a flick, and clicks softly at each app, so a far app comes within reach of your thumb.
- Hold an app in the library or the orbit and pick "Move to <layer>" to change where it lives.
- Big themed clock, date, live weather and a battery figure that updates the moment it changes.
- The wake word is just "Skyla".
- Voice commands end after one completed task. Skyla can ask for missing details or confirmation, then returns to wake-word standby.
- With screen-off listening enabled, you can ask for the time, date, battery level, network status, weather in a named city, calculations or flashlight. Using your saved city or phone location requires an unlock. Unlock and ask again for private actions. Skyla does not replay a queued command on unlock.
- WhatsApp calls: "call Azan on WhatsApp" and "WhatsApp video call Azan" place a WhatsApp call, not a SIM call.
- In-app tasks like “on Facebook, search for…” require accessibility, online AI and screen-sharing consent. Check the target carefully when Skyla prompts you to confirm an action.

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

The [USB lab](lab/README.md) includes a short lock-screen scenario, voice clips, an interactive checklist and a log analyzer. Test results stay local.

## What's new in 1.1

- New offline speech engine (Kroko): no more lost first words, so "open the flashlight" and "set an alarm" are heard completely
- Listening ends when you stop talking, not on a fixed timer: she waits up to 8 s for you to start, then answers 0.75 s after you stop (both adjustable in Settings › Listening)
- Say it in one breath: "Hey Skyla open YouTube" works without pausing after her name
- The current lock-screen behavior is described above. Calls, texts and reminders require an unlocked phone.
- Can be your phone's digital assistant: assist gesture, long-press Home, side key and lock screen
- New home screen: your favourite apps orbit Skyla's core. Tap the core to open the app library, hold the core to talk
- Faster: common replies are pre-rendered, actions happen before she speaks
- Activity log (Settings › Activity log) shows exactly what she heard, understood and did

---

## 1. Install the APK

Install a build you made or one signed by a trusted source. If Android warns about the APK, stop and check its origin and signing certificate. Keep Play Protect enabled.

## 2. Setup (the first screen)

Tap each card. Required ones: Microphone, Notifications, Battery: Unrestricted.

**Skyla Control (Accessibility)** can read visible text, press buttons, type, scroll, take screenshots and change settings on your behalf. Grant it only if you use these features and trust the installed build. Notification access is a separate permission that lets Skyla read your notifications.

For optional features, review the corresponding setup card before granting access.

- **Display over other apps** → On
- **Make Skyla your Home screen** → pick Skyla → Always
- **Make Skyla your digital assistant** → Digital assistant app → Skyla
- **Skyla wallpaper** → Apply
- Type your name and city, then tap **LAUNCH SKYLA**.

Samsung extra: Settings → Battery → Background usage limits → make sure Skyla is **not** in Sleeping / Deep sleeping apps.

## 3. Turn on the AI brain (optional)

Choose a provider in Settings → Online Brain. For a custom provider, enter its HTTPS base URL first. Paste a key, tap **Save key**, then **Test brain**. Use **Remove key** to forget it on this device. Each endpoint has its own key and rate limit.

Online answers send your request, recent AI conversation, time and battery level to the provider. **Share screen text for in-app tasks** separately allows sending app details, the task, previous steps and visible text, which can include private messages. Turning it off stops further screen requests. Data already sent cannot be recalled.

The built-in speech engine runs locally. Google speech recognition can send audio off device. Weather, web search and Wikipedia can use the network even with AI disabled.

## 4. Talking to Skyla

Say **“Skyla”** followed by your command, or hold the glowing core to talk. Hold it again to cancel. The assist gesture, Quick Settings tile and notification Talk button also start a command. To type instead, tap the core and select the keyboard in the Library.

Skyla listens again when she asks for details or confirmation. Otherwise, say “Skyla” again for the next task. Short commands use a shorter silence window. Dictation, incomplete requests and confirmations keep a longer pause. The start timeout controls how long you can wait before speaking.

### Set up Owner Voice

1. Set a secure Android screen lock and enable microphone access in Skyla Setup.
2. Open **Settings → Admin · Owner Voice → Set up my voice** and confirm your device credentials.
3. In a quiet room, tap Record for each of the six prompts. Speak naturally, at your usual distance. The practice commands do not execute.
4. Tap **Save profile**. Try “Skyla, what time is it?” and check with someone else in the room. Re-record if needed. Replacing or removing the profile requires device authentication.

Before enrollment, the wake word works for any speaker. With a profile, the local engine verifies wake audio, command segments and spoken confirmations. Google recognition is suspended because it captures its own audio. Online answers are still controlled separately. The profile is encrypted with Android Keystore and excluded from backup. Skyla does not save enrollment recordings.

Voice matching can miss your voice or accept a similar voice or recording. Simultaneous speakers can still interfere. Keep the system lock and private-action confirmations enabled. Removing the profile restores your prior speech recognition choice.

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

Keep the release keystore and its passwords private. Without the original signing configuration, release APKs are unsigned. An in-place update needs the installed app's signing key.

Use the existing root `keystore.properties` (relative store paths resolve from `app`), or set `skylaSigningProperties` in your user Gradle properties to the absolute path of a private properties file. In that file, `storeFile` can be absolute or relative to the properties file. The remaining fields are `storePassword`, `keyAlias` and `keyPassword`. Use forward slashes in Windows paths.

For a separate debug installation with independent data, run `gradlew.bat :app:assembleDebug -PskylaSeparateTest=true`. This uses the debug key and package `com.skyla.assistant.testlab`. Leave the installed assistant in place. The USB lab scripts target the original package unless configured otherwise.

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

- Settings → Activity log shows command types, timings and errors. Review the log before copying or sharing it.
- The green microphone dot stays on while the wake word is active. That's Android showing the mic is in use, and it's expected.
- Offline speech recognition understands English and Roman Urdu commands. Names and accents are recognised much better online (Auto mode switches to Google when connected).
- Android still asks for one tap for a few things no app may do silently: installing apps, payment screens, and toggles when Skyla Control is off.
- Wake word listening uses some battery. "Stop listening" pauses it, and you can still hold the core.

## Credits

Owner Voice uses [3D-Speaker CAM++](https://github.com/modelscope/3D-Speaker) for English VoxCeleb at 16 kHz, exported by [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/releases/tag/speaker-recongition-models). The bundled asset is the unmodified `3dspeaker_speech_campplus_sv_en_voxceleb_16k.onnx` renamed to `models/speaker.onnx`. Its SHA-256 is `98daf9bcf1c8abf3db374fec4c27a5eda7c58705bb3f180d057b085a72a88bb5`.

Urdu ear: [IndicConformer](https://github.com/AI4Bharat/IndicConformerASR) by AI4Bharat (MIT), fine-tuned here on synthetic speech from Piper, Kokoro (Apache 2.0) and Meta MMS voices (MMS is CC BY-NC 4.0, so treat this model as non-commercial), on Hindi sentences from MASSIVE by Amazon (CC BY 4.0) and on Urdu clips from Mozilla Common Voice 22 (CC0).

Offline speech: [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0) with Piper voices, a k2 zipformer wake-word model, the Kroko ASR community model by Banafo (CC-BY-SA) and Silero VAD (MIT). Fonts: Orbitron and Rajdhani (SIL Open Font License). Weather: Open-Meteo. Knowledge: Wikipedia, DuckDuckGo.
