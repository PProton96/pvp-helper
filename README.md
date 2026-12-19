# PvP Helper

A client-side Mindustry mod that trains you to play PvP properly.

It helps you read the match, manage your economy and army, and make better decisions under pressure. The mod adds no blocks, units or other content, and it is marked `hidden`, so:

- it runs on vanilla servers, and the server doesn't need it installed;
- it doesn't change multiplayer compatibility for you or anyone else;
- everything it does stays on your client (UI, overlays, hints).

> **Made with Claude.** This mod is developed with the help of [Claude](https://claude.com/claude-code), Anthropic's AI assistant.

> Status: early development. Expect changes between versions.

## Features

All options are in **Settings → PProton Mods → PvP Helper**. Out of the box the game looks like vanilla, and you turn on what you want.

### Minimap

- **Size:** scale the HUD minimap up to 500%.
- **Scroll-wheel zoom:** zoom the minimap with the mouse wheel while hovering it.
- **View box:** shows what your camera sees. Press and drag on the minimap to move the camera; optionally the minimap scrolls along when the box nears its edge. The camera can go up to 5 tiles past the map border.
- **Units:** unit size, brightness, saturation, a dark or light outline, and an option to keep units the same size while zooming.
- **Player names:** names above players' units, with their own text size. Players hidden by fog are not shown.

### HUD editor

- Drag the minimap block anywhere on screen, with snapping (hold Shift to toggle it).
- Right-click elements for their options, or to reset their position.
- With the Extended UI mod, its schematics table can be unpinned from the minimap and moved on its own.

### Schematic wheel

- Hold **G** (rebindable) to open a wheel of 6 bundles, then pick a schematic by clicking it or by releasing the key.
- Each bundle has an icon or a short text label (up to 8 characters).
- Presets: keep several wheels and switch between them with a keybind.
- Groups: sort presets into groups, for example one per gamemode. "Next preset" stays inside the active group, and a second keybind switches groups. Each group remembers its last preset.
- Server binding: bind a group to server addresses (`host` or `host:port`), and joining that server switches to it.
- Editor: a folder-like tree of groups and presets with drag and drop, copy and paste of presets, a schematic picker, an icon picker and drag-to-reorder.
- Options: wheel and preview size (with a real-size preview), columns and rows, when to show schematic names, and a thin scroll bar toggle.
- Respects the server: if schematics are disabled, you get the vanilla message.

### Punishment Learning *(in development)*

Training aids that punish a bad habit until you fix it.

- **Minimap Control:** you have to open the full map regularly. If you don't, input freezes and either a screamer plays (your own picture and sound) or the screen fades to black, until you open the map.

## Keybinds

Under **Settings → Controls → PvP Helper**:

| Action | Default |
|--------|---------|
| Schematic wheel (hold) | G |
| Schematic wheel editor | unbound |
| Next schematic wheel preset | unbound |
| Next schematic wheel group | unbound |

## Requirements

- Mindustry build 160.3 or newer.
- JDK 17 or newer to build it.

## Building

### Desktop (for local testing)

```sh
./gradlew jar
```

The jar is written to `build/libs/pvp-helperDesktop.jar`. Import it in Mindustry via **Mods → Import mod**, or copy it into `~/.local/share/Mindustry/mods/`. **This jar works on desktop only.**

### Desktop + Android

`./gradlew deploy` builds a jar that works on both platforms. It needs the Android SDK: set `ANDROID_HOME` and add a `build-tools/<version>` folder to your `PATH`.

You can also let GitHub Actions build it. Every push produces the cross-platform jar as a workflow artifact, and publishing a GitHub release attaches the jar to that release.

## Project layout

| Path | Purpose |
|------|---------|
| `mod.hjson` | Mod metadata: name, version, main class, `hidden` flag |
| `src/io/pproton/pvphelper/PvPHelper.java` | Mod entry point |
| `src/io/pproton/pvphelper/features/` | Minimap features and HUD positioning |
| `src/io/pproton/pvphelper/ui/` | Settings category, HUD editor |
| `src/io/pproton/pvphelper/wheel/` | Schematic wheel, its editor and pickers |
| `src/io/pproton/pvphelper/punish/` | Punishment Learning (Minimap Control) |
| `assets/bundles/bundle.properties` | All UI strings |
| `build.gradle.kts` | Build script (Mindustry `v160`, compile-only) |

## Development notes

- Mindustry and Arc dependencies must stay `compileOnly`, never `implementation`.
- The mod must never register content. Content would break the client-side guarantee.

## License

[GPL-3.0](LICENSE).

---

Based on [Anuken/MindustryJavaModTemplate](https://github.com/Anuken/MindustryJavaModTemplate).
