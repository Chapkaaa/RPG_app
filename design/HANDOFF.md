# HANDOFF: build the `core:design` Compose module (Life RPG)

This file is self-contained. Everything needed to build the module is below; the other files in the zip are visual references only (open any `preview.html` in a browser to see a component). Where this file and a preview disagree, **this file wins**.

**App:** Life RPG, a single-user, gamified life-management Android app (Kotlin, Jetpack Compose). A game hero stands in the centre of the home screen ("Hub"), surrounded by six tiles: Notes, Tasks, Habits, Finance, Crypto (external-app launcher), Stats & Settings. Used daily, quickly, one-handed. Reference device: Samsung Galaxy S21, 6.2", 1080×2400 (about 360 × 800 dp).
**Look:** "light cyberpunk / tech-wear, 22nd century" in Miami Vice sunset colours. Calm and legible first. Gradient and glow are accents (hero stage, primary actions, progress, selected states); most surfaces are quiet panels. Max one strong glow per screen region. Chamfered (cut) corners are the signature shape.
**Languages:** English and Ukrainian (Ukrainian strings run 15–25% longer). LTR only.

---

## 0. Build checklist (what `core:design` must contain)

1. `LifeRpgTheme(darkTheme: Boolean = isSystemInDarkTheme(), content)`: two themes, **Dark = "Miami Night"** (default look) and **Light = "Miami Day"**; also offer a "follow system" setting at app level.
2. Token objects exposed through `CompositionLocal`s: `LrColors`, `LrTypography`, `LrShapes`, `LrSpacing`, `LrMotion`. **No raw hex in feature code**; colours exist once, here.
3. A Material 3 `ColorScheme` mapping so stock components look right (section 9), but prefer the custom components below.
4. `ChamferShape(topLeft, topRight, bottomRight, bottomLeft)` custom `Shape` plus `Modifier.glow(...)`, `Modifier.hudBrackets(...)`, `Modifier.neonBorder(...)`.
5. All 17 components in section 8 as composables with `@Preview` for dark and light (and a 130% font-scale preview for text-heavy ones).
6. Bundled fonts as resources (section 3), Cyrillic verified (і ї є ґ in every style).
7. Hidden debug-only **Design Gallery** screen (Settings → About tapped 7 times) that renders every token and component in the current theme.
8. `design-tokens.json` exported from the same source (use `project/tokens.json` as the seed; keep names identical).
9. A unit test that checks contrast pairs (section 10) and fails the build if a body-text pair drops below 4.5:1.

---

## 1. Colour tokens (both themes, hex inline)

Hex is `#RRGGBB` or `#RRGGBBAA` (alpha last, CSS order; in Compose write `Color(0xAARRGGBB)`, so `#ff2e934d` becomes `Color(0x4DFF2E93)`).

| Token | Dark: Miami Night | Light: Miami Day | Use |
|---|---|---|---|
| `bg` | `#0b0614` | `#fff4ec` | App background (deep violet-black / warm sand). Ground for every screen; all text tokens below are checked on it. |
| `surface` | `#140b24` | `#ffffff` | Cards, hub tiles, list rows. Default ground for body text and coloured text. |
| `surface-2` | `#1e1136` | `#ffe9dc` | Raised cards, sheets, inputs. Put important coloured text on surface or bg in the light theme (some pairs drop to ~4.3:1 here); text and text-muted are safe. |
| `surface-3` | `#2a1a4a` | `#ffd9c4` | Pressed and selected surface. Use text or text-muted on it, not coloured text. |
| `outline` | `#3a2a5c` | `#e8c9b5` | 1 dp hairlines and card borders. Decorative; not a text colour. Needs a 3:1 border (use secondary) wherever a border alone marks a control. |
| `text` | `#f5eeff` | `#1b0f2e` | Primary text on bg, surface, surface-2, surface-3. |
| `text-muted` | `#a99bc4` | `#6b5a82` | Secondary text and captions on bg, surface, surface-2, surface-3 (6.1:1 or better dark; 4.7:1 or better light). |
| `text-faint` | `#6f6288` | `#a396b8` | Disabled and hint states only (about 3.5:1 dark, 2.6:1 light). Never body text; disabled controls are exempt from contrast rules, so pair with a lock icon or label. |
| `primary` | `#ff2e93` | `#cc0f68` | Hot magenta: main actions, selected states, Habits tile accent. As text on bg and surface (5.5:1 dark, 5.1:1 light). Light value is darkened for text contrast. |
| `secondary` | `#22e5f0` | `#00758a` | Electric cyan: info, links, focus ring, outlined buttons, Notes tile accent. Text on bg and surface in both themes. |
| `accent` | `#ff8a3d` | `#bf4a00` | Sunset orange: highlights, streak fire, Stats tile accent, gradient end. Text on bg and surface; on surface-2 in light it is 4.3:1, so use surface or bg there. |
| `gold` | `#ffd166` | `#8a5e00` | Credits, currency and legendary rarity as TEXT. In light theme use gold-fill for fills and icons, never gold for fills. |
| `gold-fill` | `#ffd166` | `#e0a400` | Gold as a fill or icon colour (coin icons, legendary border, miami gradient end). Never text in the light theme (2.2:1 on white). |
| `success` | `#3df5a8` | `#087a55` | Done, positive money, HP high, Finance tile accent. Always paired with a check icon or the word. |
| `warning` | `#ffb020` | `#8a5200` | Caution and HP mid. Text on bg and surface. |
| `danger` | `#ff4d6d` | `#c41f44` | Relapse, negative, HP low. Never for ordinary expenses. Always paired with an icon or word. |
| `violet` | `#7b2fff` | `#6a1fe0` | Gradient mid-tone, epic rarity, Crypto tile accent. Dark value is 3.5:1 on bg: use for borders, icons and fills only, never body text in the dark theme. |
| `on-primary` | `#0b0614` | `#ffffff` | Text and icons on primary, on the sunset gradient and on accent fills (5.8 to 8.5:1 dark; 5.5:1 light). |
| `stat-str` | `#ff4d6d` | `#c41f44` | Strength: bars, chips, chart series. Always with the fist/dumbbell icon or the STR label. |
| `stat-int` | `#22e5f0` | `#00758a` | Intellect: bars, chips, chart series. Always with the brain/chip icon or the INT label. |
| `stat-dis` | `#ffd166` | `#8a5e00` | Discipline: bars, chips, chart series. Always with the shield icon or the DIS label. |
| `stat-wlt` | `#3df5a8` | `#087a55` | Wealth: bars, chips, chart series. Always with the coin-stack icon or the WLT label. |
| `stat-wil` | `#b14dff` | `#7b1fd0` | Willpower: bars, chips, chart series. Always with the flame/eye icon or the WIL label. |
| `horizon-top` | `#1e1136` | `#ffe9dc` | Hero stage sky, top stop of the horizon gradient. Decorative; no text sits directly on it. |
| `horizon-mid` | `#4b1a6b` | `#ffc9a8` | Hero stage sky, middle stop. |
| `horizon-glow` | `#ff2e93` | `#ff9bb8` | Hero stage sky, glow at the horizon line. Use at low opacity in dark. |
| `gridline` | `#3a2a5c66` | `#e8c9b566` | Chart gridlines (outline at 40%) and the faint horizon grid. Decorative only. |
| `scrim` | `#0b0614b3` | `#1b0f2e66` | Dim layer behind dialogs, sheets and the level-up overlay. |
| `glow-primary` | `#ff2e934d` | `#cc0f6840` | Outer glow (blur 12 to 20 dp, 30% alpha) on active primary elements. Dark: neon glow; light: soft warm shadow in the same hue. Max one strong glow per screen region. |
| `glow-secondary` | `#22e5f04d` | `#00758a40` | Glow for focus, selected and Notes elements. |
| `glow-accent` | `#ff8a3d4d` | `#bf4a0040` | Glow for streak fire and Stats elements. |
| `glow-success` | `#3df5a84d` | `#087a5540` | Glow for completed and Finance elements. |
| `glow-gold` | `#ffd1664d` | `#e0a40059` | Glow for Tasks tile and legendary shimmer. |
| `glow-danger` | `#ff4d6d4d` | `#c41f4440` | Glow for relapse confirmation only; no celebratory animation. |
| `focus-ring` | `{secondary}` | `{secondary}` | Solid 2 dp focus ring on every control. Cyan holds at least 4.6:1 on bg, surface and surface-2 in both themes. |

