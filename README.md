# mikasalinux

Terminal + Chroot Manager for Android. Package: `com.anothernop.linux`

mikasalinux is based on the Termux app terminal emulator (GPLv3, see
`LICENSE.md`) with the Termux bootstrap removed. There is no `pkg`/`apt`
environment bundled in the APK: new sessions start in the native Android
shell (`/system/bin/sh`), or directly inside a chroot container when one is
marked as the default boot container.

## Features

- Terminal emulator with extra keys, sessions drawer and styling support
  inherited from upstream
- Chroot Manager: mount/unmount (`/dev`, `/dev/pts`, `/proc`, `/sys`,
  `/sdcard`), set a default boot container, backup `.tar.gz`, delete, and
  one-tap *Mount & Enter Shell* via `su -c chroot ... /bin/zsh|bash|sh -l`
- Distro Store: rootfs releases fetched dynamically from
  `https://api.github.com/repos/nopvi/rootfs/releases`, downloaded and
  extracted with `su tar` (`.tar.gz`, `.tar.xz`, `.tar.zst`, `.tar`), plus
  local rootfs import from storage
- Appearance: custom wallpaper behind the terminal with blur (Android 12+),
  dimming and terminal opacity sliders, accent color presets, and
  Dark/Light/Auto modes
- iOS-style floating pill navigation with spring animations

Containers live in `/data/data/com.anothernop.linux/files/chroot/<name>` and
the home directory is `/data/data/com.anothernop.linux/files/home`. Rootfs
containers get `/etc/resolv.conf` (1.1.1.1 / 8.8.8.8) and `/etc/hosts`
written on mount.

## Build

```bash
./gradlew assembleDebug assembleRelease
```

GitHub Actions builds both variants on every push to `main` and uploads
them as artifacts.

Upstream terminal code: https://github.com/termux/termux-app

---

Based on the Termux app (https://github.com/termux/termux-app), licensed under GPLv3. See LICENSE.md.
