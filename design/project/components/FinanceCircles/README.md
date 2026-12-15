Finance circles are the draggable round tokens of the Finance board: accounts at the top, income at the side, spending categories at the bottom.

- Each token is a full circle (`round`): ring = budget progress (`success` under budget, `warning` near the limit), icon in the centre, amount in mono under it, name in `label` style. The ring colour is paired with the amount and a percentage in the accessibility label.
- Dragging: on drag start the token lifts with a `glow-primary` ghost and a light haptic; valid drop targets show a pulsing `secondary` ring; dropping settles over `dur-emphasis` with a confirm haptic and opens the amount popup (a `surface-2` sheet with the number pad).
- Colours of money: income `success`, expense `text` (never red), transfer `secondary`. Red is reserved for relapse and danger.
- Consumer provides: token type, icon, amount, budget percentage, and the drop handler. Provide a non-drag path (tap token, choose target) for accessibility; do not rely on drag alone.
