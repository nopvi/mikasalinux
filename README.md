# mikasalinux

**A modern Android terminal emulator and native Linux chroot manager**

[Build](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fnopvi%2Fmikasalinux%2Factions%2Fworkflows%2Fbuild.yml)
[License: GPL v3](https://www.google.com/search?q=LICENSE.md)
[](#)
[](#)

&lt;/div&gt;

**mikasalinux** is an Android terminal emulator and chroot container manager built on top of the [Termux](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Ftermux%2Ftermux-app) terminal engine, with the Termux `pkg`/`apt` bootstrap removed. Instead of bundling a custom userland, new sessions launch directly in Android's native shell (`/system/bin/sh`) or boot straight into a configured Linux chroot container.

---

## Features

| Category | Highlights |
| :--- | :--- |
| **Terminal & Windowing** | Hyprland/Kitty-inspired rounded terminal window card, bundled **JetBrains Mono** font, customizable extra keys, session drawer, and Catppuccin-inspired theming. |
| **Chroot Manager** | One-tap **Mount & Enter** (`su -c chroot ... /bin/zsh\|bash\|sh -l`), automatic bind mounts (`/dev`, `/dev/pts`, `/proc`, `/sys`, `/sdcard`), default boot container toggle, `.tar.gz` backup, safe unmount, and container deletion. |
| **Dynamic Distro Store** | Fetches rootfs releases live from [nopvi/rootfs](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fnopvi%2Frootfs), downloads with progress tracking, extracts via `su tar` (`.tar.gz`, `.tar.xz`, `.tar.zst`, `.tar`, `.tgz`), and supports local rootfs import from device storage. |
| **Appearance & Motion** | Custom terminal wallpaper with Android 12+ `RenderEffect` blur, dimming and terminal opacity sliders, Dark/Light/Auto modes, spring-animated navigation, and 5 accent presets (`iOS Blue`, `Crimson`, `Emerald`, `Purple`, `Mono`). |

---

## Requirements

- **Android Version:** Android 5.0 (API 21) or higher (`targetSdk 36`). Wallpaper blur requires Android 12+ (`RenderEffect`).
- **Root Access (`su`):** Required for mounting, extracting, backing up, and entering chroot containers. Non-root usage is limited to the native Android shell (`/system/bin/sh`).

---

## How It Works

mikasalinux keeps container management minimal and transparent:

- **Containers Directory:** `/data/data/com.anothernop.linux/files/chroot/<name>`
- **Home Directory:** `/data/data/com.anothernop.linux/files/home`
- **Network Configuration:** On mount, `/etc/resolv.conf` (`1.1.1.1` and `8.8.8.8`) and `/etc/hosts` are automatically written inside the container.
- **Default Boot Container:** Marking a container as the default automatically mounts and enters it whenever you open a new terminal session.

---

## Building from Source

### Prerequisites

- **JDK 17** (Temurin recommended)
- **Android SDK** (`platforms;android-36`, `build-tools;36.0.0`)
- **Android NDK** (`29.0.14206865`)

### Build Commands

```bash
git clone https://github.com/nopvi/mikasalinux.git
cd mikasalinux
./gradlew assembleDebug assembleRelease
```

Debug and release APKs are also built automatically on every push to `main` via GitHub Actions (`.github/workflows/build.yml`).

---

## Project Structure

```text
mikasalinux/
├── app/
│   └── src/main/java/com/anothernop/linux/
│       ├── app/        # Terminal activity, service, and session lifecycle
│       ├── chroot/     # ChrootManager (mount, unmount, backup, extract, enter)
│       ├── store/      # GithubRootfsStore (nopvi/rootfs release client)
│       └── ui/         # MikasaUi (sidebar, theme panel, blur/opacity, spring animations)
├── terminal-emulator/  # Core terminal emulation engine
├── terminal-view/      # Terminal rendering & input view
├── termux-shared/      # Shared utilities & theming helpers
└── .github/workflows/  # CI build, test, and release workflows
```

---

## License & Credits

- Licensed under the **GNU General Public License v3.0** — see [LICENSE.md](https://www.google.com/search?q=LICENSE.md) for details.
- Based on [termux-app](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Ftermux%2Ftermux-app).
- Rootfs releases powered by [nopvi/rootfs](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fnopvi%2Frootfs).