### 1.1 Gradients (Compose `Brush`)

| Name | Stops | Direction | Use |
|---|---|---|---|
| `sunset` | `primary` → `accent` | 135° (top-left → bottom-right) | filled primary buttons, hero sky accent, XP bar head, quit-counter text clip, level badge ring |
| `neon-night` | `violet` → `secondary` | 135° | secondary highlights, charts, active/selected borders |
| `miami` | `primary` → `accent` → `gold-fill` | 90° (left → right) | **rare**: level-up and legendary moments only |
| `horizon` | `horizon-top` 0% → `horizon-mid` 62% → `horizon-glow` 100% | 180° (top → bottom) | hero stage sky. Dark glow stop is used at low opacity at the horizon line |

Rules: gradients never run behind body text; light-theme gradients are the same stops using the light token values (they are already less saturated). In Compose use `Brush.linearGradient(colors, start = Offset.Zero, end = Offset(w, h))` for 135° and `Brush.verticalGradient` / `Brush.horizontalGradient` for the others.

### 1.2 Semantic mapping

- **Stats** (always colour + icon + 3-letter label, never colour alone): STR `stat-str`, INT `stat-int`, DIS `stat-dis`, WLT `stat-wlt`, WIL `stat-wil`. Same colour everywhere (bars, chips, charts, widgets).
- **Rarity:** common `text-muted`, rare `secondary`, epic `violet` (border/dot; word stays `text`), legendary `gold-fill` border with `gold` text and a subtle animated shimmer.
- **HP:** `success` above 70, `warning` 30–70, `danger` below 30.
- **Money:** income `success`, expense `text` (not red; red means relapse or danger), transfer `secondary`.
- **Module accents (hub tiles):** Notes `secondary`, Tasks `gold`, Habits `primary`, Finance `success`, Crypto `violet`, Stats `accent`.

---

## 2. Contrast rules

- Body text 4.5:1 and large text, icons and control borders 3:1, on the surface they sit on, **in both themes**.
- Dark: `text-faint` (about 3.5:1) and `violet` (3.5:1 on `bg`) are for borders, icons and disabled/decorative elements, **never body text**.
- Light: `text-faint` (about 2.6:1) is for disabled content only. Coloured text on `surface-2` can drop to about 4.3:1, so put important coloured text on `surface` or `bg`, or use `text`.
- `gold` in light (`#8a5e00`) is for text; `gold-fill` (`#e0a400`) is for fills and icons, never text.
- `on-primary` is the text/icon colour on `primary`, on the `sunset` gradient and on `accent` fills.
- Focus ring: solid 2 dp `focus-ring` (= `secondary`), at least 4.6:1 on `bg`, `surface`, `surface-2` in both themes.

---

## 3. Typography

All fonts are open-licence (OFL) and **bundled** in the app (`res/font/`, no network, no downloadable fonts).

| Family key | Font | Weights | Use |
|---|---|---|---|
| `display` | **Chakra Petch** (Latin) + **Exo 2** (Cyrillic) | 500 / 600 / 700 | headings, tile labels, buttons, display |
| `sans` | **Inter** | 400 / 500 / 600 | body and UI. Covers Ukrainian |
| `mono` | **JetBrains Mono** (tabular figures) | 400 / 500 / 700 | every counter and readout: streaks, money, XP, level |

### 3.1 The Cyrillic font decision (needs the owner's final OK)

**Problem:** Chakra Petch has **no Cyrillic glyphs**. Ukrainian display text (tile labels like "ЗАВДАННЯ", headings, buttons) would silently fall back to a system font and look wrong. Inter and JetBrains Mono both cover Ukrainian (і ї є ґ).

**Decision to implement (provisional default, confirm with the owner):** use **Exo 2** (OFL, Cyrillic, techy look) as the display font whenever the text is Cyrillic.
- Build `displayFamily` as: Chakra Petch for Latin text, Exo 2 for Cyrillic. Compose `FontFamily` does **not** do per-glyph fallback across your own fonts, so choose per locale: `if (locale.language in setOf("uk", "ru", "be", "bg")) Exo2 else ChakraPetch`, resolved once in `LrTypography` from `LocalConfiguration` / `LocalContext`.
- For user-generated strings of unknown script (note titles, tags) provide a small helper `displayFamilyFor(text)` that returns Exo 2 if the string contains any char in `Ѐ..ӿ`, otherwise Chakra Petch.
- Keep the same weights (500/600/700), sizes, tracking and UPPERCASE rules so the two fonts are interchangeable. Check that Exo 2 UPPERCASE with +0.08em tracking still looks balanced next to Chakra Petch; adjust only in `LrTypography`, nowhere else.
- Alternatives if the owner dislikes Exo 2: use a single Cyrillic-capable display font for every language (consistency), or use Inter 600 for Cyrillic headings. It is a one-place change (`displayFamily`).

