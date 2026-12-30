<div align="center">

# NexItems

[English](README.md) · [Русский](README.ru.md)

**Custom items, craftable relics, furniture, ores and resource pack generation for Paper.**

[![Build](https://github.com/twiks228/NexItems/actions/workflows/build.yml/badge.svg)](https://github.com/twiks228/NexItems/actions/workflows/build.yml)
![Java](https://img.shields.io/badge/JDK-21-187F86)
![Paper](https://img.shields.io/badge/Paper-1.21.4_API-3959A3)
![Version](https://img.shields.io/badge/version-1.1.0-7953BD)

[Download NexItems-1.1.0.jar](https://github.com/twiks228/NexItems/releases/download/v1.1.0/NexItems-1.1.0.jar) · [Releases](https://github.com/twiks228/NexItems/releases) · [YAML](src/main/resources) · [Issues](https://github.com/twiks228/NexItems/issues)

</div>

**Compatibility.** Targets Java 21. Startup verified on RiftCore 26.4.1 (Paper, Java 25). This smoke test does not cover all in-game behavior.

## Resource packs

The default endpoint http://127.0.0.1:8163/nexitems.zip is for local clients. For remote players set http.public-url to your HTTPS reverse proxy forwarding to that endpoint. Alternatively host the generated ZIP externally, disable http.enabled and keep send-on-join enabled. Use /ni reload then /ni download. For manually installed packs set manual-pack to true only if all clients have enabled it. Default models use vanilla icons until load confirmation. Auto format chooses 104 for 26.4.x and 46 for 1.21.4. Other versions require explicit configuration.

## Quick start

- /ni opens the catalog. /ni give Steve tide 1 grants a relic. Other IDs are ember, gale, dusk, reef, azure_ore, stool, dawnblade and aegis.
- /ni edit changes name color, relic timers, ability and recipe. Each occupied hotbar slot represents one vanilla ingredient. Click the crafting table twice to confirm. An empty hotbar disables crafting. Other changes apply immediately. Check before-editor.yml for the previous config.
- /ni emoji provides four clickable glyphs. /ni pack rebuilds textures and /ni reload reloads YAML. Send the updated pack again after changes.
- Add an items entry and textures/<id>.png. Optional Blockbench Java item JSON goes in models/<id>.json with texture nexitems:item/<id>. Native .bbmodel and animations are unsupported.
- Decor uses vanilla collision and ItemDisplay. The stool is decorative. Ore generation is opt-in via ore.enabled in new overworld chunks. Mine with Silk Touch for ore or a suitable pickaxe for a tide relic.
- J2KPerms nodes are nexitems.catalog, nexitems.use, nexitems.emoji, nexitems.give, nexitems.edit and nexitems.admin. The optional permission field gates relic activation and placement. Mayak exposes the catalog in /settings.
- Test pack acceptance, decline, crafting, mining, chunk reload and region controls before production.



## Add a relic

Merge leap into the existing items section. Save a square PNG as textures/leap.png. Run /ni reload, wait for the build and request /ni download. Grant the item with /ni give Steve leap 1. Right-click with the main hand to activate.

```yaml
items:
  leap:
    kind: relic
    base: PAPER
    name-en: '&aRabbit Charm'
    name-ru: '&aОберег прыжка'
    effect: jump_boost
    seconds: 12
    cooldown: 45
    recipe: [RABBIT_FOOT, EMERALD]
```

| ID | Use |
|---|---|
| tide, ember | Water breathing and fire resistance |
| gale, dusk | Speed and night vision |
| reef, stool, azure_ore | Tiles, stool and ore |
| dawnblade, aegis | Sword and chestplate |

The embedded HTTP endpoint serves /nexitems.zip only. For LAN use set http.bind and http.public-url to your server’s local address. Optional http.allowed-ip-prefix filters by textual address prefix such as 192.168.1. for a home /24. Configure firewall rules as well. Use /ni help for available commands. PacketEvents is not required.

## Build from source

Extract the entire project including .mvn. Install JDK 21 or newer. The first build requires internet access. On Windows double-click build.cmd or run the wrapper from the directory containing pom.xml.

| Windows PowerShell | Linux / macOS |
| --- | --- |
| `.\mvnw.cmd clean package` | `sh ./mvnw clean package` |

The JAR is written to target. Files in src/main/resources supply defaults for new installations. Edit the working YAML under plugins on your server.
