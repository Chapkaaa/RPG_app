Progress components show XP, HP, stats, budgets and streaks: the XP bar, HP bar, stat bar, circular budget ring and streak flame.

- XP bar: `sunset` gradient fill with segmented ticks over `surface-3`. HP bar: `success` above 70, `warning` 30–70, `danger` below 30, always with the number next to it.
- Stat bar: use the stat's own token everywhere (`stat-str`, `stat-int`, `stat-dis`, `stat-wlt`, `stat-wil`) and always pair it with the stat icon and the three-letter label; never colour alone.
- Budget ring: `success` while under budget, `warning` near the limit; amount sits under the ring in mono. Consumer provides the 0–100 value and the amount string.
- Streak flame: `accent` flame icon with a mono day count; add a `glow-accent` only on the Hub or detail screen, not in long lists.
- Bars animate with `dur-standard`; under reduce motion they jump. Do not use `violet` as bar text colour in the dark theme.
