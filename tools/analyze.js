// Summarises rig results: node tools/analyze.js <label> [<label> ...]
// Reads rig-work/client/results/<label>/frames.csv and events.csv.
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..', 'rig-work', 'client', 'results');

function load(label) {
	const lines = fs.readFileSync(path.join(root, label, 'frames.csv'), 'utf8').trim().split('\n').slice(1);
	const frames = lines.map(l => {
		const [time, phase, x, limb, gameTime, sun, red, frameMs] = l.split(',');
		return { time: +time, phase, x: +x, limb: +limb, gameTime: +gameTime, sun: +sun, red: red === 'true', frameMs: +frameMs };
	});
	const events = {};
	for (const l of fs.readFileSync(path.join(root, label, 'events.csv'), 'utf8').trim().split('\n')) {
		const [t, name] = l.trim().split(',');
		events[name] = +t;
	}
	return { frames, events };
}

const pct = (values, p) => {
	if (!values.length) return NaN;
	const sorted = [...values].sort((a, b) => a - b);
	return sorted[Math.min(sorted.length - 1, Math.floor(p / 100 * sorted.length))];
};
const mean = v => v.reduce((a, b) => a + b, 0) / v.length;

function motion(frames, phase) {
	// Skip the first 3 s of each phase so transitions do not count, and the turnaround points of the walk.
	const f = frames.filter(r => r.phase === phase && !isNaN(r.x));
	const start = f.length ? f[0].time + 3 : 0;
	const speeds = [];
	let frozen = 0, backwards = 0, total = 0;
	for (let i = 1; i < f.length; i++) {
		if (f[i].time < start) continue;
		const dt = f[i].time - f[i - 1].time;
		if (dt <= 0) continue;
		const v = (f[i].x - f[i - 1].x) / dt;
		const edge = Math.abs(f[i].x) > 7.3;
		if (edge) continue;
		total++;
		speeds.push(Math.abs(v));
		if (Math.abs(v) < 1e-6) frozen++;
	}
	// The pig walks one way for 80 ticks, so look for direction reversals in the middle of the track.
	for (let i = 2; i < f.length; i++) {
		if (f[i].time < start || Math.abs(f[i].x) > 6) continue;
		const a = f[i - 1].x - f[i - 2].x, b = f[i].x - f[i - 1].x;
		if (a * b < -1e-9) backwards++;
	}
	const m = mean(speeds);
	const sd = Math.sqrt(mean(speeds.map(s => (s - m) ** 2)));
	return { frames: total, frozenPct: 100 * frozen / total, speedCv: sd / m, p99Speed: pct(speeds, 99), meanSpeed: m, reversals: backwards };
}

function clock(frames, phase) {
	const f = frames.filter(r => r.phase === phase);
	let backJumps = 0, maxBack = 0, sunBack = 0;
	for (let i = 1; i < f.length; i++) {
		const d = f[i].gameTime - f[i - 1].gameTime;
		if (d < -0.01) { backJumps++; maxBack = Math.max(maxBack, -d); }
		if (f[i].sun < f[i - 1].sun - 1e-4 && f[i - 1].sun - f[i].sun < 180) sunBack++;
	}
	const seconds = f.length ? f[f.length - 1].time - f[0].time : 0;
	const rate = seconds ? (f[f.length - 1].gameTime - f[0].gameTime) / seconds : NaN;
	return { backJumpsPerMin: 60 * backJumps / seconds, maxBackTicks: maxBack, sunBackwardFrames: sunBack, visualTicksPerSecond: rate };
}

function limbs(frames, phase) {
	const f = frames.filter(r => r.phase === phase && !isNaN(r.limb));
	const start = f.length ? f[0].time + 3 : 0;
	const rates = [];
	for (let i = 1; i < f.length; i++) {
		if (f[i].time < start) continue;
		const dt = f[i].time - f[i - 1].time;
		const d = Math.abs(f[i].limb - f[i - 1].limb);
		if (dt > 0 && d < 5) rates.push(d / dt);
	}
	return { limbCyclePerSecond: mean(rates) };
}

function hit(frames, events) {
	if (events.attack === undefined) return {};
	const first = frames.find(r => r.time >= events.attack && r.red);
	return { attackToFlashMs: first ? Math.round((first.time - events.attack) * 1000) : null };
}

function frameTimes(frames, phase) {
	const ms = frames.filter(r => r.phase === phase).map(r => r.frameMs).filter(v => v > 0 && v < 1000);
	return { meanFrameMs: mean(ms), p99FrameMs: pct(ms, 99) };
}

const fmt = v => typeof v === 'number' ? (Number.isInteger(v) ? String(v) : v.toFixed(3)) : String(v);
for (const label of process.argv.slice(2)) {
	const { frames, events } = load(label);
	console.log(`\n## ${label}`);
	for (const phase of ['STEADY', 'LOW_TPS', 'JITTER']) {
		const row = { ...motion(frames, phase), ...limbs(frames, phase), ...clock(frames, phase), ...frameTimes(frames, phase) };
		console.log(phase.padEnd(8), Object.entries(row).map(([k, v]) => `${k}=${fmt(v)}`).join(' '));
	}
	const e = events;
	const timing = {
		breakRevertMs: e['break-reverted'] - e['break'],
		placeRevertMs: e['place-reverted'] - e['place'],
		clickPredicted: e['click-predicted'] !== undefined,
		clickRevertMs: e['click-reverted'] - e['click'],
		...hit(frames, e),
	};
	console.log('ACTIONS ', Object.entries(timing).map(([k, v]) => `${k}=${typeof v === 'number' && !Number.isInteger(v) ? Math.round(v * 1000) : v}`).join(' '));
}
