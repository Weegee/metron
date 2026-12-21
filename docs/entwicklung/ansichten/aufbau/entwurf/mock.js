// Shared parts of the Metron structure mock-ups: data, icons, timeline, access levels. Not app code.
'use strict';

const SPAN = 1110;                       // minutes from yesterday 22:40 to now 17:10
// Screen-on bands in minutes since 22:40 (sum 125 min).
const BANDS = [[0, 30], [470, 490], [560, 585], [720, 750], [930, 950]];
const FINDINGS = [
  { app: 'LibrePods', pct: '24 %', text: 'LibrePods rechnet im Hintergrund: 2 h 22 min CPU seit 06:37, auch bei ausgeschaltetem Bluetooth.',
    sentence: 'LibrePods rechnet im Hintergrund, auch bei ausgeschaltetem Bluetooth.', ev: '2 h 22 min CPU seit 06:37' },
  { app: 'Mobilfunk', pct: '9 %', text: 'Mobilfunk blieb bei Bildschirm aus 74 % der Zeit aktiv.',
    sentence: 'Mobilfunk blieb bei Bildschirm aus fast immer aktiv.', ev: '74 % der Zeit aktiv bei Bildschirm aus' },
  { app: 'ntfy', pct: '3 %', text: 'ntfy weckt das Handy 14-mal pro Stunde.',
    sentence: 'ntfy weckt das Handy immer wieder.', ev: '14 Weckungen pro Stunde' },
];
const APPS = [
  ['LibrePods', '24 %', '18 h 30 min im Hintergrund'],
  ['Tidal', '11 %', '12 min an, 1 h 40 min im Hintergrund'],
  ['Vanadium', '8 %', '48 min auf dem Bildschirm'],
  ['Signal', '4 %', 'keine Auffälligkeit'],
  ['ntfy', '3 %', '14-mal pro Stunde geweckt'],
  ['Organic Maps', '3 %', '22 min GPS'],
  ['Obtainium', '1 %', 'keine Auffälligkeit'],
];
// State without deep values: only Grundwerte and Nutzungszugriff are on.
const TIDAL = { app: 'Tidal', text: 'Tidal: 1 h 40 min Vordergrunddienst und 283 MB mobile Daten im Hintergrund.',
  sentence: 'Tidal läuft im Vordergrunddienst und nutzt im Hintergrund mobile Daten.', ev: '1 h 40 min Vordergrunddienst, 283 MB mobile Daten' };
const BYSCREEN = [
  ['Vanadium', '48 min', 'auf dem Bildschirm'],
  ['Tidal', '12 min', 'auf dem Bildschirm, 283 MB mobile Daten im Hintergrund'],
  ['LibrePods', '0 min', 'auf dem Bildschirm, 0 MB mobile Daten'],
];
const LOCK_ROW = 'CPU, Wakelocks und Anteil je App: mit adb oder Shizuku freischalten';
const LOCK_FIND = 'Weitere Auffälligkeiten wie Rechnen im Hintergrund: mit adb oder Shizuku';
const locked = (text, title = '') => `<button class="locked" aria-label="Zugang öffnen">${ICON.lock}<span class="txt">${title ? `<span class="t1">${title}</span><br>` : ''}${text}</span>${ICON.chev}</button>`;
const LIBREPODS = {
  Verbrauch: [['Anteil am Verbrauch', '24 %']],
  Zeit: [['Bildschirm an', '0 min'], ['Im Hintergrund', '18 h 30 min']],
  'Im Hintergrund': [['CPU', '2 h 22 min'], ['Wakelocks', '2, zusammen 3 h 10 min'], ['Wecker', '5'], ['Jobs', '2'], ['Daten', '0 MB']],
};

