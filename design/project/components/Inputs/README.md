Inputs are the text field, search field, money number pad and themed date/time picker, all on `surface-2` with a bottom-right chamfer (`cut-sm`).

- Field: 48 dp tall, `outline` border, `text` value, `text-muted` placeholder. Focus is a 2 dp solid `focus-ring` border; error is a `danger` border plus helper text with an icon, never colour alone.
- Search: leading search icon in `text-muted`; clear button appears once there is text. Notes search understands `#tags` and `[[wikilinks]]`.
- Number pad for money: mono keys at 20 sp, amount readout in `counter-xl` right-aligned with the currency in `text-muted`. Consumer provides the currency and the confirm action.
- Date/time pickers use the same chamfered chrome with `secondary` selection. Labels sit above fields and may wrap; Ukrainian strings run 15–25% longer.