### 3.2 Type scale

Sizes are `sp`. Font scaling must work to **130%** without breaking the Hub layout.

| Style | Family | Size / line height | Weight | Tracking | Use |
|---|---|---|---|---|---|
| `display` | display | 32px / 36px | 700 | 0 | Level-up and achievement moments, hero name. |
| `h1` | display | 24px / 28px | 700 | 0 | Screen titles. |
| `h2` | display | 20px / 24px | 600 | 0 | Section titles and sheet titles. |
| `h3` | display | 17px / 22px | 600 | 0 | Card titles and list-item names. |
| `label` | display | 12px / 16px | 600 | 0.08em | Tile labels and tiny section tags. Set UPPERCASE in code; tracking +0.08em. |
| `body` | sans | 15px / 22px | 400 | 0 | Body copy, notes, list text. Inter covers Ukrainian (і ї є ґ). |
| `body-small` | sans | 13px / 18px | 400 | 0 | Captions, helper text, metadata. |
| `counter-xl` | mono | 40px / 44px | 500 | 0 | Quit counter and level number. Tabular figures. |
| `counter` | mono | 20px / 24px | 500 | 0 | Streaks, money, XP, tile mini-summaries. Tabular figures. |

Extra rules: `label` and tile labels are **UPPERCASE** (apply `.uppercase()` in the composable; Ukrainian uppercase is fine). Counters use tabular figures (`fontFeatureSettings = "tnum"`). Button labels use Chakra/Exo 600 at 14 sp, UPPERCASE, +0.08em. Chip text is Inter 500 13/18.

---

## 4. Spacing, touch targets

| Token | Value | Use |
|---|---|---|
| `space-4` | `4px` | Icon-to-label gap, tight chip padding. |
| `space-8` | `8px` | Gap inside a component; gap between chips. |
| `space-12` | `12px` | Card padding on small cards; gap between list rows. |
| `space-16` | `16px` | Screen horizontal padding; default card padding. |
| `space-24` | `24px` | Gap between sections. |
| `space-32` | `32px` | Gap between major blocks; hero stage inset. |
| `touch-min` | `48px` | Minimum touch target height and width. |

Screen horizontal padding is 16 dp. Minimum touch target 48 dp × 48 dp for everything tappable (a 32 dp chip still needs a 48 dp hit area: use `minimumInteractiveComponentSize()` or `Modifier.sizeIn(minHeight = 48.dp)` on the clickable wrapper).

---

## 5. Corner cuts (the signature shape) and which component cuts which corner

The `radius` tokens are **cut sizes**, not rounded radii. A cut replaces a corner with a straight diagonal of that many dp on each edge.

| Token | Value | Use |
|---|---|---|
| `cut-sm` | `10px` | Chips, inputs, buttons: cut on the corners named in the README. |
| `cut-md` | `12px` | Buttons, list items, toasts. |
| `cut-lg` | `14px` | Hub tiles, hero sheet, bottom sheets, dialogs. |
| `round` | `50%` | Finance circles, avatars, level badge. The only fully round shape. |

Plus the explicit small cuts used by sub-parts: **bar ends 4 dp**, **chip right corners 6 dp**, **checkbox/toggle/number-pad key corners 6/8 dp**, **heat-strip cell 3 dp**.

### 5.1 Cut map (per component type; keep consistent)

| Component | Cut corners | Size |
|---|---|---|
| Hub tile | top-left + bottom-right | `cut-lg` 14 |
| Button (primary, secondary, danger) | bottom-right | `cut-md` 12 |
| Icon button | bottom-right | `cut-sm` 10 |
| FAB | top-left + bottom-right | `cut-md` 12 |
| Chip / tag | both **right** corners (top-right + bottom-right) | 6 |
| Input / search field | bottom-right | `cut-sm` 10 |
| Bottom sheet / dialog / toast / toolbar | **top-left only** | `cut-lg` 14 |
| List row | top-left + bottom-right | `cut-sm` 10 |
| Achievement card, quit-counter card | top-left + bottom-right | `cut-lg` 14 |
| Progress bar | top-right + bottom-left | 4 |
| Checkbox box, toggle, segmented control, number-pad key | top-right + bottom-left (checkbox, toggle, key); top-right only (segmented) | 6 (checkbox) / 8 (toggle, key) / 10 (segmented) |
| Finance circle, avatar, level badge | none, fully round | `round` 50% |
| Hero stage | none (rectangular); HUD brackets instead | brackets 14 |
| Android widget (Glance) | cannot chamfer: use corner radii 4 / 4 / 14 / 4 dp | n/a |

### 5.2 How to build it in Compose

- `class ChamferShape(val tl: Dp = 0.dp, val tr: Dp = 0.dp, val br: Dp = 0.dp, val bl: Dp = 0.dp) : Shape` returning `Outline.Generic(Path)` with the eight-point polygon (top edge from `tl` to `width - tr`, diagonal to `(width, tr)`, down to `(width, height - br)`, diagonal to `(width - br, height)`, left to `bl`, diagonal to `(0, height - bl)`, up to `(0, tl)`, close). Convert Dp with `density`.
- **Border on a chamfered shape:** use `Modifier.neonBorder(shape, width, brush)`: `clip(shape)` then `drawOutline(outline, brush, style = Stroke(width * 2))` (the outer half is clipped, leaving an inner border of `width`). A plain `Modifier.border(shape)` also works with a custom `Shape`, but gradient borders are simpler with the draw approach.
- **Glow:** `Modifier.glow(color, blur = 16.dp, shape)`. Cheapest, API 28+: `Modifier.shadow(elevation = blur, shape = shape, ambientColor = color, spotColor = color)`. Alternative: `drawBehind` with a `Paint` using `setShadowLayer` or a blurred copy (`Modifier.blur` needs API 31). Do not use glow inside long `LazyColumn` items.
- **HUD corner brackets:** `Modifier.hudBrackets(color = secondary, size = 14.dp, stroke = 1.5.dp)`; draw an L at top-left and one at bottom-right, inset 6 dp. Max two ornaments per screen.

