Charts cover the radar of five stats, the XP line, bar charts and the habit heatmap, drawn with minimal gridlines and mono numerals.

- Series colours are the stat tokens (`stat-str`, `stat-int`, `stat-dis`, `stat-wlt`, `stat-wil`); a chart that is not about a stat uses `primary` for the main series and `secondary` for the second. Series must differ by label or marker as well as colour.
- Gridlines use `gridline` (outline at 40%); marks, axis labels and values hold 3:1 or better on `surface` in both themes. Axis and value labels are mono; stat labels use the `label` style with the stat name.
- Heatmap steps are opacity steps of one hue (`primary`), with a legend and a text value in the tooltip; do not rely on the lightest step to carry meaning.
- Tooltips open on tap and show label, value and date in words. Consumer provides the data series, units and an accessible summary string ("XP per week rising from 180 to 620").
- No glow, 3D or gradient fills on chart marks; the charts sit on `surface` with no scanlines.
