The hero stage is the centre of the Hub: a sunset horizon with a faint grid, a holographic platform ring, the avatar slot, level badge, HP bar, XP bar and title.

- Consumer provides: the avatar sprite (semi-realistic / semi-pixel-art, any size that fits the slot), level, HP, XP and a title string.
- Sky is `horizon-top` → `horizon-mid` → `horizon-glow`; the grid is `gridline`; a gentle vignette uses `scrim`. Nothing but the plate behind the title sits under text.
- Ring: `secondary` outline with a `glow-secondary` pulse (loop of 6 s or less). Pause the loop when the app is backgrounded, when battery saver is on, and replace it with a static ring under reduce motion.
- HP colour follows the HP rule: `success` above 70, `warning` 30–70, `danger` below 30. XP bar is the `sunset` gradient with segmented ticks.
- HUD corner brackets (`lr-brackets`) are the one ornament here; do not add a second set on the same screen.
- Do not put the stage on any screen other than the Hub, and do not add a second strong glow beside the ring.
