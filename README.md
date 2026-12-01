# KubeJS Recipe Studio

[English](README.md) | [中文](README_zh.md)

A NeoForge 1.21.1 client helper for editing KubeJS recipes visually and generating native `event.custom({...})` scripts. It copies the same kinds of values shown by `/kubejs hand`.

## Requirements

- Minecraft 1.21.1 (NeoForge)
- JEI
- LDLib2 2.2.48 or later (client, used to draw the workshop UI)
- KubeJS (needed to generate and apply scripts)

## Features

- Visual editors for many tech and magic mod recipe types
- Generates native `event.custom` recipes without calling addon APIs
- Stages recipes, inserts them into `kubejs/server_scripts`, and can reload in singleplayer
- AE-style recipe tree for browsing dependencies and inspecting effective recipes
- Restores drafts without losing item components, chances, or machine parameters

## Supported mods

Native `event.custom` editors (158 types) are available for:

- Create and Create: Diesel Generators
- Mekanism
- Applied Energistics 2 and AE2 Crystal Science
- Eidolon Repraised
- Immersive Engineering
- PneumaticCraft
- Modern Industrialization
- LTX Industries
- Botania Revived
- Optional: mi add / MMCR (71 machines)

Lychee recipes still require LycheeJS. Coverage and exclusions are listed in [docs/recipe-type-audit-1.21.1.md](docs/recipe-type-audit-1.21.1.md).

Existing saved scripts are not rewritten automatically. Restore a draft and generate it again to use the native format.

## Usage

1. Open an inventory, a container, the JEI ingredient list, or a JEI recipe view.
2. Press the **打开配方编辑器** key (default **K**, change it in Controls).
3. Choose a recipe type, then click JEI ingredients to fill input and output slots.
4. Click **生成并暂存** or press **Ctrl+Enter** to stage the recipe.
5. Use **插入到脚本…** to write staged code into a file under `kubejs/server_scripts`.
6. In singleplayer, click **重载脚本与配方** to run `/reload`. On a server, install the script there and have an admin reload it.

Useful controls:

- Scroll to change item counts. Over a fluid, scroll adjusts mB (Shift for 100, Ctrl for 1000).
- Shift+scroll sets consume or output chance where the recipe supports it.
- **配方树** opens an AE-style material graph. Precise “added or changed” filtering works in singleplayer; it is not synced to remote servers yet.

Staging, favorites, UI scale, and insert position are remembered in the config folder.

## Build

Use JDK 21 and run:

```bash
./gradlew build
```

The jar is written to `build/libs/`. Close the game before replacing an installed jar.

## License

GNU Affero General Public License v3.0. See [LICENSE](LICENSE).
