# TurboMobile

[Русский](README.md) · [Releases and release notes](https://github.com/FlashTurbo2021/VaperWorks/releases)

A client-side mod for Minecraft Java Edition on Fabric. It adds phones with MAX, calls, a camera and a gallery, as well as laptops, boomboxes and 3D item models.

## Installation

1. Download the Minecraft 26.3 JAR from [GitHub Releases](https://github.com/FlashTurbo2021/VaperWorks/releases). For 1.21.11, build the mod from source using the command below.
2. Install Fabric Loader and Fabric API for the same Minecraft version. Place the mod JAR in the client's `mods` folder.
3. Install Simple Voice Chat for voice calls. Multiplayer voice calls require a server that supports Simple Voice Chat.

| Minecraft | Java runtime | Build from source |
| --- | --- | --- |
| Fabric 26.3 | 25 | `gradle -PminecraftTarget=26.3 build` |
| Fabric 1.21.11 | 21 | `gradle build` |

Run Gradle with JDK 25. The JARs are written to `build/client-26.3/libs` and `build/client-1.21.11/libs`, respectively.

In 26.3, F6 raises the phone, arrow keys and Enter operate its apps, F7 switches between the held phone and the full interface, and F8 folds or unfolds compatible models. You can rebind these keys in Minecraft's controls settings.

## Phone features in 26.3

- Open **Settings → 3D editor** for a dedicated handset viewport. Right-drag to orbit, middle-drag to pan, scroll to zoom, or use **Center view** to reset the framing. The Duo, Z Fold, and Z Flip have both folded and unfolded previews.
- Click or drag an attachment on the case to place or move it. Use grid snapping and the X, Y, and center controls to line up attachments. Flat vinyl, glossy resin, and holographic glitter stickers have adjustable rotation.
- Keychains swing on cords with three lengths, attached to a rim or the back of the phone. The popsocket fits flat areas of the back and can collapse or extend. Each model and case configuration has its own saved design.
- **Camera** offers 0.5×, 1×, 2×, and selfie modes. Photos go to `screenshots`. Silent AVI recordings up to 60 seconds go to `videos`. **L** toggles the flashlight on the held phone.
- **G** previews a mount on the side of a solid block. Press G again or click to attach the phone. The display shows the mounted camera's live view. Aim at the glass to reveal the compact capture, timer, and light controls. **Alt** or **Y** stops recording. Press **Y** when idle to take the phone off the wall.
- **Ctrl+Shift+S** captures the phone screen. Draw on the screenshot and save it to the gallery or choose a MAX contact to share it. The **Clock** app has a timer and a stopwatch, with a Dynamic Island display on compatible phones.
- The app store has Tic-tac-toe, Battleship, Chess, Color Cards, Bird, Neon Courier, and Pocket Pet. Friends on the same MAX relay and Minecraft server can play board games, compare runs on the same arcade course, or care for a shared pet.
- **Ideas** sends suggestions to the author's dashboard. Phone settings control your own Tab badge and other players' badges independently.

Nearby accessories, the mounted display and flashlight, Tab badges, online games, and suggestions use the updated MAX relay. The flashlight lights up surfaces for TurboMobile clients. Camera recordings are saved on the owner's computer.

[Compatibility and verification](docs/MIGRATION_STATUS.md) · [MAX relay setup](relay/README.md)

## CurseForge distribution

`gradle -PminecraftTarget=26.3 -PcurseforgeRelease build` writes the JAR to
`build/curseforge-26.3/libs`. Embedded Chromium and DOOM are omitted and
their apps are hidden. Updates are installed manually from CurseForge.

MAX is off by default. Phone Settings → MAX service lets players consent
or disconnect. The service receives the nickname, UUID, server address
and data for the features used: messages, photos, voice messages and the
Minecraft world scene during video calls. Endpoints are built into the code:
`https://nefthelp.ru/api`, fallback `https://max.169.40.37.218.sslip.io/api`.
Voice calls use separately installed Simple Voice Chat; the video camera
shows Minecraft, not a physical webcam. Voice-message recording requires
pressing the recording button and displays a recording indicator.