---

## 6. Elevation = glow, strokes, motion

### 6.1 Strokes

| Token | Value | Use |
|---|---|---|
| `stroke-hairline` | `1px` | Card and tile borders in outline. |
| `stroke-active` | `1.5px` | Active, selected or focus borders in secondary or a gradient. |
| `stroke-icon` | `1.75px` | Icon stroke, rounded joins. |

Icons are line icons, 24 dp grid, **1.75 dp** stroke, round joins, angular terminals where possible. Use Phosphor or Lucide (licence-compatible). Module icons: Notes (document and pen), Tasks (check-square), Habits (flame or loop), Finance (wallet or coin), Crypto (hex or chain link), Stats (radar or bars) plus a gear for Settings. Stat icons: STR fist/dumbbell, INT brain/chip, DIS shield/anchor, WLT coin stack, WIL flame/eye. Tile icons are drawn with a faint duotone fill in the module accent colour. Every icon-only control needs a content description. The previews use placeholder icons (`project/components/bundle.js`, `LifeRpg.icons`) with these same names; replace them.

### 6.2 Glow and shadow

**Dark theme: glow, not shadow.** On active elements use the glow colour of the element's own accent, blur 12–20 dp, about 30% alpha (the `glow-*` colour tokens already include alpha). **Light theme: soft warm drop shadows** (`elev-1` cards/tiles, `elev-2` sheets/dialogs/toasts); the `glow-*` light values are warm tints at about 25% alpha for selected accents.

| Token | Dark | Light | Use |
|---|---|---|---|
| `elev-1` | `none` | `0 2px 8px #8a3b1a1f` | Cards and tiles at rest. |
| `elev-2` | `none` | `0 8px 24px #8a3b1a2e` | Bottom sheets, dialogs, toasts. |

Glow colour tokens: `glow-primary`, `glow-secondary`, `glow-accent`, `glow-success`, `glow-gold`, `glow-danger` (listed in section 1). Keep glows off lists with many items.

### 6.3 Durations and easing

| Token | Value | Use |
|---|---|---|
| `dur-micro` | `120ms` | Check pop, press feedback. |
| `dur-standard` | `220ms` | Most transitions, sheet open, chip select. |
| `dur-emphasis` | `360ms` | Level-up, achievement unlock, drag drop settle. |

Easing: standard = decelerate (`CubicBezierEasing(0f, 0f, 0.2f, 1f)`); emphasised (level-ups, drop settle) = `CubicBezierEasing(0.2f, 0f, 0f, 1.2f)` (slight overshoot).

### 6.4 Motion and haptics rules

