// Draws the README pictures in docs/images from the test rig's recorded runs
// (rig-work/client/results/baseline and /milo, see docs/results.md). Charts use the
// recorded frames only; nothing is smoothed, scaled per series or made up.
//   node tools/readme-images.js
const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const out = path.join(root, 'docs', 'images');
const results = path.join(root, 'rig-work', 'client', 'results');
fs.mkdirSync(out, { recursive: true });

const C = {
  bg: '#0d1117', card: '#161b22', line: '#30363d', text: '#e6edf3', muted: '#8b949e',
  vanilla: '#f0883e', milo: '#3fb950', accent: '#58a6ff',
};
const FONT = `font-family="Segoe UI, Helvetica, Arial, sans-serif"`;

function frame(w, h, body) {
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}" ${FONT}>
<rect width="${w}" height="${h}" rx="14" fill="${C.bg}"/>
<rect x="0.5" y="0.5" width="${w - 1}" height="${h - 1}" rx="14" fill="none" stroke="${C.line}"/>
${body}
</svg>
`;
}
const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;');
const text = (x, y, s, { size = 16, color = C.text, weight = 400, anchor = 'start' } = {}) =>
  `<text x="${x}" y="${y}" font-size="${size}" fill="${color}" font-weight="${weight}" text-anchor="${anchor}">${esc(s)}</text>`;

function readFrames(run) {
  const file = path.join(results, run, 'frames.csv');
  if (!fs.existsSync(file)) throw new Error(`missing ${file}: run the rig first (docs/results.md)`);
  return fs.readFileSync(file, 'utf8').trim().split('\n').slice(1).map((l) => {
    const [time, phase, x, limb, gameTime] = l.split(',');
    return { t: +time, phase, x: +x, g: +gameTime };
  });
}

/** The first window of the given length in the phase where the pig moves one way, away from its turns. */
function window(rows, phase, from, length) {
  const inPhase = rows.filter((r) => r.phase === phase && r.t >= from && Number.isFinite(r.x));
  for (let i = 0; i < inPhase.length; i++) {
    const start = inPhase[i].t;
    const part = inPhase.filter((r) => r.t >= start && r.t <= start + length);
    if (part.length < 20 || part[part.length - 1].t - start < length * 0.98) continue;
    if (part.some((r) => Math.abs(r.x) > 6.8)) continue;
    const dir = Math.sign(part[part.length - 1].x - part[0].x);
    if (dir !== 0 && part.every((r, k) => k === 0 || Math.sign(r.x - part[k - 1].x) !== -dir)) return part;
  }
  throw new Error(`no clean ${length}s window in ${phase}`);
}

function chart({ title, subtitle, series, yLabel, w = 1100, h = 420, file, note }) {
  const L = 80, R = 30, T = 96, B = 64;
  const pw = w - L - R, ph = h - T - B;
  const all = series.flatMap((s) => s.points);
  const tMax = Math.max(...all.map((p) => p[0]));
  const yMin = Math.min(...all.map((p) => p[1])), yMax = Math.max(...all.map((p) => p[1]));
  const sx = (t) => L + (t / tMax) * pw;
  const sy = (v) => T + ph - ((v - yMin) / (yMax - yMin || 1)) * ph;
  let body = text(28, 42, title, { size: 22, weight: 600 }) + text(28, 68, subtitle, { size: 14, color: C.muted });
  for (let i = 0; i <= 4; i++) {
    const y = T + (ph * i) / 4;
    body += `<line x1="${L}" x2="${L + pw}" y1="${y}" y2="${y}" stroke="${C.line}" stroke-width="1"/>`;
  }
  const step = tMax > 2 ? 0.5 : 0.25;
  for (let t = 0; t <= tMax + 1e-9; t += step) {
    body += text(sx(t), T + ph + 24, `${t.toFixed(2).replace(/0$/, '')} s`, { size: 12, color: C.muted, anchor: 'middle' });
  }
  body += `<text transform="translate(${L - 22} ${T + ph / 2}) rotate(-90)" font-size="13" fill="${C.muted}" text-anchor="middle">${esc(yLabel)}</text>`;
  series.forEach((s, i) => {
    const d = s.points.map((p, k) => `${k ? 'L' : 'M'}${sx(p[0]).toFixed(1)} ${sy(p[1]).toFixed(1)}`).join(' ');
    body += `<path d="${d}" fill="none" stroke="${s.color}" stroke-width="2.6" stroke-linejoin="round"/>`;
    const lx = w - 360 + i * 175;
    body += `<rect x="${lx}" y="30" width="14" height="14" rx="3" fill="${s.color}"/>` + text(lx + 22, 42, s.name, { size: 14 });
  });
  if (note) body += text(w - 30, h - 18, note, { size: 12, color: C.muted, anchor: 'end' });
  fs.writeFileSync(path.join(out, file), frame(w, h, body));
}

const vanilla = readFrames('baseline');
const milo = readFrames('milo');
const NOTE = 'Recorded by the test rig, one point per frame (docs/results.md)';

// 1. A walking pig on a 10 TPS server: position over 1.5 s.
const rel = (part, key) => part.map((r) => [r.t - part[0].t, Math.abs(r[key] - part[0][key])]);
chart({
  file: 'motion-low-tps.svg',
  title: 'A walking pig on a 10 TPS server',
  subtitle: 'Distance walked as drawn on screen. Vanilla freezes for every missing tick, then jumps on.',
  yLabel: 'blocks walked',
  series: [
    { name: 'Vanilla', color: C.vanilla, points: rel(window(vanilla, 'LOW_TPS', 30, 1.5), 'x') },
    { name: 'With Milo', color: C.milo, points: rel(window(milo, 'LOW_TPS', 30, 1.5), 'x') },
  ],
  note: NOTE,
});

// 2. The same pig with ±120 ms network jitter.
chart({
  file: 'motion-jitter.svg',
  title: 'The same pig with ±120 ms of network jitter',
  subtitle: 'Updates arrive bunched and late. Milo plays them back over the time they really took.',
  yLabel: 'blocks walked',
  series: [
    { name: 'Vanilla', color: C.vanilla, points: rel(window(vanilla, 'JITTER', 64, 1.5), 'x') },
    { name: 'With Milo', color: C.milo, points: rel(window(milo, 'JITTER', 64, 1.5), 'x') },
  ],
  note: NOTE,
});

// 3. Drawn game time (sun, clouds, animations) on a 10 TPS server.
function clock(rows) {
  const part = rows.filter((r) => r.phase === 'LOW_TPS' && r.t >= 34 && r.t <= 38);
  return part.map((r) => [r.t - part[0].t, r.g - part[0].g]);
}
chart({
  file: 'clock-low-tps.svg',
  title: 'Sky and animation time on a 10 TPS server',
  subtitle: 'Vanilla runs ahead, then is pulled back about every two seconds: the sun rocks and clouds stutter.',
  yLabel: 'game ticks drawn',
  series: [
    { name: 'Vanilla', color: C.vanilla, points: clock(vanilla) },
    { name: 'With Milo', color: C.milo, points: clock(milo) },
  ],
  note: NOTE,
});

// 4. Results at a glance, numbers from docs/results.md.
{
  const w = 1100, h = 300;
  const cards = [
    ['Frames frozen', 'pig at 10 TPS', '47.6 %', '0.04 %'],
    ['Frames frozen', 'with ±120 ms jitter', '11.2 %', '0 %'],
    ['Sky jumps back', 'per minute at 10 TPS', '31.2', '0'],
    ['Hit flash shows', 'after attacking, 100 ms ping', '259 ms', '2 ms'],
  ];
  let body = text(28, 44, 'Measured: vanilla vs. Milo', { size: 22, weight: 600 })
    + text(28, 70, 'Same scripted test run twice, once without Milo and once with it.', { size: 14, color: C.muted });
  const cw = (w - 56 - 3 * 16) / 4;
  cards.forEach(([head, sub, v, m], i) => {
    const x = 28 + i * (cw + 16), y = 96;
    body += `<rect x="${x}" y="${y}" width="${cw}" height="168" rx="10" fill="${C.card}" stroke="${C.line}"/>`;
    body += text(x + 18, y + 32, head, { size: 16, weight: 600 }) + text(x + 18, y + 52, sub, { size: 12, color: C.muted });
    body += text(x + 18, y + 96, 'Vanilla', { size: 12, color: C.muted }) + text(x + cw - 18, y + 96, v, { size: 22, color: C.vanilla, weight: 600, anchor: 'end' });
    body += text(x + 18, y + 140, 'Milo', { size: 12, color: C.muted }) + text(x + cw - 18, y + 140, m, { size: 22, color: C.milo, weight: 600, anchor: 'end' });
  });
  body += text(w - 30, h - 14, 'Full method and every number: docs/results.md', { size: 12, color: C.muted, anchor: 'end' });
  fs.writeFileSync(path.join(out, 'results.svg'), frame(w, h, body));
}

// 5. How it works: the same click with and without Milo.
{
  const w = 1100, h = 420;
  const L = 200, span = 820;
  let body = text(28, 44, 'Your click, with and without Milo', { size: 22, weight: 600 })
    + text(28, 70, 'Both rows send the server exactly the same packets at the same moment.', { size: 14, color: C.muted });
  const row = (y, label, color, items) => {
    body += text(28, y + 6, label, { size: 16, weight: 600, color });
    body += `<line x1="${L}" x2="${L + span}" y1="${y}" y2="${y}" stroke="${C.line}" stroke-width="2"/>`;
    for (const [at, title, sub, c] of items) {
      const x = L + at * span;
      body += `<circle cx="${x}" cy="${y}" r="8" fill="${c}"/>`;
      body += text(x, y - 20, title, { size: 14, weight: 600, anchor: at > 0.9 ? 'end' : at < 0.05 ? 'start' : 'middle' });
      if (sub) body += text(x, y + 30, sub, { size: 12, color: C.muted, anchor: at > 0.9 ? 'end' : at < 0.05 ? 'start' : 'middle' });
    }
  };
  // Bracket for one round trip.
  body += `<path d="M${L} 120 L${L} 112 L${L + span} 112 L${L + span} 120" fill="none" stroke="${C.muted}" stroke-dasharray="4 4"/>`;
  body += text(L + span / 2, 104, 'one round trip to the server (your ping)', { size: 12, color: C.muted, anchor: 'middle' });
  row(180, 'Vanilla', C.vanilla, [
    [0, 'You click', 'packet sent', C.muted],
    [1, 'You see it', 'after the server answers', C.vanilla],
  ]);
  body += `<rect x="${L + 14}" y="174" width="${span - 28}" height="12" rx="6" fill="${C.vanilla}" opacity="0.18"/>`;
  body += text(L + span / 2, 214, 'waiting: nothing happens on screen', { size: 12, color: C.vanilla, anchor: 'middle' });
  row(300, 'With Milo', C.milo, [
    [0, 'You click and see it', 'same packet sent', C.milo],
    [1, 'Server answers', 'kept, or eased back if refused', C.accent],
  ]);
  body += `<rect x="${L + 14}" y="294" width="${span - 28}" height="12" rx="6" fill="${C.milo}" opacity="0.18"/>`;
  body += text(L + span / 2, 334, 'already playing: arrow flying, chest opening, item dropping', { size: 12, color: C.milo, anchor: 'middle' });
  body += `<rect x="28" y="364" width="${w - 56}" height="36" rx="8" fill="${C.card}" stroke="${C.line}"/>`;
  body += text(w / 2, 387, 'The server always has the final say. Anything it refuses is put back smoothly.', { size: 14, anchor: 'middle' });
  fs.writeFileSync(path.join(out, 'how-it-works.svg'), frame(w, h, body));
}

// 6. Banner.
{
  const w = 1280, h = 300;
  let blocks = '';
  // A row of blocks that goes from scattered (lag) to an even line (smooth).
  for (let i = 0; i < 22; i++) {
    const x = 690 + i * 26;
    const jitter = i < 11 ? [0, -26, 8, -14, 20, -6, 14, -22, 4, -10, 0][i] : 0;
    const y = 180 + jitter;
    const color = i < 11 ? C.vanilla : C.milo;
    blocks += `<rect x="${x}" y="${y}" width="20" height="20" rx="3" fill="${color}" opacity="${i < 11 ? 0.35 + i * 0.04 : 0.95}"/>`;
  }
  const body = `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#0d1117"/><stop offset="1" stop-color="#132a1c"/></linearGradient></defs>
<rect width="${w}" height="${h}" rx="14" fill="url(#g)"/>
${text(64, 150, 'Milo', { size: 104, weight: 700 })}
${text(68, 200, 'Server lag, smoothed out.', { size: 30, color: C.text })}
${text(68, 236, 'A client-side Fabric mod. Visual only: the server sees a vanilla client.', { size: 18, color: C.muted })}
${blocks}
${text(690, 140, 'lag', { size: 14, color: C.vanilla })}
${text(1258, 140, 'Milo', { size: 14, color: C.milo, anchor: 'end' })}`;
  fs.writeFileSync(path.join(out, 'banner.svg'), frame(w, h, body));
}

console.log('wrote', fs.readdirSync(out).join(', '));
