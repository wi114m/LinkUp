<div align="center">

<img src="docs/logo.png" width="88" alt="LinkUp logo">

# LinkUp

Messenger for Windows, Linux, Android and the web

[![Google Play](https://img.shields.io/badge/Google_Play-Android-34A853?logo=googleplay&logoColor=white)](https://play.google.com/store/apps/details?id=com.linkup.linkupmobile)
[![Windows](https://img.shields.io/badge/Download-Windows-0078D4?logo=windows&logoColor=white)](https://github.com/wi114m/LinkUp/releases/latest)
[![Linux](https://img.shields.io/badge/Download-Linux-E95420?logo=linux&logoColor=white)](#on-linux)
![Web](https://img.shields.io/badge/Web-in_development-lightgrey)

<br>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/hero-dark.png">
  <img src="docs/screenshots/hero.png" width="100%" alt="LinkUp 1.7.0 on Windows and Android">
</picture>

</div>

<br>

## New in 1.7.0 for Windows

- **New look.** Redesigned light and dark themes, new icons and animations
- **Polls, stories and chat folders**, the same as on the phone
- **Messages survive a lost connection.** They wait in a queue, and sending can be undone
- **Auto-deleting messages** and "mark as unread"
- **Faster typing.** Shift+Enter for a new line, Up arrow edits your last message
- **Drag files into a chat** or paste a screenshot with Ctrl+V
- **Runs in the tray** after you close the window (can be turned off)

[Download for Windows](https://github.com/wi114m/LinkUp/releases/latest). No admin rights needed, Java is bundled.

### Themes

Five built-in themes, any accent color, or your own theme from a file.

<table>
  <tr>
    <td><img src="docs/screenshots/theme-ceramic.png" alt="Ceramic theme"></td>
    <td><img src="docs/screenshots/theme-retro.png" alt="Retro theme"></td>
    <td><img src="docs/screenshots/theme-orbit.png" alt="Orbit theme"></td>
  </tr>
  <tr>
    <td align="center">Ceramic</td>
    <td align="center">Retro</td>
    <td align="center">Orbit</td>
  </tr>
</table>

## On Android

The same chats, stories, folders and themes on the phone, plus bots with buttons and chat without internet.

<div align="center">

<img src="docs/screenshots/android.png" width="100%" alt="LinkUp 1.7.0 on Android: appearance settings and a chat with a bot in light and dark themes">

</div>

[Get it on Google Play](https://play.google.com/store/apps/details?id=com.linkup.linkupmobile)

## On Linux

Download from the [latest release](https://github.com/wi114m/LinkUp/releases/latest). Java is included.

**Ubuntu 22.04+, Debian 12+**

```
sudo apt install ./linkup_1.7.0_amd64.deb
```

**Fedora, Arch and others**, no admin rights needed:

```
tar xzf LinkUp-1.7.0-linux-x64.tar.gz
./LinkUp/install.sh
```

Video and sound need FFmpeg from your distribution. New versions are installed by hand, and closing the window quits the app.

## On the web

The same chats in the browser, on a computer or a phone. Nothing to install: sign in by email or scan a QR code.
Still in development, there is no public address yet.

<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/web-dark.png">
  <img src="docs/screenshots/web.png" width="100%" alt="LinkUp in the browser: chats on a computer and on a phone">
</picture>

</div>

<br>

## Features

Private chats, groups and channels, voice messages, stickers, bots, audio and video calls
between phone and computer. And a few things other messengers don't have:

| | |
|---|---|
| **Chat without internet** | Phones nearby pass messages to each other over Bluetooth and Wi‑Fi. Made for power outages, when mobile internet goes down. Private messages are encrypted, so phones in the middle can't read them. *Android, beta.* |
| **Time capsule** | A message that opens on a chosen date. Until then the server shows only a sealed envelope, even to the sender. |
| **Reminders** | Get reminded about any message later, or write now and send at a set time. |
| **Voice to text** | Any voice message can be read as text. |
| **Notes in one tap** | A tile in the Android notification shade opens "My notes". |
| **Streaks and totems** | Write to each other every day and your shared totem grows. |
| **Secret chats** | End-to-end encrypted, keys never leave the device. *Desktop.* |
| **Several accounts** | Hold your avatar to switch, like in Telegram. |
| **Invite links** | Works even for people without the app: install from Google Play, sign up, and the group opens. |
| **QR sign-in** | Scan a code with the phone to sign in on a computer. |

## Repository

```
apps/
  desktop/    Windows / Linux · Java 23, JavaFX, Maven
  android/    Android · Java 17, Gradle
  web/        in development
supabase/
  functions/  Edge Functions · TypeScript, Deno
  migrations/ PostgreSQL schema
docs/         architecture, bot API
tools/        dev scripts
```

## How it works

Apps never touch the database directly. Every action goes to a Supabase Edge Function, which
checks the session and permissions and returns only what the user is allowed to see. Messages
and profile data are encrypted on the server with AES‑256‑GCM, and the apps hold nothing but
the public project URL and anon key.

Media lives in Supabase Storage (older files move to an archive server and come back on request), push notifications go through Firebase Cloud Messaging, calls use
WebRTC with a Cloudflare TURN fallback.

## Building

**Desktop**

```
cd apps/desktop
./mvnw javafx:run
```

Needs JDK 23.

**Android**

Open `apps/android` in Android Studio. `google-services.json` isn't in the repository, so put
your own Firebase config into `apps/android/app/`.

**Server**

See [`supabase/README.md`](supabase/README.md).

## License

© 2026 Evhen Riabuha. All rights reserved.
