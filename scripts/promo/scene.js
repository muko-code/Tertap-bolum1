'use strict';

function mind(t) {
    fill(paper);
    const gather = ease(t, 3.95, 5.46);
    const move = ease(t, 0.72, 2.18);
    // Pull the four baselines into a shared point without letting them cross.
    group(X, Y, 1.4 * gather ** 2, 1 - gather, () => {
        const top = 1112 * ease(t, 0.82, 1.89);
        const bottom = 1224 * ease(t, 2.25, 3.6);
        rule(-784, -142, top, '#CDCBC7', 6 * unit);
        rule(784 - bottom, 142, bottom, '#CDCBC7');
        type('Zihin.', -320 * move, 0, 248 - 62 * move, black,
            { weight: 735, accent: brass, enter: phase(t, 0, 0.72) });
        type('Fikirler birikir.', -382 + 80 * ease(t, 0.82, 4.6), -244, 77, active,
            { mono: true, weight: 425, enter: phase(t, 0.82, 1.65), from: -1 });
        type('Planlar çoğalır.', 433 - 70 * ease(t, 1.78, 4.4), 22, 80, active,
            { mono: true, weight: 460, enter: phase(t, 1.78, 2.6) });
        type('Her şey birbirine karışır.', 35 + 85 * ease(t, 2.76, 4.65), 235, 81, active,
            { mono: true, weight: 400, enter: phase(t, 2.76, 3.64) });
    });
    if (t < 4.57) return;
    dive(t, 6.36, 7, 309 * ease(t, 4.57, 5.5) + 12 * ease(t, 5.5, 6.36));
    const enter = phase(t, 5.14, 5.68), leave = phase(t, 6.1, 6.46);
    type('Bir düzen', X, 478, 72, ink, { mono: true, weight: 400, enter, leave });
    type('gerekir.', X, 589, 105, paper, { weight: 700, enter, leave });
}

function brand(t, final) {
    fill(black);
    if (final) {
        const lift = ease(t, 54.9, 56.3);
        type('Zihninizi hafifletin.', X, Y - 695 * lift, 138, ink,
            { weight: 545, accent: brass, enter: phase(t, 54, 54.86) });
    }
    const lift = final ? 1 : ease(t, 8.61, 10.21);
    const settle = final ? ease(t, 56.5, 60) : ease(t, 10, 14);
    group(X, Y, 0, 1 + settle * 0.032, () => {
        ctx.translate(-X, -Y);
        monogram(t - (final ? 55.62 : 7), Y - 189 * lift, 410 - 110 * lift, final);
        type('Tertap.', X, 653, 163, paper, {
            weight: 725, accent: brass,
            enter: final ? phase(t, 56.63, 57.58) : phase(t, 9.55, 10.62),
        });
        const reach = 55 * unit * (final ? ease(t, 57.04, 57.94) : ease(t, 10.37, 11.27));
        rule(X - reach, 800, 2 * reach, border);
        if (final) {
            type('Google Play Store üzerinde.', X, 872, 58, ink,
                { mono: true, weight: 450, enter: phase(t, 57.41, 58.45) });
        } else {
            type('Düşünceleriniz için tertipli bir alan.', X, 872, 54, ink,
                { mono: true, weight: 425, enter: phase(t, 10.74, 12.04) });
        }
    });
}

const panelWidth = W / 3;
const source = document.createElement('canvas');
source.width = W;
source.height = H;

// Reveal the actual next composition through three moving cuts.
function split(t, start, end, outgoing, incoming) {
    outgoing();
    source.getContext('2d').drawImage(canvas, 0, 0);
    incoming(t);
    for (let i = 0; i < 3; i++) {
        const x = i * panelWidth;
        const p = ease(t, start + 0.13 * i, end - 0.13 * (2 - i));
        if (p === 1) continue;
        const slide = H * p;
        const flip = i === 1;
        const stretch = H * (1 + 0.16 * Math.sin(p * Math.PI));
        const top = flip ? H - slide - stretch : slide;
        ctx.drawImage(source, x, 0, panelWidth, H, x, top, panelWidth, stretch);
        if (p > 0) rule(x, flip ? H - slide : slide, panelWidth, border, flip ? 96 : 0);
    }
}

