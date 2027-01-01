# TurboMobile

[Русский](README.md) · [Download TurboMobile](https://nefthelp.ru/#downloads) · [GitHub releases](https://github.com/FlashTurbo2021/TurboMobile/releases) · [Source ZIP](https://github.com/FlashTurbo2021/TurboMobile/archive/refs/heads/main.zip)

A client-side mod by FlashTurbo2021 for Minecraft Java Edition on Fabric. It adds phones with MAX, calls, a camera and a gallery, as well as laptops, boomboxes and 3D item models.

## Installation

1. Download the JAR for your Minecraft version. Release 2.2.82 provides separate files for 26.3 and 26.4/26.4.1. Build from source for 1.21.11. [TurboMobile website](https://nefthelp.ru/#downloads)
2. Install Fabric Loader and Fabric API for your Minecraft version. Minecraft 26.4 and 26.4.1 require Fabric Loader 0.20.1 or later for this mod. Place the mod JAR in the client's `mods` folder.
3. Install Simple Voice Chat for voice calls. Multiplayer voice calls require a server that supports Simple Voice Chat.

| Minecraft | Java runtime | Build from source |
| --- | --- | --- |
| Fabric 26.4.1 | 25 | `gradle -PminecraftTarget=26.4.1 build` |
| Fabric 26.4 | 25 | `gradle -PminecraftTarget=26.4 build` |
| Fabric 26.3 | 25 | `gradle -PminecraftTarget=26.3 build` |
| Fabric 1.21.11 | 21 | `gradle build` |

Run Gradle with JDK 25. The JARs are written to `build/client-<Minecraft version>/libs`.

## Source layout

The 26.x code uses the `flashturbo.turbomobile` package. The phone code lives in [src/client263](src/client263/java/flashturbo/turbomobile), with shared code in [src/phoneShared](src/phoneShared/java/flashturbo/turbomobile). [src/platform263](src/platform263) and [src/platform264](src/platform264) contain the Minecraft version adapters. [src/client12111](src/client12111) covers the separate 1.21.11 build.

The **Code** tab opens the current `main` branch. For the source of a specific release, select **Source code (zip)** under **Releases**.

## Add-ons

The author resource pack contains the FlashTurbo2021 models, textures, and icons. Choose a ZIP for your game version on the [TurboMobile website](https://nefthelp.ru/#downloads) and enable it in the resource pack menu. The author JAR includes this artwork.

The standard and author editions of TurboMobile 2.2.82 include Fox Mobile 1.7.9 by YukiiNoTenshi for 26.3, 26.4, and 26.4.1. Install Simple Voice Chat for your Minecraft version and open Fox Mobile from the phone's home screen. If you previously installed Fox Mobile separately, remove that JAR from `mods`. The call engine menu shows the bundled version. [26.3](https://modrinth.com/mod/simple-voice-chat/version/OLnMVWXy) · [26.4](https://modrinth.com/mod/simple-voice-chat/version/jIagR3Ed) · [26.4.1](https://modrinth.com/mod/simple-voice-chat/version/yAnufIxa)

To build TurboMobile with Fox Mobile included, add `-PfoxMobileJar=/path/to/original-fox-mobile-1.7.9.jar`. Gradle prepares the supplied JAR for the selected `minecraftTarget`. [Fox Mobile distribution terms](third_party/fox_mobile/LICENSE)

On 26.3, 26.4, and 26.4.1, right-click with a phone in either hand to raise it. Choose an app with the arrow keys and open it with another right-click or Enter. Shift+right-click opens the full interface directly. F6 also raises the phone. F7 switches views from inside an app, and F8 folds or unfolds compatible models. You can rebind these keys in Minecraft's controls settings.

Rename an iron ingot to **Melon Phone** or **Арбузный телефон** in an anvil to get the square melon handset.
Name an iron ingot **Nothing Phone (2)** to get the graphite handset with white Glyph lights. Its bumper leaves the back and the lights visible.

## Phone features in 26.3

- Open **Settings → 3D editor** to see the rounded model in its current handset and case colors. Drag to orbit, middle-drag to pan, scroll to zoom, or use **Center view** to reset the framing. The Duo, Z Fold, and Z Flip have both folded and unfolded previews.
- The scrollable catalog has 56 accessories with filters for stickers, keychains, and grips. Choose from 16 swatches, including the original color. Hover over the case to preview the accessory's shape. A red preview marks an occupied spot. Drag a placed accessory to move it. Use the X, Y, center, and grid controls to align attachments.
- Melon keychains and stickers use Minecraft's melon block and slice models. The slice comes in flat vinyl, glossy resin, and holographic glitter. You can recolor the melon keychain cords, other keychain pendants, and popsockets. Keychains react to running, jumps, landings, arm swings, and folding. The popsocket collapses and extends on flat areas of the back. A handset layout inherits keychains from its alternate fold when it has no saved layout of its own. Players on the current build see your colors and shapes through the updated MAX relay.
- **F9** tosses the device with a tumble. Press it again within the timing window to catch it with the same hand. Tap **F10** for a finger-spin trick and tap it again within the timing window to stop. Hold **F10** to keep spinning for inspection and release it to return to the grip. Phones and vape props share both tricks. A miss drops the item. Each trick has its own skill level, shown in **Settings → Tricks**.
- **Camera** offers 0.5×, 1×, 2×, and selfie modes. Choose Photo or Video and use the wide shutter button or **Space**. Photos go to `screenshots`. Silent AVI recordings up to 60 seconds go to `videos`. **L** toggles the flashlight on the held phone.
- **G** previews a mount on the side of a solid block. Press **G** again or click to attach the phone. Aim at the live viewfinder to show the shutter, timer, and light controls. Click the shutter on the glass or press **R** to shoot. **Alt** or **Y** stops recording. Press **Y** when idle to take the phone off the wall.
- **Ctrl+Shift+S** captures the phone screen. Draw on the screenshot and save it to the gallery or choose a MAX contact to share it. The **Clock** app has a timer and a stopwatch, with a Dynamic Island display on compatible phones.
- Tap the track to start **Neon Courier**. Swipe sideways to change lanes, up to jump, or down to slide. Run solo or compare scores on the same course with a friend through MAX.
- **Swift Flight** opens directly into a solo game. Tap to flap.
- In **Orb Burst**, drag to aim and release to launch. Shots bounce off the side rails, and golden targets burst nearby orbs. Switch modes or right-drag to orbit the 3D board. The game works offline.
- **Tamagotchi** has three shell buttons for feeding, playing, and resting. Choose the friend option to care for a shared pet. Tic-tac-toe, Battleship, Chess, and Color Cards also support play through MAX.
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
