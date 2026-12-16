# ControlCraft (Fabric 26.2)

ControlCraft is a full-featured client-side customization suite for **Minecraft 26.2 (Fabric)** with a cohesive dark-mode dashboard, live Pause Menu visual preview, unlimited custom Kits with a Minecraft-style inventory editor, and a visual Keybind Conflict Sequence manager.

## Highlights

- **Unified ControlCraft Dashboard**: Collapsible icon sidebar, top search bar across all settings, live Overview cards, and responsive layout across GUI scales.
- **Pause Menu Customization**: Split-pane live Pause Menu preview alongside element cards with visibility toggles, custom ordering, compact spacing, and instant reset.
- **Unlimited Custom Kits & Visual Editor**: Searchable, sortable, filterable Kit cards with categories, favorites, custom item icons, JSON import/export, and an interactive Minecraft inventory grid editor with drag/swap and hover tooltips.
- **Quick Kit Switching & Overlay**: Press `R` for quick switching (Last Used, Cycle, Next, Previous, or Specific Kit) or `K` to open the quick visual Kit selection overlay, with animated HUD notifications.
- **Advanced Keybind Control Center**: Filterable keybind cards (`All`, `Unassigned`, `Conflicting`, `Sequenced`, `Recently Changed`), conflict badges, and a visual timeline Sequence Editor with custom delays, repeat modes, and sequence preview.

## Building via GitHub Actions

1. Upload all files (including `.github/workflows/build.yml`) to your GitHub repository root.
2. Open the **Actions** tab and wait for **Build ControlCraft Mod** to finish.
3. Download the `controlcraft-fabric-26.2` artifact containing the compiled `.jar`.

## Building Locally

Requires **Java 25** and **Gradle 9.5+**:

```bash
gradle build
```

## Installation

1. Install **Fabric Loader 0.19.5+** for **Minecraft 26.2**.
2. Install **Fabric API `0.161.2+26.2`** or newer.
3. Place the compiled `.jar` in `.minecraft/mods/`.
