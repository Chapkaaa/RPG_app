The quit counter is the detail view for a quit-type habit: a huge mono readout of the time since the last relapse, a best-streak caption and a danger-toned relapse button.

- Readout: `counter-xl` mono (`0 d 03 h 15 min`, tabular figures) with `sunset` gradient text clip; the gradient text holds at least 4.6:1 on `bg` and `surface` in both themes. Units are 20 sp inside the same line.
- The relapse button is Danger: `danger` outline with an icon and label, followed by a confirm step. After confirming: one heavy haptic, no celebratory motion, and the counter resets to `0 d 00 h 00 min`. The best streak stays and is shown beside a star in `gold`.
- Consumer provides the start timestamp, the best streak and the relapse handler; it must update the readout once per minute and announce it for TalkBack as full words ("14 days 3 hours 15 minutes"), not symbols.
- The word "relapse" is shown, not hidden behind euphemism; keep tone neutral and calm. Do not use `success` or fire effects while the counter is running; one `glow-accent` at most.
