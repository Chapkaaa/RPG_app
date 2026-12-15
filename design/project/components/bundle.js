/* @ds-bundle: {"format":4,"namespace":"LifeRpg","components":[]} */
(function () {
  // Line icons, 24x24, stroke-width from --stroke-icon (1.75), rounded joins. Placeholders drawn for this
  // reference: swap for Phosphor or Lucide (licence-compatible) in the app, keeping names and 24 dp grid.
  var P = {
    notes: 'M6 3h9l4 4v14H6z M15 3v4h4 M9 12h7 M9 16h5',
    tasks: 'M4 4h16v16H4z M8 12l3 3 5-6',
    habits: 'M12 3c1 3 5 5 5 10a5 5 0 0 1-10 0c0-2 1-3 2-4 0 2 1 3 2 3 0-3-1-5 1-9z',
    finance: 'M3 7h16a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z M3 7l12-3v3 M16 14h2',
    crypto: 'M12 2l8.5 5v10L12 22l-8.5-5V7z M12 8l3.5 2v4L12 16l-3.5-2v-4z',
    stats: 'M5 20v-8 M11 20V5 M17 20v-5 M3 20h18',
    gear: 'M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6z M12 2v3 M12 19v3 M2 12h3 M19 12h3 M5 5l2 2 M17 17l2 2 M19 5l-2 2 M7 17l-2 2',
    str: 'M3 9v6 M6 7v10 M18 7v10 M21 9v6 M6 12h12',
    int: 'M7 7h10v10H7z M10 10h4v4h-4z M9 3v4 M15 3v4 M9 17v4 M15 17v4 M3 9h4 M3 15h4 M17 9h4 M17 15h4',
    dis: 'M12 3l8 3v6c0 5-3.5 8-8 9-4.5-1-8-4-8-9V6z',
    wlt: 'M5 7c0-1.7 3.1-3 7-3s7 1.3 7 3-3.1 3-7 3-7-1.3-7-3z M5 7v5c0 1.7 3.1 3 7 3s7-1.3 7-3V7 M5 12v5c0 1.7 3.1 3 7 3s7-1.3 7-3v-5',
    wil: 'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12z M12 9.5a2.5 2.5 0 1 0 0 5 2.5 2.5 0 0 0 0-5z',
    plus: 'M12 5v14 M5 12h14',
    check: 'M5 12l4 4 10-10',
    lock: 'M7 11h10v9H7z M9 11V8a3 3 0 0 1 6 0v3',
    bolt: 'M13 2L4 14h7l-1 8 9-12h-7z',
    heart: 'M12 21s-8-5-8-11a4.5 4.5 0 0 1 8-2.5A4.5 4.5 0 0 1 20 10c0 6-8 11-8 11z',
    search: 'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14z M20 20l-4-4',
    calendar: 'M4 6h16v14H4z M4 10h16 M8 3v4 M16 3v4',
    bold: 'M7 4h6a3.5 3.5 0 0 1 0 7H7z M7 11h7a3.5 3.5 0 0 1 0 7H7z',
    list: 'M9 6h11 M9 12h11 M9 18h11 M4 6h.01 M4 12h.01 M4 18h.01',
    link: 'M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1 M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1',
    star: 'M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1L3.2 9.5l6.1-.9z',
    hex: 'M12 2l8.5 5v10L12 22l-8.5-5V7z',
    trash: 'M5 7h14 M9 7V4h6v3 M7 7l1 13h8l1-13',
    back: 'M15 5l-7 7 7 7'
  };
  function svg(name) {
    var d = P[name];
    if (!d) return '';
    return '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="' + d + '"/></svg>';
  }
  // <i class="lr-i" data-i="notes"></i> becomes an inline SVG icon that follows currentColor.
  function hydrate(root) {
    var nodes = (root || document).querySelectorAll('[data-i]');
    for (var i = 0; i < nodes.length; i++) {
      var n = nodes[i];
      if (!n.firstChild) n.innerHTML = svg(n.getAttribute('data-i'));
    }
  }
  // Click-to-toggle behaviour for previews: .lr-check, .lr-toggle, .lr-seg buttons.
  function wire() {
    document.addEventListener('click', function (e) {
      var t = e.target.closest ? e.target.closest('.lr-check, .lr-toggle, .lr-seg button') : null;
      if (!t) return;
      if (t.matches('.lr-seg button')) {
        var sibs = t.parentNode.children;
        for (var i = 0; i < sibs.length; i++) sibs[i].classList.remove('on');
        t.classList.add('on');
      } else t.classList.toggle('on');
    });
  }
  window.LifeRpg = { icons: P, svg: svg, hydrate: hydrate };
  var go = function () { hydrate(); wire(); };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', go); else go();
  window.addEventListener('load', function () { hydrate(); });
})();
