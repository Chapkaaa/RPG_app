The notes editor chrome is a chamfered formatting toolbar above the keyboard plus the markdown syntax styling and a backlinks panel.

- Syntax styling: headings in `h1`/`h2` (Chakra Petch), body in `body`, links in `secondary`, `#tags` as inline chips on `surface-3`, `[[wikilinks]]` underlined in `secondary`, quotes with a 3 dp `accent` bar on the left, code on `surface-2` in JetBrains Mono.
- Toolbar: 48 dp icon buttons on a `surface-2` bar with the top-left cut; each button needs a content description (Bold, List, Task, Link, Tag). It sits directly above the keyboard and never overlaps the caret line.
- Backlinks panel: a list of wikilinks that point to this note, `secondary` underlined, in a `surface` row with a `label` caption.
- No scanlines or glow on this screen: it is text-heavy and must stay quiet. Keep link colour on `bg` or `surface`; do not set it on `surface-2` in the light theme (4.6:1 there).
