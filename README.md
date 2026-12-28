# NFC Kit for Galaxy Watch

Read, write and simulate NFC tags from your wrist.

![Home, New tag, Tools, a tag being read, and Settings](docs/app.png)

Samsung's watches use NFC for payments, and apps are normally told that the watch can't read tags. It can. NFC Kit reads and writes tags with no root and no changes to the watch's settings.

## What it does

- **Read** a tag: its contents, type, ID, and its memory where that is open.
- **Write** links, Wi-Fi, contacts, WhatsApp, UPI, calls, SMS, email, places and more. Every write is read back to check it.
- **Simulate** a saved tag: hold a phone to the watch and it opens the link. The watch buzzes when the phone has read all of it.
- **Tools**: scan many, copy, compare, erase, receive from a phone, find hidden tags, find the watch's best spot.
- **QR code** of any saved tag, for phones without NFC.
- **My card**: one tag you share often, one tap away.

## Tiles, widget and watch face

![The three tiles and the two widget sizes](docs/tiles.png)

- Three tiles: small, large and full screen.
- A widget with your saved tags. Tap one to simulate it.
- Two watch-face shortcuts: Read a tag, and My card.

In Samsung's **Add tiles** list, the small and large ones are under *Optimised apps → NFC Kit*, and the full-screen tile is under *Other apps → NFC Kit*.

## Install

1. On the watch, turn on Developer options and **Wireless debugging**.
2. Pair and connect from a computer with [adb](https://developer.android.com/tools/adb):
   ```bash
   adb pair WATCH_IP:PAIRING_PORT
   adb connect WATCH_IP:PORT
   ```
3. Download `nfc-kit-2.1.apk` from [Releases](../../releases) and install it:
   ```bash
   adb install nfc-kit-2.1.apk
   ```

Hold tags to the **bottom edge** of the watch face (6 o'clock). That is where the antenna was strongest on the Galaxy Watch 7. *Tools → Best spot* measures it on yours.

## Good to know

- Made and tested on one watch: a Galaxy Watch 7 (SM-L310) with One UI Watch 9. Others may work, but are untested. The app needs Android 11 or newer, and the live glass effect needs Android 13.
- Simulating copies what a tag *says*, not its hardware ID, so it can't stand in for an access card, a bank card or a ticket.
- Locked parts of bank and ID cards stay locked. The app only tries the well-known public keys for MIFARE Classic.
- Not supported: factory-blank MIFARE Classic tags (format them once with a phone), and writing ISO 15693 or FeliCa tags.
- Phone numbers typed without a country code are taken as Indian (+91).
- Tags are saved only on the watch. The app has no internet permission.

## Build it

You need macOS, JDK 17, and the Android SDK with `platforms;android-34` and `build-tools;34.0.0`. There is no Gradle and there are no libraries.

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh            # test and build build/watch-nfc.apk
./build.sh install    # also install it on the connected watch
./build.sh preview    # adds screens that play every animation without a tag
```

## How it works

- **Reading tags.** Android's `NfcAdapter` looks up the `android.hardware.nfc` feature, which the watch doesn't declare, and refuses every tag call. The NFC service itself accepts them. [`App.java`](src/in/vexq/nfckit/App.java) answers that single lookup for this app only.
- **Weak antenna.** Android's own tag check reconnects several times and loses the tag, so [`TagReader`](src/in/vexq/nfckit/TagReader.java) and [`TagWriter`](src/in/vexq/nfckit/TagWriter.java) talk to the tag directly and carry on when it comes back.
- **Simulating.** [`Type4Tag`](src/in/vexq/nfckit/Type4Tag.java) answers phones as an NFC Forum Type 4 tag, only while the Simulate screen is open.
- **Tiles and widget.** The messages the watch expects are written by hand in [`TileBase`](src/in/vexq/nfckit/TileBase.java) and [`Widget`](src/in/vexq/nfckit/Widget.java), without the AndroidX libraries.

## Licence

[MIT](LICENSE)

---

An independent project, not affiliated with or endorsed by Samsung, Google or WhatsApp.
