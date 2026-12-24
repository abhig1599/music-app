// Makes the three short tunes that come with the app: node tools/tunes.js <folder>. Everything is computed here, nothing is sampled.
const fs = require('fs'), R = 44100, dir = process.argv[2]
const hz = n => 440 * 2 ** ((n - 69) / 12), TAU = Math.PI * 2
function tune(name, secs, bpm, chords, scale, seed) {
  const N = secs * R, L = new Float32Array(N), Rr = new Float32Array(N), beat = 60 / bpm
  let s = seed; const rnd = () => (s = (s * 16807) % 2147483647) / 2147483647
  const add = (at, len, pan, f) => { const a = Math.floor(at * R), n = Math.min(Math.floor(len * R), N - a); for (let i = 0; i < n; i++) { const v = f(i / R); L[a + i] += v * (1 - pan); Rr[a + i] += v * pan } }
  for (let b = 0, t = 0; t < secs; b++, t = b * beat) {
    const bar = Math.floor(b / 4), chord = chords[bar % chords.length], grow = Math.min(1, (bar + 1) / 4), last = t > secs - 5
    if (b % 4 === 0) chord.forEach((n, k) => add(t, beat * 4.4, 0.3 + 0.13 * k, x => 0.05 * Math.min(1, x * 3) * Math.min(1, Math.max(0, beat * 4.4 - x)) * (Math.sin(TAU * hz(n) * x) + 0.4 * Math.sin(TAU * hz(n) * 2.003 * x))))
    if (bar >= 1 && !last) for (let e = 0; e < 2; e++) if (rnd() < 0.75) { const n = chord[0] % 12 + 72 + scale[Math.floor(rnd() * scale.length)], p = 0.25 + 0.5 * rnd(); add(t + e * beat / 2, 1.1, p, x => 0.11 * grow * Math.exp(-4.5 * x) * Math.min(1, x * 200) * (Math.sin(TAU * hz(n) * x) + 0.3 * Math.sin(TAU * hz(n) * 3 * x) * Math.exp(-9 * x))) }
    if (bar >= 2 && !last) { add(t, 0.3, 0.5, x => 0.42 * Math.exp(-13 * x) * Math.sin(TAU * (48 * x + 9 * (1 - Math.exp(-28 * x))))); add(t + beat / 2, 0.06, 0.58, x => 0.05 * Math.exp(-70 * x) * (rnd() * 2 - 1)) }
    if (bar >= 1 && b % 2 === 0) add(t, beat * 1.7, 0.5, x => 0.16 * Math.exp(-1.6 * x) * Math.min(1, x * 90) * Math.sin(TAU * hz(chord[0] - 12) * x))
  }
  const out = Buffer.alloc(44 + N * 4); out.write('RIFF', 0); out.writeUInt32LE(36 + N * 4, 4); out.write('WAVEfmt ', 8); out.writeUInt32LE(16, 16); out.writeUInt16LE(1, 20); out.writeUInt16LE(2, 22); out.writeUInt32LE(R, 24); out.writeUInt32LE(R * 4, 28); out.writeUInt16LE(4, 32); out.writeUInt16LE(16, 34); out.write('data', 36); out.writeUInt32LE(N * 4, 40)
  for (let i = 0; i < N; i++) { const fade = Math.min(1, (N - i) / (3 * R)); out.writeInt16LE(Math.tanh(L[i] * 1.5) * fade * 30000 | 0, 44 + i * 4); out.writeInt16LE(Math.tanh(Rr[i] * 1.5) * fade * 30000 | 0, 46 + i * 4) }
  fs.writeFileSync(`${dir}/${name}.wav`, out)
}
tune('night_drive', 48, 100, [[45, 52, 57, 60], [41, 48, 57, 60], [48, 55, 60, 64], [43, 50, 59, 62]], [0, 3, 5, 7, 10], 11)
tune('paper_boats', 45, 84, [[48, 55, 64, 67], [45, 52, 60, 64], [41, 53, 57, 60], [43, 50, 55, 59]], [0, 2, 4, 7, 9], 29)
tune('slow_orbit', 52, 68, [[50, 57, 62, 65], [46, 53, 58, 62], [41, 53, 57, 60], [48, 55, 60, 64]], [0, 2, 3, 7, 10], 53)
