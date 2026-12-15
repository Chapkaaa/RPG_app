Bottom sheets and dialogs are `surface-2` panels with only the top-left corner cut (`cut-lg`); they carry the hero sheet, amount popups and the relapse dialog.

- Sheet: grab handle in `outline`, `h2` title, content on `surface-2`, dim layer `scrim`. Elevation is `elev-2` in the light theme and a faint `glow-*` in the dark theme only when the sheet is the single focus.
- Hero sheet: stat bars, buffs, roadmap and buttons to Wardrobe, Achievements and the Economy log. Buttons are Secondary; never place two Primary buttons in one sheet.
- Relapse dialog: `danger` border, a plain sentence of what resets and what is kept (best streak, XP), Cancel as Secondary and Confirm as Danger. Confirming plays a single heavy, non-celebratory haptic and no animation.
- Consumer provides: title, body, actions and a dismiss handler. Close on back gesture and on scrim tap except for destructive dialogs, which require an explicit button.
