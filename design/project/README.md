Life RPG is a personal, gamified life-management app for Android (Jetpack Compose): a hero stands in the centre of the Hub, surrounded by six tiles — Notes, Tasks, Habits, Finance, Crypto (an external-app launcher) and Stats & Settings — and is levelled by real-life actions. It is used daily, quickly and one-handed on a phone (reference device: Samsung Galaxy S21, 6.2", 1080×2400).

The look is **light cyberpunk / tech-wear, 22nd century**: wearable-tech HUD, thin neon outlines, chamfered corners, small technical labels, data-readout numbers. The palette comes from Miami Vice sunsets: hot magenta-pink into sunset orange over deep violet night, with electric cyan accents. It is calm and legible first; contrast and readability beat decoration.

> **Update 0.6.1 (code wins):** the "calm visual pass" (`DECISIONS.md` § 0.6.1) replaced chamfers with rounded shapes in `LrShapes`, removed UPPERCASE labels and HUD brackets, and keeps outlines only where they mean something. Where this file says chamfer, uppercase or HUD ornaments, follow `LrShapes.kt` and `DECISIONS.md` instead. Tokens are unchanged.

## Content fundamentals

- Write short, direct, neutral sentences in the second person. Say what happened and what changed: "Habit done · +20 XP", "Your counter resets to 0 d 00 h. Best streak is kept."
- Use plain game words sparingly (level, XP, streak, buff). Keep the tone calm and supportive, never mocking; a relapse is called a relapse and gets no joke or celebration.
- Labels are one or two words. Tile and section tags are UPPERCASE with +0.08em tracking (`label`); sentences and buttons' body copy are sentence case.
- Every string exists in English and Ukrainian. Ukrainian runs 15–25% longer: never fix a label width, let text wrap or grow, and test 100–130% font scale.
- Numbers are monospaced: streaks (`14 d 03 h 15 min`), money (`42 000 ₴`), XP, level. Always show the sign and currency on money; income is shown with `+`.

## Visual foundations

- **Restraint.** Most surfaces are quiet `surface` panels on `bg`. Gradient and glow are accents for the hero stage, primary actions, progress and selected states. At most one strong glow per screen region, and no gradient behind body text.
- **Colour.** Two themes, Miami Night (dark, default) and Miami Day (sunny warm sand); both follow the system. Use tokens only, never raw hex. Main actions are `primary`; info, links and focus are `secondary`; highlights and streak fire are `accent`; currency and legendary are `gold`; done and positive are `success`; relapse and negative are `danger`; epic and gradient mid-tone is `violet`. Text is `text`, `text-muted`, never `text-faint` (disabled and hints only).
- **Gradients** (defined in `bundle.css`): `sunset` (primary → accent, 135°) for filled primary buttons, hero sky, XP head, quit counter text; `neon-night` (violet → secondary) for highlights, charts and active borders; `miami` (primary → accent → gold) for level-up and legendary moments only; `horizon` (`horizon-top` → `horizon-mid` → `horizon-glow`) for the hero stage. Light-theme gradients are less saturated.
- **Type.** Chakra Petch for headings, tile labels and display (UPPERCASE for tags); Inter for body and UI; JetBrains Mono (tabular figures) for every counter and readout. Chakra Petch has no Cyrillic: Ukrainian headings fall back to Exo 2, so check them in context. Inter covers і ї є ґ.
- **Shape.** The signature is the chamfer (cut corner), not the rounded corner. Tiles cut top-left and bottom-right (`cut-lg`); buttons cut bottom-right (`cut-md`); chips cut both right corners; inputs bottom-right (`cut-sm`); sheets top-left only (`cut-lg`). Only finance circles, avatars and the level badge are round (`round`).
- **Borders and elevation.** 1 dp `outline` hairlines; active, selected and focus borders are 1.5 dp `secondary` or a gradient. In the dark theme elevation is a coloured glow (blur 12–20 dp, 30% alpha of the element's own accent: `glow-*`); in the light theme it is a soft warm shadow (`elev-1`, `elev-2`). Keep glows off long lists.
- **HUD ornaments.** Corner brackets on the hero stage and on hero-sheet cards; at most two ornaments per screen. Scanlines and the faint grid appear on the hero stage only, never on text-heavy screens.
- **Spacing.** 4 · 8 · 12 · 16 · 24 · 32; screen horizontal padding 16; minimum touch target 48 dp (`touch-min`).
- **Colour semantics.** Stats: STR `stat-str`, INT `stat-int`, DIS `stat-dis`, WLT `stat-wlt`, WIL `stat-wil`, the same everywhere (bars, chips, charts, widgets), always with icon or label. Rarity: common `text-muted`, rare `secondary`, epic `violet`, legendary `gold` with a subtle shimmer. HP: `success` above 70, `warning` 30–70, `danger` below 30. Money: income `success`, expense `text` (not red), transfer `secondary`.
- **Focus.** Every control shows a solid 2 dp `focus-ring` (`secondary`), 4.6:1 or better on `bg`, `surface` and `surface-2` in both themes.
- **Motion.** `dur-micro` 120 ms, `dur-standard` 220 ms, `dur-emphasis` 360 ms; standard decelerate, emphasised easing for level-ups. Idle: hero breathing and blink, platform ring pulse (loop ≤ 6 s); pause when backgrounded or on battery saver. Feedback: check-off = pop + short haptic; drag start = lift + glow + light haptic; drop = settle + confirm haptic; relapse = one heavy, non-celebratory haptic, no animation; level-up and achievement = one burst. Respect the system reduce-motion setting by replacing motion with fades.
- **Contrast.** Body text 4.5:1 and large text, icons and control borders 3:1 on their ground in both themes. Known limits: dark `text-faint` and `violet` are about 3.5:1, so use them for borders, icons and disabled elements only; light `text-faint` is about 2.6:1 and is for disabled content only; light-theme coloured text on `surface-2` can fall to 4.3:1, so put it on `surface` or `bg`.

## Iconography

Line icons, 1.75 dp stroke (`stroke-icon`), rounded joins, angular terminals where possible, on a 24 dp grid. Use a licence-compatible set in the app (Phosphor or Lucide). One icon per module: Notes (document and pen), Tasks (check-square), Habits (flame or loop), Finance (wallet or coin), Crypto (hex or chain link), Stats (radar or bars) and a gear for Settings. Stat icons: STR fist or dumbbell, INT brain or chip, DIS shield or anchor, WLT coin stack, WIL flame or eye. Module tiles draw their icon in the module's accent colour with a faint duotone fill. The previews use simple placeholder icons from `bundle.js` (`LifeRpg.icons`); swap them for the real set with the same names. Never use emoji as icons; every icon-only control has a content description.

## Components

Every component has a live preview and a guidelines file. Hub: `HeroStage`, `HubTile`, `HubScreen`. Actions and forms: `Buttons`, `Chips`, `Controls`, `Inputs`. Feedback and data: `Progress`, `Toasts`, `Charts`. Lists and screens: `ListItems`, `QuitCounter`, `FinanceCircles`, `NotesEditor`, `SheetDialog`. Platform: `Widgets`, `AppIcon`. Build with the tokens only; use stock Material 3 components only when a custom one does not exist yet, mapped through the Material `ColorScheme` described in the Compose notes.