// Icons: Material paths.
const P = (d) => `<svg class="i" viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`;
const ICON = {
  back: P('M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z'),
  export: P('M9 16h6v-6h4l-7-7-7 7h4zm-4 2h14v2H5z'),
  key: P('M12.65 10C11.83 7.67 9.61 6 7 6c-3.31 0-6 2.69-6 6s2.69 6 6 6c2.61 0 4.83-1.67 5.65-4H17v4h4v-4h2v-4H12.65zM7 14c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z'),
  more: P('M16.59 8.59 12 13.17 7.41 8.59 6 10l6 6 6-6z'),
  copy: P('M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z'),
  warning: P('M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z'),
  check: P('M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z'),
  close: P('M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z'),
  alert: P('M11 15h2v2h-2zm0-8h2v6h-2zm.99-5C6.47 2 2 6.48 2 12s4.47 10 9.99 10C17.52 22 22 17.52 22 12S17.52 2 11.99 2zM12 20c-4.42 0-8-3.58-8-8s3.58-8 8-8 8 3.58 8 8-3.58 8-8 8z'),
  bars: P('M5 9.2h3V19H5zM10.6 5h2.8v14h-2.8zm5.6 8H19v6h-2.8z'),
  lock: P('M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z'),
  less: P('M12 8l-6 6 1.41 1.41L12 10.83l4.59 4.58L18 14z'),
  chev: P('M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z'),
  battery: P('M15.67 4H14V2h-4v2H8.33C7.6 4 7 4.6 7 5.33v15.33C7 21.4 7.6 22 8.33 22h7.33c.74 0 1.34-.6 1.34-1.33V5.33C17 4.6 16.4 4 15.67 4z'),
};

// ---- helpers
const clock = (m) => { const t = (22 * 60 + 40 + m) % 1440; return String(Math.floor(t / 60)).padStart(2, '0') + ':' + String(t % 60).padStart(2, '0'); };
const pc = (m) => (m / SPAN * 100).toFixed(3) + '%';

// Battery level in percent at minute m (screen off 2,9 % per hour, on about 10,3 % per hour).
function level(m) {
  let v = 100;
  for (let t = 0; t < m; t += 1) {
    const on = BANDS.some(([a, b]) => t >= a && t < b);
    v -= on ? 0.1717 : 0.04833;
  }
  return v;
}
const batteryPts = (() => { const p = []; for (let m = 0; m <= SPAN; m += 6) p.push([m, level(m)]); p.push([SPAN, level(SPAN)]); return p; })();
const appPts = (() => { const p = []; for (let m = 0; m <= SPAN; m += 30) p.push([m, 24 * m / SPAN + 0.6 * Math.sin(m / 80)]); p.push([SPAN, 24]); return p; })();

// A time axis with level curve and optional lanes. Options: pts, ymax, h, ylabels, bands, lanes, sel, lw.
function timeline(o) {
  const ymax = o.ymax || 100, h = o.h || 150;
  const xy = (m, v) => `${m.toFixed(1)},${(100 - v / ymax * 100).toFixed(2)}`;
  const line = o.pts.map(([m, v]) => xy(m, v)).join(' ');
  const area = `0,100 ${line} ${SPAN},100`;
  const bands = (o.bands || []).map(([a, b]) => `<rect x="${a}" y="0" width="${b - a}" height="100" fill="var(--primary)" opacity=".16"/>`).join('');
  const last = o.pts[o.pts.length - 1];
  const yl = (o.ylabels || [100, 50, 0]).map((v) => `<span style="top:${100 - v / ymax * 100}%">${v}${o.unit ?? ' %'}</span>`).join('');
  const grid = (o.ylabels || [100, 50, 0]).map((v) => `<line x1="0" x2="${SPAN}" y1="${100 - v / ymax * 100}" y2="${100 - v / ymax * 100}" stroke="var(--outline-variant)" stroke-width="1" vector-effect="non-scaling-stroke"/>`).join('');
  const lanes = o.lanes || [];
  let html = `<div class="tl" style="--h:${h}px;--lw:${o.lw || 40}px">
    <div class="yl">${yl}</div>
    <div class="plot"><svg viewBox="0 0 ${SPAN} 100" preserveAspectRatio="none" role="img" aria-label="${o.label || 'Verlauf'}">
      ${grid}${bands}<polygon points="${area}" fill="var(--primary)" opacity=".14"/>
      <polyline points="${line}" fill="none" stroke="var(--primary)" stroke-width="2.5" stroke-linejoin="round" vector-effect="non-scaling-stroke"/></svg>
      <i class="dot" style="top:${100 - last[1] / ymax * 100}%"></i></div>`;
  for (const l of lanes) {
    const bars = (l.segs || []).map(([a, b]) => `<i class="${l.cls || ''}" style="left:${pc(a)};width:${((b - a) / SPAN * 100).toFixed(3)}%"></i>`).join('');
    const ticks = (l.ticks || []).map((m) => `<i class="tick" style="left:${pc(m)}"></i>`).join('');
    html += `<div class="lname">${l.name}</div><div class="lane" role="img" aria-label="${l.name}">${bars}${ticks}${l.none ? `<span class="none">${l.none}</span>` : ''}</div>`;
  }
  const xt = o.xticks || [[0, 'gestern 22:40', 'first'], [440, '06:00'], [800, '12:00'], [SPAN, '17:10', 'last']];
  html += `<div class="xl">${xt.map(([m, t, c]) => `<span class="${c || ''}" style="left:${pc(m)}">${t}</span>`).join('')}</div>`;
  if (o.sel) html += `<div class="over"><i style="left:${pc(o.sel[0])};width:${((o.sel[1] - o.sel[0]) / SPAN * 100).toFixed(3)}%"></i></div>`;
  return html + '</div>';
}

