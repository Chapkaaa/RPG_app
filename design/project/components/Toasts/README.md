Toasts, snackbars and the level-up and achievement overlays are the short, tasteful moments of feedback; only level-up uses the `miami` gradient.

- Toast: chamfered `surface-2` bar, a coloured status icon plus text; `success` for done, `danger` border for errors. Shows for 3–4 s, never covers the primary action.
- Snackbar: same bar with one text action (Undo) in `secondary`. Provide Undo for every delete and every relapse log if the action can be reversed.
- Level-up: `scrim` background, `miami` gradient burst plays once over `dur-emphasis`, the new level in `counter-xl` and the title in `display`. The gradient never sits behind body text; reduce motion replaces the burst with a fade.
- Achievement unlock: card with a rarity border and `glow-gold` for legendary only, one burst, then a haptic. Do not queue more than one overlay; show later ones as toasts.
- Haptics: check-off = short; drop = confirm; relapse = one heavy, non-celebratory haptic and no animation.
