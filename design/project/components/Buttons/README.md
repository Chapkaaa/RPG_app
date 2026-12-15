Buttons are chamfered (bottom-right cut, `cut-md`) with uppercase Chakra Petch labels: Primary, Secondary, Tertiary, Danger, FAB and icon button.

- Primary: `sunset` gradient fill, label in `on-primary` (dark text in the dark theme, white in the light theme). One primary per screen region; its only glow is `glow-primary`.
- Secondary: 1 dp `secondary` outline on `bg`, `secondary` label. Tertiary: underlined `secondary` text. Danger: `danger` outline and label with an icon or the word; destructive actions (relapse, delete) always add a confirm step.
- Consumer provides: label (localised; buttons grow in width, never clip), optional leading icon, handler, and the destructive flag.
- States: pressed darkens the fill and scales to 0.98 over `dur-micro`; disabled uses `text-faint` on `surface-2`; focus is a solid 2 dp `focus-ring` border; error swaps the border to `danger` and adds helper text, never colour alone.
- Minimum 48 dp by 48 dp. Icon-only buttons need a content description. Do not put the gradient behind body text, and do not stack two glowing buttons in one region.