// Each plane opens from the same corner, stepping inward on a shared grid.
function library(t) {
    fill(black);
    const labels = ['Raflar.', 'Kitaplar.', 'İç içe düzen.'];
    const tones = [panel, inset, active];
    const edges = [border, '#3B3A38', '#53514E'];
    for (let i = 0; i < 3; i++) {
        const start = 15 + i * 0.79;
        const open = i === 0 ? ease(t, 13.89, 15.2) : ease(t, start - 0.68, start + 0.37);
        const x = (16 + 36 * i) * unit;
        const y = (16 + 32 * i) * unit;
        const left = lerp(W, x, open);
        const top = lerp(H, y, open);
        fill(tones[i], left, top, W - left, H - top);
        fill(edges[i], left, top, stroke, H - top);
        rule(left, top, W - left, edges[i]);
        rule(left, top, 12 * unit * open, brass);
        if (t < 15) continue;
        const p = phase(t, start, start + 1.04);
        const descend = -250 * (1 - p) ** 3 + 42 * Math.sin(3 * Math.PI * p) * (1 - p);
        clip(left, top, W - left, H - top, () => {
            type(labels[i], x + 12 * unit, y + 16 * unit + descend, i === 2 ? 138 : 105, ink,
                { align: 'left', mono: i < 2, weight: i === 2 ? 730 : 575,
                    accent: i === 2 ? brass : null, max: W - x - 24 * unit });
        });
    }
}

// Both leaves fold around the same spine. Nested straight edges replace shadows.
function spread(t) {
    const open = ease(t, 19.15, 20.65);
    const turn = ease(t, 24.46, 26);
    if (open < 1) library(t);
    else fill(paper);
    const spine = X * (1 - turn) ** 2;
    for (const side of [-1, 1]) {
        const width = side === -1 ? open * spine : X * open * (1 - turn ** 2);
        if (!width) continue;
        ctx.save();
        ctx.translate(spine, 0);
        ctx.scale(width / X, 1);
        ctx.translate(-X, 0);
        clip(side < 0 ? 0 : X - 1, 0, X + 1, H, () => {
            fill(black);
            const fold = Math.sin(Math.PI * (open - turn));
            const edge = X + side * X;
            for (let i = 0; i < 3; i++) {
                const w = (3 - i) * (16 + 48 * fold);
                fill([panel, inset, border][i], edge - side * w, 0, side * w, H);
            }
            group(X, Y, 0, 0.98 + 0.04 * ease(t, 20, 24.5), () => {
                type('Her fikir kendi rafında.', 0, -104, 82, ink,
                    { mono: true, weight: 380, enter: phase(t, 19.59, 20.64) });
                const reach = 760 * ease(t, 20.03, 21.14);
                rule(-reach, 0, 2 * reach, border, 64);
                type('Her not kendi kitabında.', 0, 118, 128, paper,
                    { weight: 690, accent: brass, enter: phase(t, 20.77, 21.9) });
            });
        });
        ctx.restore();
    }
}
// A moving hairline carries the eye across the gap between two masked lines.
function passLine(t, cut, y, color) {
    const p = phase(t, cut - 0.52, cut + 0.36);
    if (p === 0 || p === 1) return;
    const left = lerp(X - 360, X + 360, ease(p, 0.28, 1));
    const right = lerp(X - 360, X + 360, ease(p, 0, 0.72));
    fill(color, left, y - 2, right - left, 4);
}

function simplicity(t) {
    fill(paper);
    const flatten = ease(t, 34.36, 35.05);
    const insetWidth = 12 * unit * ease(t, 26, 27.18) * (1 - flatten);
    fill(ink, 0, 0, insetWidth, H);
    fill(ink, W - insetWidth, 0, insetWidth, H);
    const shots = [
        [26, 28.79, 'Göz yormayan', 'sadelik.'],
        [28.79, 31.86, 'Karmaşa yok.', 'Gereksiz kalabalık yok.'],
        [31.86, 35.05, 'Sadece siz ve', 'yazdıklarınız.'],
    ];
    for (const [a, b, first, second] of shots) {
        if (t < a || t >= b) continue;
        group(X, Y, 0, 0.97 + 0.05 * ease(t, a, b), () => {
            ctx.scale(1 + flatten * 0.07, 1 - flatten);
            type(first, 0, -118, 94, active, { mono: true, weight: 405, enter: phase(t, a, a + 0.7),
                leave: b < 35 ? phase(t, b - 0.65, b - 0.16) : 0 });
            type(second, 0, 86, 184, black, { weight: 720, accent: brass, max: 1570,
                enter: phase(t, a + 0.36, a + 1.21),
                leave: b < 35 ? phase(t, b - 0.47, b) : 0 });
        });
    }
    for (const [cut] of shots.slice(1)) passLine(t, cut, Y - 34, brass);
    if (!flatten) return;
    const edge = W * (1 - ease(t, 34.97, 36));
    fill(black, edge, 0, W - edge, H);
    fill(brass, edge * (1 - flatten) / 2, Y - 2 * flatten, edge * flatten, 4 * flatten);
}

