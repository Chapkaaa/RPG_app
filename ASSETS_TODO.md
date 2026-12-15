# Avatar assets to drop in later

The hero is a **layered avatar** (spec §4.4). Right now every layer is drawn procedurally in
`feature/hero/src/main/kotlin/app/liferpg/feature/hero/avatar/ProceduralLayers.kt`. Any PNG placed at
the paths below **replaces** the procedural layer for that item automatically: no code change, just
rebuild the APK.

No downloadable free set matched the brief (semi-realistic / semi-pixel, grounded "GTA V / RDR2"
proportions, cyberpunk tech-wear, separate layers on one shared canvas, and a licence that
allows modification). LPC/OpenGameArt character generators are chibi top-down RPG sprites under
CC-BY-SA/GPL. That is why placeholders are procedural (see DECISIONS.md).

## Canvas rules (every layer)

- **PNG, RGBA, transparent background**, sRGB.
- **512 × 1086 px** (the 100 × 212 unit grid × 5.12), all layers the **same size and alignment**.
- Character centred horizontally (x = 256). **Feet baseline at y = 1075 px** (unit 210). Top of hair
  at about y = 40 px.
- Neutral front-facing idle pose, arms slightly away from the body (the renderer adds breathing
  and blinking itself; do not bake shadows on the ground: the stage draws the platform).
- No outline glow baked in on clothes: neon trims are fine, but the dark theme draws the stage glow.
- Keep each file < 300 KB (the whole set ships inside the APK).

## Files

Path pattern: `feature/hero/src/main/assets/avatar/<slot>/<itemId>.png`

| Slot folder | Item id(s) used today | What it shows |
|---|---|---|
| `body/` | `body_base.png` | Skin, head, neck, hands. **No eyes** if you want the app's blink; otherwise include eyes and accept no blink. |
| `legs/` | `pants_cargo.png` | Tech-wear cargo trousers, knee pads. |
| `feet/` | `boots_runner.png` | Boots. |
| `torso/` | `jacket_techwear.png` | Jacket incl. sleeves. |
| `hair/` | `hair_undercut.png` | Hair only. |
| `head/` | *(empty slot)* | Headwear items from the wardrobe (Phase 6). |
| `face/` | *(empty slot)* | Glasses / masks from the wardrobe. |
| `accessory/` | *(empty slot)* | Watches, chains, bags. |
| `back/` | *(empty slot)* | Backpacks, capes, weapons on the back. |
| `aura/` | *(empty slot)* | Aura effects (full canvas, mostly transparent). |
| `background/` | *(empty slot)* | Backdrop behind the hero (full canvas, opaque allowed). |

### Wardrobe items (Phase 6): 35 files missing

Every item in `core/data/src/main/assets/wardrobe/catalog.json` is drawn procedurally today
(`WardrobeArt.kt`). Same canvas rules as above; one PNG per item replaces its drawer. `aura/` and
`background/` are full-canvas layers (background may be opaque). The asset pass of Phase 6 found no
set with a commercial-use licence that matches the art brief, so these are all still missing:

| File (under `feature/hero/src/main/assets/avatar/`) | Item | Rarity | Price | Gate |
|---|---|---|---|---|
| `torso/jacket_techwear.png` | Tech-wear jacket | Common | 0 CR (starter) | — |
| `legs/pants_cargo.png` | Cargo pants | Common | 0 CR (starter) | — |
| `feet/boots_runner.png` | Runner boots | Common | 0 CR (starter) | — |
| `head/cap_street.png` | Street cap | Common | 200 CR | — |
| `head/beanie_knit.png` | Knit beanie | Common | 250 CR | — |
| `head/headphones_neon.png` | Neon headphones | Rare | 800 CR | level 5 |
| `head/helmet_visor.png` | Visor helmet | Epic | 3000 CR | level 12 |
| `head/crown_neon.png` | Neon crown | Legendary | 0 CR | achievement `level_20` |
| `face/shades_black.png` | Black shades | Common | 300 CR | level 10 |
| `face/visor_cyan.png` | Cyan visor | Rare | 900 CR | level 10 |
| `face/mask_tech.png` | Tech mask | Rare | 1200 CR | level 11 |
| `face/hud_gold.png` | Gold HUD | Epic | 2800 CR | level 14 |
| `torso/hoodie_pink.png` | Plum hoodie | Common | 350 CR | — |
| `torso/vest_armor.png` | Armour vest | Rare | 1000 CR | level 4 |
| `torso/coat_long.png` | Long coat | Rare | 1400 CR | level 6 |
| `torso/jacket_chrome.png` | Chrome jacket | Epic | 3500 CR | level 12 |
| `torso/jacket_phoenix.png` | Phoenix jacket | Legendary | 0 CR | achievement `phoenix` |
| `legs/joggers_black.png` | Black joggers | Common | 200 CR | — |
| `legs/pants_tech_cyan.png` | Tech pants | Rare | 700 CR | level 3 |
| `feet/sneakers_neon.png` | Neon sneakers | Common | 300 CR | — |
| `feet/boots_mag.png` | Mag boots | Rare | 900 CR | level 5 |
| `accessory/watch_smart.png` | Smart watch | Common | 400 CR | level 10 |
| `accessory/bag_sling.png` | Sling bag | Rare | 800 CR | level 10 |
| `accessory/chain_gold.png` | Gold chain | Rare | 1100 CR | level 10 |
| `accessory/drone_buddy.png` | Drone buddy | Epic | 4000 CR | level 15 |
| `back/backpack_tech.png` | Tech backpack | Common | 400 CR | level 13 |
| `back/cape_violet.png` | Violet cape | Rare | 1500 CR | level 13 |
| `back/wings_holo.png` | Holo wings | Legendary | 0 CR | achievement `centurion` |
| `aura/aura_cyan.png` | Cyan aura | Rare | 1200 CR | level 16 |
| `aura/aura_sunset.png` | Sunset aura | Epic | 4500 CR | level 17 |
| `aura/aura_gold.png` | Golden aura | Legendary | 0 CR | achievement `balanced` |
| `background/bg_city.png` | Night city | Common | 350 CR | level 19 |
| `background/bg_sunset.png` | Sunset | Rare | 1000 CR | level 19 |
| `background/bg_grid.png` | Neon grid | Epic | 2500 CR | level 20 |
| `background/bg_legend.png` | Legend's halo | Legendary | 0 CR | achievement `half_year_hero` |

Rarity should read at a glance: Common plain fabrics, Rare one neon trim (cyan), Epic violet
emissive parts, Legendary gold + glow. Never copy a commercial game's items.

### Stat visual tiers (optional overlays)

Path: `feature/hero/src/main/assets/avatar/tier/<stat>_<tier>.png`, with stat ∈ `str int dis wlt wil`
and tier 1–5 (unlocked at stat level 5 / 10 / 15 / 20 / 25). One file per tier; the highest
reached tier is drawn on top of the outfit. Missing files fall back to the procedural overlay:

| Stat | Meaning of the tiers (procedural today) |
|---|---|
| `str` | broader shoulders, heavier sleeves; tier 4+ shoulder plates |
| `int` | HUD glasses → tinted visor → glowing visor → side HUD |
| `dis` | belt → straight tidy hem → chest strap; straighter posture |
| `wlt` | gold watch → chain → gold trims → earring |
| `wil` | glowing eyes from tier 2; aura from tier 3, stronger each tier |

## Licences

Every file you add must get a row in `CREDITS.md` **and** in the in-app Credits list
(`feature/settings/.../CreditsScreen.kt`): name, author, licence (prefer CC0 / CC-BY), source URL.
Never use assets extracted from commercial games.
