Controls are the angular checkbox, toggle and segmented control; they pop quickly and give a short haptic when switched.

- Checkbox: 24 dp chamfered box in a 48 dp touch area; checked fills `success` with a check mark in `on-primary`. A check always plays a `dur-micro` pop and a short haptic (replace the pop with a fade under reduce motion).
- Toggle: `surface-3` track with a `text-muted` thumb off; `sunset` track with an `on-primary` thumb on. State is carried by thumb position as well as colour.
- Segmented control: uppercase `label` text; selected segment is `surface-3` with a 2 dp `secondary` underline. Use it for List / Board style switches, two to four options.
- Focus: solid 2 dp `focus-ring` outline. Consumer provides state, a label (or content description for icon-only) and the change handler. Disabled controls use `text-faint`.