// The text and its indented margin travel to the opposite side of the composition.
function search(t) {
    fill(black);
    const second = t >= 40.08;
    const start = second ? 40.08 : 36;
    const side = second ? 1 : -1;
    const align = second ? 'right' : 'left';
    const exit = second ? 0 : ease(t, 39.32, 40.08);
    const reach = ease(t, start, start + 0.92) * (1 - exit);
    const x = X + side * (763 - 62 * ease(t, start, start + 3.9));
    const move = (1 - arrive(phase(t, start + 0.34, start + 1.38))) * 1750;
    for (let i = 0; i < 3; i++) {
        const width = (W - 16 * unit * i) * reach;
        const left = second ? 0 : W - width;
        const y = (19 + 6 * i) * unit;
        fill([panel, '#0D0D0D', inset][i], left, y, width, H - y);
        rule(left, y, width, i === 2 ? border : hairline);
    }
    passLine(t, 40.08, Y, brass);
    type(second ? 'Düzenli yapıyla' : 'Aradığınızı', x - side * 144, 455 - exit * 660, 157, paper,
        { align, weight: 690, max: 1436, from: -1, enter: phase(t, start, start + 0.89) });
    type(second ? 'hızla ulaşın.' : 'saniyeler içinde bulun.', x - side * 144 + side * (move + 1700 * exit),
        659, 90, ink, { align, mono: true, weight: 415, accent: brass, max: 1380 });
}

const copy = [
    ['PDF dahil', 'üç farklı', 'çıktı seçeneği.'],
    ['Tek dokunuşla', 'düzenli', 'belgeler.'],
    ['Paylaşmaya', 'hazır', 'çıktılar.'],
];

// Three stacks lift in reading order. Their sheet edges come into register
// before the two outside stacks slide under the centre one.
function outputPanels(t) {
    const close = ease(t, 51.25, 52.61);
    const merge = ease(t, 52.05, 53.16);
    fill(paper);
    for (const i of [0, 2, 1]) {
        const start = 45 + i * 1.37;
        const middle = i === 1;
        const lift = ease(t, start - 0.46, start + 0.83);
        const x = X + (i - 1) * panelWidth * (1 - merge);
        const y = Y + (1 - close) * ((1 - lift) * 80 + (middle ? -32 : 32));
        const w = lerp(70 * unit, panelWidth, close) * (middle ? 1 : 1 - merge);
        const h = lerp(94 * unit, panelWidth, close) * (middle ? 1 : 1 - merge);
        if (w <= 0) continue;
        const step = (1 - close) * (12 + 8 * lift);
        const radius = w / 2 * ease(close, 0.24, 1);
        group(x, y, 0, 1, () => {
            for (let k = 2; k >= 0; k--) {
                const left = -w / 2 + (k - 1) * step;
                const top = -h / 2 + (1 - k) * step;
                ctx.beginPath();
                ctx.roundRect(left, top, w, h, radius);
                ctx.fillStyle = [middle ? black : ink, active, muted][k];
                ctx.fill();
                if (k && close < 1) {
                    ctx.strokeStyle = paper;
                    ctx.lineWidth = stroke * (1 - close);
                    ctx.stroke();
                }
            }
            const scale = (1 - close) * (0.96 + 0.05 * ease(t, start, 51.25));
            group(-step, step, 0, scale, () => {
                const color = middle ? ink : black;
                rule(-232, -230, 464, middle ? border : '#BAB8B3', 80 * lift);
                rule(-232, 230, 464, middle ? border : '#BAB8B3');
                copy[i].forEach((text, line) => {
                    const cue = start + line * 0.21;
                    type(text, -232, (line - 1) * 100, line === 2 ? 84 : 59, color,
                        { align: 'left', mono: line < 2, weight: line === 2 ? 705 : 450,
                            accent: middle ? brass : null, enter: phase(t, cue, cue + 0.75), max: 464 });
                });
            });
        });
    }
    if (close === 1) dive(t, 53.3, 54, panelWidth / 2 + 11 * ease(t, 52.61, 53.3));
}

window.prepare = async () => {
    await Promise.all([prepareType(), prepareMark()]);
};

window.renderFrame = frameIndex => {
    if (!Number.isInteger(frameIndex) || frameIndex < 0 || frameIndex >= 1800)
        throw new RangeError('Geçersiz kare numarası');
    ctx.reset();
    const t = frameIndex / 30;
    if (t < 7) mind(t);
    else if (t < 13.63) brand(t, false);
    else if (t < 15) split(t, 13.63, 15, () => brand(t, false), library);
    else if (t < 19.15) library(t);
    else if (t < 26) spread(t);
    else if (t < 36) simplicity(t);
    else if (t < 43.52) search(t);
    else if (t < 45) split(t, 43.52, 45, () => search(t), outputPanels);
    else if (t < 54) outputPanels(t);
    else brand(t, true);
};
