List items are the rows and cards that fill each module: habit row, task row (with nested indent lines), note row, transaction row and achievement card.

- Rows are `surface` with an `outline` border, top-left and bottom-right cut at `cut-sm`, minimum 56 dp tall. Name in `h3` (17 sp), metadata in `body-small` / `text-muted`, numbers in mono.
- Habit row: icon, name, streak (`accent` flame + count), 7-day heat strip (`primary` = done, `danger` underline = missed, `surface-3` = not yet) and a check control. Consumer provides the last seven days as booleans.
- Task row: check control, name, tag chips, due badge. Subtasks indent 24 dp with an `outline` connector line; done tasks show the word "Done", not just a colour change.
- Transaction row: income `success`, expense `text` (not red; red means relapse or danger), transfer `secondary`. Always show the sign and the currency.
- Achievement card: unlocked has a rarity border and icon; locked is a desaturated silhouette with a lock icon and the unlock condition in words.
- Do not add glow to rows; long lists stay flat for performance.
