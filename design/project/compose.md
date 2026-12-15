# Compose implementation

Implementation requirements for the `core:design` module of the Life RPG Android app.

- **Module API.** `core:design` exposes `LifeRpgTheme(darkTheme, content)`, token objects `LrColors`, `LrTypography`, `LrShapes`, `LrSpacing`, `LrMotion` through `CompositionLocal`s, and every component in this system as a reusable composable with `@Preview` for dark and light.
- **One source of colour.** Colours are defined once as tokens (no raw hex in feature code). Provide a Material 3 `ColorScheme` mapping so stock components still look right: `primary`, `onPrimary` ← `on-primary`, `secondary`, `tertiary` ← `accent`, `background` ← `bg`, `surface`, `surfaceVariant` ← `surface-2`, `outline`, `error` ← `danger`, `onSurface` ← `text`, `onSurfaceVariant` ← `text-muted`. Prefer custom components.
- **Shapes and modifiers.** A custom `Shape` for chamfered corners with a configurable cut per corner (`topLeft`, `topRight`, `bottomRight`, `bottomLeft`); reusable `Modifier.glow(...)`, `Modifier.hudBrackets(...)`, `Modifier.neonBorder(...)`. Glow uses the matching `glow-*` token; skip it on lazy lists.
- **Fonts.** Bundle Chakra Petch, Inter, JetBrains Mono and a Cyrillic display fallback (Exo 2) as resources; verify Cyrillic renders (і ї є ґ) in every style. Respect system font scale up to 130% without breaking the Hub layout.
- **Design Gallery.** A hidden debug-only screen (Settings → About tapped 7×) shows every token and component in the current theme for visual QA on the phone.
- **Token export.** Export `design-tokens.json` from the same source for widgets and other tools; this system's `tokens.json` is that source for the design side.
- **Contrast check.** A small script or test checks the contrast pairs listed in this system and fails the build if any body-text pair drops below 4.5:1.
- **Widgets.** Glance widgets use the same tokens, flat surfaces and mono numerals; dark and light variants.
- **Accessibility.** Every icon-only control has a content description; TalkBack order follows the visual order; colour is never the only signal; LTR only for now.
