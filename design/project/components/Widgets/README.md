Widgets are the three Glance widgets (hero, habits today, quit counter): flat, token-driven and built for dark and light.

- Background is `surface` with a 1 dp `outline` border; Glance cannot clip a chamfer, so approximate the cut with a corner image or a rounded `4 / 4 / 14 / 4` dp shape. Do not use gradients behind text, glow, or animation in widgets.
- Numbers in JetBrains Mono (`counter` style), labels in `label`, stat colours from the stat tokens, text in `text` and `text-muted`. The quit counter number may use `primary` (5.5:1 on `surface` dark, 5.5:1 light).
- Provide both a dark ("Miami Night") and a light ("Miami Day") variant and follow the system theme. Consumer provides the data and a tap action that deep-links into the matching screen.
- Every widget needs a content description that reads the numbers as words. Keep text legible at 130% font scale by letting the widget grow or truncate the secondary line first.
