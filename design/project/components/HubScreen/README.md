The Hub screen composes the hero stage in the centre column with four tiles beside it and two on the bottom row, in a 3-column layout sized for a 360 dp phone (reference: Galaxy S21, 1080×2400).

- Left column: Notes, Tasks. Right column: Habits, Finance. Bottom row: Crypto (wide) and Stats & Settings. The hero column is 1.3 times the width of a side column and spans two rows.
- Screen padding is `space-16`, gap between cells is `space-8`. Only one tile may carry the "something to do" edge-glow at once on a small screen; the hero ring is the screen's single strong glow, so tiles use border colour instead of glow here.
- Everything must remain usable one-handed: all tiles are at least 48 dp and the bottom row sits in the thumb zone. Test at 130% font scale; labels wrap rather than clip.
- This is a composition reference, not a component: build it from `HeroStage` and `HubTile`.
