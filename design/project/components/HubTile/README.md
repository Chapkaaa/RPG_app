A hub tile is a chamfered card (top-left and bottom-right cut, `cut-lg`) holding a duotone line icon, an uppercase `label` and a live mono mini-summary.

- Consumer provides: module icon, localised label, a short summary string (counts, balance, streak), and a flag for "has something to do".
- Accent colour per module: Notes `secondary`, Tasks `gold`, Habits `primary`, Finance `success`, Crypto `violet`, Stats `accent`. Use the module colour for the icon and, when the tile has something to do, the border plus a `glow-*` edge glow. At most one or two glowing tiles at once.
- Label in `label` style (Chakra Petch, uppercase, +0.08em); summary in `counter` mono at 14 sp. Text is `text` / `text-muted` on `surface`; the accent colour is for the icon and border, not for body text (`violet` is 3.5:1 in dark).
- Labels must wrap or grow, never clip: Ukrainian strings run 15–25% longer and the layout must hold to 130% font scale. Minimum touch target 48 dp (tiles are far larger).
- Crypto is an external-app launcher: its tile shows "open app", never a balance that the app cannot verify.
