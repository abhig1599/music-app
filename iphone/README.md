# Just Music for iPhone (a first test)

Home, the player, and music that goes on with the screen off. It is its own small project: the Android app in `../app` is not changed by it and does not need it.

| Folder | What is in it |
|---|---|
| `shared/src/commonMain` | The screens, the queue and the design, in Kotlin. The same names as in the Android app. |
| `shared/src/iosMain` | Only what is different on an iPhone: Apple's player, the lock screen, the files. |
| `iosApp` | The Xcode project. One small Swift file opens the screens. |

Icons and the font are copied from `../app/src/main/res` at every build, so there is only one set.

## Run it

- **On an iPhone or in the simulator:** open `iosApp/JustMusic.xcodeproj` in Xcode 26, choose a team under Signing, press Run. Needs Java 17 (`brew install openjdk@17`).
- **Without Xcode:** `./gradlew :shared:desktopTest` tests the shared part and draws the screens into `shared/build/screens`.
- **On GitHub:** `.github/workflows/iphone.yml` builds the app, runs it in the simulator, leaves it, and checks that the song goes on and the next one starts.
- **On your iPhone without Xcode:** open the newest run of `iphone.yml` on GitHub, download one of the `JustMusic-iPhone` files at the bottom, unzip it, and install `JustMusic.ipa` with a program that signs it with your own Apple ID, such as Sideloadly. With a free Apple ID it works for 7 days, then install it again.

## Your own songs

On the iPhone: Files, On My iPhone, Just Music. Put songs there and open the app again.

## Not here yet

Lyrics, playlist sync, party, online songs, headphone tuning, song blending. Ring mode and link downloads won't come to the iPhone.