const facts = (rows) => `<dl class="facts">${rows.map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl>`;
const avatar = (n, sys) => `<span class="avatar${sys ? ' sys' : ''}" aria-hidden="true">${n[0]}</span>`;
const topbar = (title, o = {}) => `<header class="topbar">${o.back ? `<button class="iconbtn" aria-label="Zurück">${ICON.back}</button>` : ''}<h1>${title}</h1>${(o.actions || []).map(([ic, l]) => `<button class="iconbtn" aria-label="${l}">${ic}</button>`).join('')}</header>`;

const CMD = 'adb shell pm grant de.wg.metron android.permission.DUMP\nadb shell pm grant de.wg.metron android.permission.BATTERY_STATS\nadb shell pm grant de.wg.metron android.permission.PACKAGE_USAGE_STATS';
function access(intro = true) {
  return `${intro ? '<p class="intro">Alles hier ist freiwillig. Ohne Freigaben zeigt Metron Akkustand, Verlauf und Gesundheit.</p>' : ''}<div class="levels">
  <article class="level"><header><div><h3>Grundwerte</h3><p>Akkustand, Strom, Temperatur. Immer an.</p></div><span class="status ok">${ICON.check}an</span></header></article>
  <article class="level"><header><div><h3>Nutzungszugriff</h3><p>Zeit im Vordergrund, Daten je App.</p></div><span class="status miss">${ICON.close}fehlt</span></header>
    <button class="btn tonal">In Einstellungen erlauben</button></article>
  <article class="level"><header><div><h3>Tiefe Werte</h3><p>CPU, Wakelocks, Wecker, Jobs und Mobilfunk je App. Du brauchst einen von zwei Wegen.</p></div><span class="status miss">${ICON.close}fehlt</span></header>
    <section class="opt"><h4>Mit adb vom Computer</h4><p>Einmal erteilen, bleibt nach Neustarts erhalten.</p>
      <pre class="cmd">${CMD}</pre><button class="btn tonal">${ICON.copy}Kopieren</button></section>
    <section class="opt"><h4>Mit Shizuku</h4><p>Shizuku läuft: nach jedem Neustart neu verbinden</p>
      <button class="btn tonal">Mit Shizuku verbinden</button></section>
  </article>
  </div><p class="note">Metron prüft den Zugang beim nächsten Öffnen.</p>`;
}

// Replace spaces before units and inside "2 h 22 min" by no-break spaces.
function mount(html) {
  document.body.innerHTML = html;
  const w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  for (let n; (n = w.nextNode());) {
    n.nodeValue = n.nodeValue.replace(/(\d) (?=(h|min|MB|mAh|°C|%|von|Ladezyklen)(?![\p{L}]))/gu, '$1\u00a0').replace(/(\u00a0h) (\d)/g, '$1\u00a0$2');
  }
}
const view = () => (location.hash || '#start').slice(1);