- Idle: hero breathing/blink, platform-ring slow pulse (loop **6 s or less**). **Pause** all idle animation when the app is backgrounded and when battery saver is on (`PowerManager.isPowerSaveMode`).
- Feedback: check-off = pop + short haptic; drag start = lift + glow + light haptic; drop = settle (`dur-emphasis`) + confirm haptic; **relapse = one heavy, non-celebratory haptic, no playful animation**; level-up / achievement = burst once.
- Haptics (suggested): short = `HapticFeedbackType.TextHandleMove` or `VibrationEffect.EFFECT_TICK`; confirm = `HapticFeedbackConstants.CONFIRM` (API 30+, else `LongPress`); heavy = `VibrationEffect.EFFECT_HEAVY_CLICK` (API 29+).
- **Reduce motion:** when the system animator scale is 0 (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`) replace motion with fades. Expose it as `LrMotion.reduced`.

---

## 7. Layout of the Hub screen

3-column composition, padding 16, gap 8, reference size 360 × 640 dp content area.
- Column widths `1fr 1.3fr 1fr`; three rows of equal height.
- Left column: Notes (row 1), Tasks (row 2). Centre column: **hero stage spanning rows 1–2**. Right column: Habits (row 1), Finance (row 2).
- Bottom row (row 3): Crypto (spans columns 1–2), Stats & Settings (column 3).
- The hero ring is the screen's single strong glow; on this screen a tile that "has something to do" uses its **border in the module colour** instead of a glow, and at most one tile at a time may also glow.
- Everything tappable is at least 48 dp; the bottom row sits in the thumb zone. Test at 130% font scale (labels wrap, never clip).

---

## 8. Components (all 17)

Notation: **Corners** = which corners are chamfered; **Tokens** = colour/spacing tokens from this file; states are default / pressed / disabled / focused / error unless noted. Every component is built in both themes.

### 8.1 HeroStage
- **Purpose:** centre of the Hub: the hero standing on a holographic platform in front of a sunset horizon.
- **Size:** fills the centre column (1.3fr wide, 2 rows tall); preview 320 × 360 dp. Level badge 52 dp circle (2 dp `primary` border, mono 20 sp number); HP and XP bars 10 dp tall; platform ring about 188 × 44 dp ellipse (1.5 dp `secondary` outline) with a smaller inner ring (148 × 32, `primary`, 80% alpha); avatar slot about 92 × 180 dp; title plate bottom-centre.
- **Corners:** none (rectangular, 1 dp `outline` border) with two HUD brackets (top-left, bottom-right).
- **Layers:** `horizon` gradient sky → faint perspective grid in `gridline` (bottom 46%, 32 dp × 22 dp cells, tilted) → vignette (`scrim` radial at edges) → ring(s) → avatar → top HUD (badge + HP/XP) → title plate (`scrim` bg, `label` style, `text`). No text sits directly on the gradient.
- **States:** idle (breathing, ring pulse, ≤6 s loop); paused (background / battery saver / reduce motion: static); error: none.
- **Tokens:** `horizon-top/mid/glow`, `gridline`, `scrim`, `secondary`, `primary`, `glow-secondary`, `success/warning/danger` (HP), `sunset` (XP), `text`, `outline`.
- **Compose:** `Box` + `drawBehind` layers; grid via `Canvas` lines (skip scanlines if low-end). Avatar slot is a lambda `avatar: @Composable () -> Unit`. HP colour from the HP rule. Animate with `rememberInfiniteTransition`, gated by `LrMotion.reduced` and a lifecycle-aware pause.

### 8.2 HubTile
- **Purpose:** entry point to a module with a live mini-summary.
- **Size:** fills its grid cell; min height 96 dp (104 in the 3-up preview); padding 12; icon 24 dp; gap 8.
- **Corners:** top-left + bottom-right, 14.
- **Content:** duotone line icon in the module accent colour; caps `label` (12/16, Chakra/Exo 600, +0.08em, uppercase); summary in mono 14/18 `text-muted` (counts, balance, streak, "open app" for Crypto).
- **States:** default (`surface`, 1 dp `outline`); "has something to do" (border = module colour + `glow-*` edge glow in dark); pressed (`surface-3`); disabled (`text-faint`); focused (2 dp `focus-ring`). Label text never clips: wrap or grow.
- **Tokens:** `surface`, `surface-3`, `outline`, `text`, `text-muted`, module accent colour, `glow-*`, `cut-lg`.
- **Compose:** a `Surface` with `ChamferShape(tl = 14.dp, br = 14.dp)`, `neonBorder`, `Modifier.clickable` with a custom indication. Crypto tile launches an external app via `Intent`; it never shows a balance it cannot verify.

### 8.3 HubScreen (composition, not a component)
- **Purpose:** the Hub layout of section 7. Build from `HeroStage` and `HubTile`. No extra tokens.

### 8.4 Buttons (Primary, Secondary, Tertiary, Danger, FAB, Icon button)
- **Purpose:** actions.
- **Size:** height 48 dp minimum, width at least 48 dp, horizontal padding 20 dp, icon 18 dp + gap 8; label 14 sp Chakra/Exo 600 UPPERCASE +0.08em. FAB 56 × 56 dp. Icon button 48 × 48 dp.
- **Corners:** buttons bottom-right 12; icon button bottom-right 10; FAB top-left + bottom-right 12; tertiary none.
- **Variants:**
  - **Primary:** `sunset` gradient fill, label/icon `on-primary`; glow `glow-primary` (dark) when it is the one primary action.
  - **Secondary:** 1 dp `secondary` border on `bg`, label `secondary`.
  - **Tertiary:** text only, `secondary`, underlined.
  - **Danger:** 1 dp `danger` border on `bg`, label `danger`, with icon or word; destructive actions require a confirm step.
  - **Icon button:** `surface-2` fill, `outline` border, icon `text`; content description required.
- **States:** pressed = fill darkened (about 18%) and scale 0.98 over `dur-micro`; disabled = `text-faint` on `surface-2`, border `outline`, no glow; focused = solid 2 dp `focus-ring` border; error = border `danger` plus helper text with an icon.
- **Tokens:** `sunset`, `on-primary`, `secondary`, `danger`, `bg`, `surface-2`, `outline`, `focus-ring`, `text-faint`, `glow-primary`, `touch-min`, `cut-md`, `cut-sm`.
- **Compose:** wrap `Button`-like `Box` with `ChamferShape`, `Modifier.clickable(role = Role.Button)`; label text grows the button horizontally (no fixed width).

### 8.5 Progress (XP bar, HP bar, stat bar, ring, streak flame)
- **Purpose:** show XP, HP, stats, budgets, streaks.
- **Size:** bars 10 dp tall (6 dp inside widgets/hero HUD), ends cut 4 dp (top-right + bottom-left); ring 72 dp outer / 56 dp inner (finance circles use 76 / 62); flame icon 32 dp with mono 20/24 count.
- **Variants:** XP = `sunset` fill with segmented ticks every 10% (2 dp gaps in `bg`) on a `surface-3` track; HP = HP rule colour; stat bar = the stat colour, always with its icon and 3-letter label; ring = conic sweep (`success` under budget, `warning` near limit) on `surface-3`, percentage/amount in mono; flame = `accent`.
- **States:** value changes animate with `dur-standard` (jump when reduced motion); disabled none.
- **Tokens:** `sunset`, `surface-3`, `success`, `warning`, `danger`, `stat-*`, `accent`, `text`, `bg`.
- **Compose:** `Canvas` + `ChamferShape(tr = 4, bl = 4)` clip; ring via `drawArc(useCenter = false, style = Stroke(...))` with `StrokeCap.Butt`.

### 8.6 Chips (tag, filter, rarity)
- **Purpose:** labels and filters.
- **Size:** visual height 32 dp (hit area 48), horizontal padding 12, text Inter 500 13/18; colour dot 8 dp; gap 6.
- **Corners:** both right corners, 6.
- **Variants:** tag = `surface` fill, `outline` border, colour dot; filter = selected has a 1.5 dp `secondary` border, `surface-3` fill and a check icon, unselected has `outline`; rarity = border in the rarity colour plus the rarity word (legendary adds `glow-gold` and shimmer).
- **States:** pressed `surface-3`; disabled `text-faint`; focused 2 dp `focus-ring`.
- **Tokens:** `surface`, `surface-3`, `outline`, `secondary`, `violet`, `gold`, `gold-fill`, `text`, `text-muted`, `glow-gold`.
- **Compose:** `ChamferShape(tr = 6.dp, br = 6.dp)`; allow two lines for long Ukrainian tag names.

### 8.7 ListItems (habit row, task row, note row, transaction row, achievement card)
- **Purpose:** rows that fill each module.
- **Size:** row min height 56 dp, padding 8 × 12, gap 12, name `h3` (17/22 display) or 15 sp for subtasks, metadata `body-small` `text-muted`; heat strip: 7 cells of 10 × 18 dp, 3 dp gap, 3 dp bottom-right cut; subtask indent 24 dp with a 1.5 dp `outline` connector; achievement card 148 × 128 dp.
- **Corners:** rows top-left + bottom-right 10; achievement card top-left + bottom-right 14.
- **Content:** habit = icon, name, 7-day strip (`primary` done, `danger` 2 dp underline missed, `surface-3` not yet), streak (`accent` flame + mono count), check control. Task = check, name, tag chips, due badge (`warning` "Due today"; the word "Done" for completed), nested subtasks. Note = icon, title, one-line snippet, date. Transaction = icon, name, category, amount in mono (income `success` with `+`, expense `text` with `−`, transfer `secondary`; always sign and currency). Achievement = unlocked (rarity border + icon + name + condition), locked (desaturated silhouette, lock icon, unlock condition in words, 75% opacity).
- **States:** pressed `surface-3`; disabled `text-faint`; selected 1.5 dp `secondary` border; no glow on rows.
- **Tokens:** `surface`, `surface-3`, `outline`, `text`, `text-muted`, `primary`, `accent`, `success`, `warning`, `danger`, `secondary`, `gold-fill`.
- **Compose:** `LazyColumn` items; keep rows flat (no glow/shadow in the dark theme).

### 8.8 Controls (checkbox, toggle, segmented control)
- **Purpose:** binary and mode switches.
- **Size:** checkbox box 24 dp in a 48 dp touch area; toggle 52 × 28 dp with 20 dp thumb (travel 24 dp); segmented control segments min 48 dp tall, min 72 dp wide, 2 dp gaps, uppercase `label` text.
- **Corners:** checkbox top-right + bottom-left 6; toggle top-right + bottom-left 8 (thumb 5); segmented control top-right 10.
- **States:** checkbox unchecked = `text-muted` outline on `bg`; checked = `success` fill with `on-primary` check, **pop** (scale 0.6 → 1, `dur-micro`, emphasised easing) + short haptic; toggle off = `surface-3` track + `text-muted` thumb, on = `sunset` track + `on-primary` thumb (state is also position); segmented selected = `surface-3` + 2 dp `secondary` underline + `text`, unselected `text-muted` on `surface`; focus = 2 dp `focus-ring`; disabled = `text-faint`. Reduced motion: fade instead of pop.
- **Tokens:** `success`, `on-primary`, `text-muted`, `surface`, `surface-3`, `sunset`, `secondary`, `focus-ring`, `dur-micro`, `dur-standard`.
- **Compose:** build with `Modifier.toggleable` / `selectable` plus `Role.Checkbox` / `Role.Switch` / `Role.RadioButton` semantics.

### 8.9 Inputs (text field, search, money number pad, date/time)
- **Purpose:** data entry.
- **Size:** fields 48 dp tall, padding 12, text 15 sp; search adds a 24 dp leading icon; number pad: 3 × 4 grid, keys min 48 dp, gap 8, key label mono 20/24; amount readout `counter-xl` right-aligned with currency 20 sp `text-muted`.
- **Corners:** fields bottom-right 10; number-pad keys top-right + bottom-left 8.
- **States:** default `surface-2` + 1 dp `outline`; focused 2 dp `focus-ring` border + caret `secondary`; error `danger` border + helper text with an icon (13/18); disabled `text-faint`; placeholder `text-muted`.
- **Tokens:** `surface-2`, `surface-3`, `outline`, `focus-ring`, `danger`, `text`, `text-muted`, `cut-sm`.
- **Compose:** `BasicTextField` with a decoration box; the number pad is a custom composable (decimal separator from locale; Ukrainian uses a comma); date/time use `DatePicker`/`TimePicker` themed through the M3 `ColorScheme` plus chamfered container.

### 8.10 SheetDialog (bottom sheet and dialogs)
- **Purpose:** hero sheet, amount popup, relapse dialog.
- **Size:** padding 16, gap 12, grab handle 40 × 4 dp `outline`, title `h2` (20/24); dialog margin 16 dp from the screen edge.
- **Corners:** top-left only, 14.
- **Content:** hero sheet = stat bars, buffs, roadmap and three Secondary buttons (Wardrobe, Achievements, Economy log). Relapse dialog = `danger` 1 dp border, one plain sentence ("Your counter resets to 0 d 00 h. Best streak is kept. No XP is lost."), Cancel (Secondary) and Confirm (Danger; one heavy haptic, no animation).
- **States:** container `surface-2` on `scrim`; `elev-2` in light theme; destructive dialogs dismiss only by explicit button.
- **Tokens:** `surface-2`, `outline`, `danger`, `scrim`, `elev-2`, `cut-lg`.
- **Compose:** `ModalBottomSheet` with `shape = ChamferShape(tl = 14.dp)` and custom container colour; `Dialog` with the same shape.

### 8.11 QuitCounter
- **Purpose:** detail view of a quit-type habit: time since last relapse.
- **Size:** card padding 24 × 16, gap 12; readout `counter-xl` (40/44 mono) with units in 20 sp; `0 d 03 h 15 min` format; best-streak caption 13/18.
- **Corners:** card top-left + bottom-right 14; relapse button bottom-right 12.
- **Content:** `label` "Clean for" → gradient-clipped readout (`sunset` text brush) → best streak with a `gold` star → Danger button "I relapsed" (confirm step) → small hint.
- **States:** updates once a minute; TalkBack reads full words ("14 days 3 hours 15 minutes"). After confirm: counter resets to `0 d 00 h 00 min`, best streak stays. No fire effects or success colour while running; at most one `glow-accent`.
- **Tokens:** `sunset`, `surface`, `outline`, `gold`, `danger`, `text-muted`, `secondary` (brackets), `cut-lg`.
- **Compose:** `Text(style = TextStyle(brush = Brush.linearGradient(...)))` (needs Compose 1.2+). Tick with `LaunchedEffect` + `delay` aligned to minute boundaries, paused when backgrounded.

### 8.12 FinanceCircles
- **Purpose:** draggable tokens: accounts (top), income (side), spending categories (bottom).
- **Size:** token 76 dp ring (62 dp inner circle), amount mono 12/16 below, name `label`-style 11/14 below that; groups spaced 14 dp.
- **Corners:** none (round).
- **Content:** ring = budget progress (`success` under budget, `warning` near limit); icon in the centre; amount under it (income `success` with `+`, expense `text`, transfer `secondary`).
- **States:** drag start = lift (scale 1.1) + `glow-primary` ghost + light haptic; valid drop target = pulsing 3 dp `secondary` ring (`glow-secondary` outer pulse, about 1.4 s); drop = settle `dur-emphasis` + confirm haptic, then the amount popup (a `SheetDialog` with the number pad); invalid target = no pulse. Provide a non-drag path (tap token, then choose target).
- **Tokens:** `success`, `warning`, `secondary`, `text`, `text-muted`, `surface`, `surface-3`, `glow-primary`, `glow-secondary`, `round`.
- **Compose:** `Modifier.pointerInput { detectDragGesturesAfterLongPress }` with a drag-and-drop state holder; `hapticFeedback.performHapticFeedback`.

### 8.13 Charts
- **Purpose:** radar of five stats, XP line, bar chart, habit heatmap.
- **Size:** radar about 300 × 220 dp; line/bar about 300 × 100–120 dp; heatmap cells square, 3 dp gap, 14 per row.
- **Rules:** series colours = stat tokens (`stat-*`); non-stat charts use `primary` then `secondary`; gridlines `gridline`; axis and value labels mono 11 sp `text-muted`; stat labels in `label` style with name + value; marks 2–2.5 dp strokes or solid fills; heatmap = steps of one hue (`primary` at 0.4 / 0.7 / 1.0 opacity over `surface-3`) with a legend; no glow, 3D or gradient fills.
- **States:** tap shows a tooltip (label, value, date in words); provide an accessibility summary string per chart ("XP per week rising from 180 to 620").
- **Tokens:** `stat-*`, `primary`, `secondary`, `gridline`, `surface`, `surface-3`, `text`, `text-muted`.
- **Compose:** custom `Canvas` (no chart library needed), or a library themed from these tokens.

### 8.14 NotesEditor chrome
- **Purpose:** markdown notes editing: formatting toolbar, syntax styling, backlinks.
- **Size:** toolbar bar padding 4, icon buttons 48 × 48; backlinks panel padding 12.
- **Corners:** toolbar top-left 14 (sits directly above the keyboard); icon buttons bottom-right 10; tag chip top-right 5; backlinks panel top-left + bottom-right 10.
- **Syntax styling:** headings in `h1`/`h2` (display font), body `body`, links `secondary`, `#tags` as inline chips on `surface-3`, `[[wikilinks]]` underlined `secondary`, quotes with a 3 dp `accent` bar on the left and `text-muted` text, inline/code blocks JetBrains Mono 13/18 on `surface-2`.
- **States:** no scanlines or glow on this screen. Keep link text on `bg`/`surface` in the light theme (4.6:1 on `surface-2`).
- **Tokens:** `secondary`, `accent`, `surface-2`, `surface-3`, `text`, `text-muted`, `outline`.
- **Compose:** `AnnotatedString` built by a markdown tokenizer (`#tag` and `[[link]]` as clickable annotations); `WindowInsets.ime` for toolbar placement.

### 8.15 Toasts (toast, snackbar, level-up, achievement unlock)
- **Purpose:** short feedback moments.
- **Size:** toast/snackbar bar padding 12 × 16, gap 12, icon 24 dp, text 15 sp; show 3–4 s; level-up overlay full screen on `scrim` with the level in `counter-xl` and the title in `display`; achievement card 24+ dp icon, padding 16.
- **Corners:** toast/snackbar top-left 14; achievement card top-left + bottom-right 14.
- **Variants:** toast = status icon + text (success border for done, `danger` border for errors); snackbar = text + one `secondary` text action (Undo; provide Undo for reversible deletes and relapse logs); level-up = `miami` gradient burst, **once** over `dur-emphasis`, title text in `miami` gradient clip; achievement = rarity border, `glow-gold` for legendary only, one burst + haptic.
- **States:** only one overlay at a time (queue later ones as toasts); reduced motion = fade.
- **Tokens:** `surface-2`, `scrim`, `success`, `danger`, `secondary`, `miami` brush, `gold-fill`, `glow-gold`, `elev-2`.
- **Compose:** `SnackbarHost` with a custom `Snackbar`; overlays in a top-level `Box` above the nav host.

### 8.16 Widgets (Glance)
- **Purpose:** Hero widget, Habits-today widget, Quit-counter widget.
- **Size:** hero and habits-today about 148 × 148 dp (2 × 2 cells); quit counter about 312 × 104 dp (4 × 2); padding 12.
- **Corners:** Glance cannot chamfer; use `cornerRadius` approximations (4 / 4 / 14 / 4 dp) or a corner image; flat `surface` with 1 dp `outline`.
- **Content:** mono numbers (`counter`, 20–24 sp), `label` captions, stat colours; hero widget shows level, XP and HP bars (6 dp); habits-today shows "3 / 5" + 5 dots; quit counter shows `14 d 03 h 15 min` in `primary` + best streak.
- **States:** dark and light variants following the system theme; **no gradients behind text, no glow, no animation**; tap deep-links to the matching screen; content descriptions read numbers as words.
- **Tokens:** `surface`, `outline`, `text`, `text-muted`, `primary`, `stat-*`, `surface-3`.
- **Compose:** `androidx.glance` with `GlanceTheme` colour providers built from the same token source.

### 8.17 AppIcon
- **Purpose:** adaptive launcher icon, monochrome themed icon, notification icon.
- **Size:** adaptive canvas 108 dp, **safe zone 66 dp**; notification 24 dp.
- **Shape:** a chamfered plate (top-left and bottom-right cut) in `bg` with a simple "L" monogram, on a full-bleed `sunset` background (default; `neon-night` alternative). Plate polygon on the 108 grid: (38,26) (82,26) (82,70) (70,82) (26,82) (26,38); "L" stroke 7 dp round caps from (42,42) down to (42,68) and right to (64,68).
- **Variants:** monochrome = single-ink silhouette (system tints it), notification = flat glyph (white/ink).
- **Note:** the monogram is a **placeholder**; replace when the owner supplies a logo, keeping the plate and gradients. Icons do not change with the theme.
- **Compose/Android:** `res/mipmap-anydpi-v26/ic_launcher.xml` with `<adaptive-icon>` background (gradient drawable), foreground, `<monochrome>`.

---

## 9. Material 3 `ColorScheme` mapping

Provide both a `darkColorScheme` and a `lightColorScheme` from the token values above, then override by hand where stock components are used:

| M3 role | Token |
|---|---|
| `primary` / `onPrimary` | `primary` / `on-primary` |
| `secondary` / `onSecondary` | `secondary` / `bg` |
| `tertiary` | `accent` |
| `background` / `onBackground` | `bg` / `text` |
| `surface` / `onSurface` | `surface` / `text` |
| `surfaceVariant` / `onSurfaceVariant` | `surface-2` / `text-muted` |
| `surfaceContainer`, `surfaceContainerHigh` | `surface-2`, `surface-3` |
| `outline` / `outlineVariant` | `outline` / `gridline` |
| `error` / `onError` | `danger` / `on-primary` |
| `scrim` | `scrim` |

Everything else (gradients, stat colours, rarity, glow, module accents, `success`, `warning`, `gold`, `violet`) lives in `LrColors` only.

---

## 10. Contrast test (build must fail below 4.5:1 for text pairs)

Write a JUnit test that computes WCAG contrast ratios from the hex tokens (relative luminance) and asserts:
- **Text ≥ 4.5:1** on its grounds, both themes: `text` and `text-muted` on `bg`, `surface`, `surface-2`, `surface-3`; `primary`, `secondary`, `accent`, `gold`, `success`, `warning`, `danger`, `stat-*` on `bg` and `surface`; `on-primary` on `primary` and on `accent` (dark: `#0b0614` on `#ff2e93` = 5.8:1, on `#ff8a3d` = 8.5:1; light: `#ffffff` on `#cc0f68` = 5.5:1).
- **Non-text ≥ 3:1:** `focus-ring` on `bg`, `surface`, `surface-2`; `outline` is decorative (exempt); dark `violet` on `bg` (3.5:1, for borders/icons only).
- **Exempt (decorative or disabled):** `text-faint`, `gridline`, `horizon-*`, glow tokens, dark `violet` as text (must not be used as text).

Reference numbers (dark / light, on `bg`): text 17.7 / 16.8; text-muted 7.8 / 5.7; primary 5.8 / 5.1; secondary 12.9 / 5.0; accent 8.5 / 4.6; gold 13.9 / 5.3; success 14.1 / 4.9; warning 10.9 / 5.9; danger 6.2 / 5.4. Known: light accent on `surface-2` is 4.3:1, so do not put accent text there.

---

## 11. Accessibility and localisation (acceptance criteria)

- Colour is never the only signal (pair with icon, word or shape). Every icon-only control has a content description. TalkBack order follows visual order.
- Text fits **Ukrainian and English** without fixed widths; test font scale 100–130%; verify glyphs і ї є ґ in every style.
- Respect reduce-motion (fades), pause idle animation when backgrounded or on battery saver.
- LTR only for now.

---

## 12. All files in the project

Open the previews in a browser for visual reference. `HANDOFF.md` is the only file required to build the module.

| Path | What it is |
|---|---|
| `HANDOFF.md` | This file: everything needed to build `core:design`. |
| `project/design-system.json` | Index of the design-system artifact (title, namespace, readme path). Tooling only; not needed for Compose. |
| `project/tokens.json` | THE token source: colours (dark and light), type, spacing, radius/cuts, shadows, durations, strokes. Export `design-tokens.json` from this. |
| `project/README.md` | Brand book: content tone, visual foundations (colour, gradients, shape, motion, contrast), iconography. |
| `project/compose.md` | Short Compose implementation requirements (module API, M3 mapping, modifiers, fonts, gallery). |
| `project/components/bundle.css` | Reference CSS for the previews: gradients, chamfer clip-paths, bars, buttons, chips. Use as a visual reference; do not port literally. |
| `project/components/bundle.js` | Reference icon set (placeholder 24 dp line icons as SVG path data) and click-toggle behaviour for previews. |
| `project/components/Cover/preview.html` | Live visual reference for Design-system cover (SVG poster). Preview only.. Open in a browser (loads Google Fonts). |
| `project/components/HeroStage/preview.html` | Live visual reference for Hub hero stage. Open in a browser (loads Google Fonts). |
| `project/components/HeroStage/README.md` | Usage guidelines for Hub hero stage. |
| `project/components/HubTile/preview.html` | Live visual reference for Hub tile. Open in a browser (loads Google Fonts). |
| `project/components/HubTile/README.md` | Usage guidelines for Hub tile. |
| `project/components/HubScreen/preview.html` | Live visual reference for Hub 3-column composition. Open in a browser (loads Google Fonts). |
| `project/components/HubScreen/README.md` | Usage guidelines for Hub 3-column composition. |
| `project/components/Buttons/preview.html` | Live visual reference for Buttons. Open in a browser (loads Google Fonts). |
| `project/components/Buttons/README.md` | Usage guidelines for Buttons. |
| `project/components/Progress/preview.html` | Live visual reference for Progress bars, ring, flame. Open in a browser (loads Google Fonts). |
| `project/components/Progress/README.md` | Usage guidelines for Progress bars, ring, flame. |
| `project/components/Chips/preview.html` | Live visual reference for Chips. Open in a browser (loads Google Fonts). |
| `project/components/Chips/README.md` | Usage guidelines for Chips. |
| `project/components/ListItems/preview.html` | Live visual reference for List rows and cards. Open in a browser (loads Google Fonts). |
| `project/components/ListItems/README.md` | Usage guidelines for List rows and cards. |
| `project/components/Controls/preview.html` | Live visual reference for Checkbox, toggle, segmented. Open in a browser (loads Google Fonts). |
| `project/components/Controls/README.md` | Usage guidelines for Checkbox, toggle, segmented. |
| `project/components/Inputs/preview.html` | Live visual reference for Inputs and number pad. Open in a browser (loads Google Fonts). |
| `project/components/Inputs/README.md` | Usage guidelines for Inputs and number pad. |
| `project/components/SheetDialog/preview.html` | Live visual reference for Bottom sheet and dialogs. Open in a browser (loads Google Fonts). |
| `project/components/SheetDialog/README.md` | Usage guidelines for Bottom sheet and dialogs. |
| `project/components/QuitCounter/preview.html` | Live visual reference for Quit counter. Open in a browser (loads Google Fonts). |
| `project/components/QuitCounter/README.md` | Usage guidelines for Quit counter. |
| `project/components/FinanceCircles/preview.html` | Live visual reference for Finance drag board tokens. Open in a browser (loads Google Fonts). |
| `project/components/FinanceCircles/README.md` | Usage guidelines for Finance drag board tokens. |
| `project/components/Charts/preview.html` | Live visual reference for Radar, line, bar, heatmap. Open in a browser (loads Google Fonts). |
| `project/components/Charts/README.md` | Usage guidelines for Radar, line, bar, heatmap. |
| `project/components/NotesEditor/preview.html` | Live visual reference for Notes editor chrome. Open in a browser (loads Google Fonts). |
| `project/components/NotesEditor/README.md` | Usage guidelines for Notes editor chrome. |
| `project/components/Toasts/preview.html` | Live visual reference for Toast, snackbar, level-up, achievement. Open in a browser (loads Google Fonts). |
| `project/components/Toasts/README.md` | Usage guidelines for Toast, snackbar, level-up, achievement. |
| `project/components/Widgets/preview.html` | Live visual reference for Glance widgets. Open in a browser (loads Google Fonts). |
| `project/components/Widgets/README.md` | Usage guidelines for Glance widgets. |
| `project/components/AppIcon/preview.html` | Live visual reference for App and notification icons. Open in a browser (loads Google Fonts). |
| `project/components/AppIcon/README.md` | Usage guidelines for App and notification icons. |
