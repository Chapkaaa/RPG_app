Chips label and filter things: tag chips with a colour dot, filter chips, and rarity chips, all chamfered on both right corners.

- Tag chip: `surface` fill, `outline` border, 8 dp colour dot, text in `text`. The dot is decoration; the tag name is the meaning.
- Filter chip: selected state is a `secondary` 1.5 dp border on `surface-3` plus a check icon; unselected is the `outline` border. Hit area stays 48 dp even though the chip draws at 32 dp.
- Rarity chip: common `text-muted`, rare `secondary`, epic `violet` (border and dot only; word stays `text`), legendary `gold-fill` border with `gold` text and a subtle animated shimmer. Always include the rarity word.
- Consumer provides: label string, optional colour token, selected flag, handler. Labels may wrap to two lines for long Ukrainian tag names; do not fix a width.
