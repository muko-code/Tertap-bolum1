'use strict';

function mind(t) {
    velvet(t);
    const swirl = ease(t, 3.95, 5.46);
    const mix = ease(t, 4.57, 5.5);
    const radius = 283 + 7 * sin(t * 5);
    // Four text baselines follow a common rotating plane, maintaining their separation.
    group(X, Y, 5.4 * swirl ** 2, 1 - swirl, () => {
        for (let i = 0; i < 9; i++) {
            const turn = -0.21 + i * 0.05 + sin(t * 0.86) * 0.19;
            const r = 870 + i * 45, h = 490 + i * 16;
            group(0, 0, turn, 1, () => {
                ctx.beginPath();
                ctx.ellipse(0, 0, r, h, 0, 0, tau);
                ctx.strokeStyle = i === 0 ? '#ffc4709c' : '#85edda4a';
                ctx.lineWidth = 1.4;
                ctx.stroke();
                const a = t * 0.6 + i * 2.3;
                spark(cos(a) * r, sin(a) * h, 9, gold);
            });
        }
        const move = ease(t, 0.72, 2.18);
        type('Zihin.', -310 * move, 0, 238 - 48 * move, gold, { face: serif, enter: phase(t, 0, 0.72) });
        type('Fikirler birikir.', -360 + 58 * sin(t), -238 + 18 * sin(t * 2), 96, ivory,
            { enter: phase(t, 0.82, 1.65), from: -1 });
        type('Planlar çoğalır.', 380 + 26 * cos(t * 2), 24 * cos(t), 89, ivory,
            { enter: phase(t, 1.78, 2.6) });
        type('Her şey birbirine karışır.', 90 + 74 * cos(t), 240 + 26 * sin(t), 91, '#a8f4d9',
            { enter: phase(t, 2.76, 3.64) });
    });
    if (t < 4.18) return;
    if (t < 5.55) {
        for (let i = 0; i < 6; i++) {
            const a = i * tau / 6 + swirl * 5;
            const distance = 520 * (1 - mix);
            const r = (32 + 89 * mix) * sin(Math.PI * phase(t, 4.18, 5.55));
            group(X + distance * cos(a), Y + distance * sin(a), a, r, () => {
                liquidPath(t + i, 1.25);
                ctx.fillStyle = [gold, '#47d6b7', '#ff8b52'][i % 3];
                ctx.fill();
            });
        }
    }
    dive(t, 6.36, 7, radius * mix, () => velvet(t, true));
    const enter = phase(t, 5.14, 5.68), leave = phase(t, 6.1, 6.46);
    type('Bir düzen', X, 487, 81, ink, { enter, leave });
    type('gerekir.', X, 590, 98, ink, { face: serif, enter, leave });
}

function brand(t, final) {
    velvet(t, !final);
    if (final) {
        const lift = ease(t, 54.9, 56.3);
        type('Zihninizi hafifletin.', X, Y - 695 * lift, 135, gold,
            { face: serif, enter: phase(t, 54, 54.86) });
        monogram(t, t - 55.62, 347, 290, true);
        type('Tertap.', X, 727, 166, ivory, { face: serif, weight: 565, enter: phase(t, 56.63, 57.58) });
        type('Google Play Store üzerinde.', X, 888, 63, gold, { enter: phase(t, 57.41, 58.45), weight: 510 });
        return;
    }
    const lift = ease(t, 8.61, 10.21);
    monogram(t, t - 7, Y - 198 * lift, 413 - 148 * lift, false);
    type('Tertap.', X, 706, 171, ivory, { face: serif, weight: 565, enter: phase(t, 9.55, 10.62) });
    type('Düşünceleriniz için tertipli bir alan.', X, 877, 68, gold,
        { enter: phase(t, 10.74, 12.04), weight: 480 });
}

const shelves = [
    ['#084555', '#149789', ivory, '#7de0bf'],
    ['#ffca66', '#ff9952', ink, '#fff3ac'],
    ['#ac3747', '#e46348', ivory, '#ffb773'],
];
const formats = [
    ['#f4a443', '#ffda7b', ink, '#fff0ac'],
    ['#813957', '#d44841', ivory, '#ff996c'],
    ['#08797a', '#0b4055', ivory, '#75ebd1'],
];
const panelWidth = W / 3;

function panel(i, t, colors) {
    const [top, bottom, , edge] = colors[i];
    const x = i * panelWidth;
    fill(linear(x, 0, x + panelWidth, H, top, bottom), x - 1, 0, panelWidth + 2, H);
    const sway = sin(i * 3 + t * 0.94);
    for (let k = 0; k < 2; k++) {
        const cx = x + panelWidth * (0.5 + 0.13 * sway * (k ? 1 : -1));
        const cy = k ? 1200 : -120;
        for (let j = 0; j < 10; j++) {
            const r = 324 + 12 * j + 30 * sin(t + i + 2 * k);
            ring(cx, cy, r, edge + (j === 9 ? '94' : '40'), j === 9 ? 2 : 1.3);
        }
        spark(cx, cy + (k ? -1 : 1) * (432 + 30 * sin(t + i + 2 * k)), 13, edge);
    }
}

const source = document.createElement('canvas');
source.width = W;
source.height = H;

// Vertical pleats carry the outgoing artwork with them, then stretch into columns.
function split(t, start, end, colors, outgoing) {
    outgoing();
    source.getContext('2d').drawImage(canvas, 0, 0);
    for (let i = 0; i < 3; i++) {
        const x = i * panelWidth;
        const p = ease(t, start + 0.13 * i, end - 0.13 * (2 - i));
        const slide = H * p;
        const flip = i === 1;
        clip(x, 0, panelWidth, H, () => {
            panel(i, t, colors);
            if (p === 1) return;
            const stretch = H * (1 + 0.36 * sin(p * Math.PI));
            const top = flip ? H - slide - stretch : slide;
            ctx.drawImage(source, x, 0, panelWidth, H, x, top, panelWidth, stretch);
            fill(gold, x, (flip ? H - slide : slide) - 4, panelWidth, 8);
        });
    }
}

function library(t) {
    const labels = ['Raflar.', 'Kitaplar.', 'İç içe düzen.'];
    for (let i = 0; i < 3; i++) {
        const x = i * panelWidth, start = 15 + i * 0.79;
        clip(x, 0, panelWidth, H, () => {
            panel(i, t, shelves);
            const p = phase(t, start, start + 1.04);
            const y = Y - 700 * (1 - p) ** 3 + 54 * sin(3 * Math.PI * p) * (1 - p);
            type(labels[i], x + panelWidth / 2, y, 122, shelves[i][2],
                { face: i === 1 ? serif : sans, weight: 600, max: 542 });
        });
    }
}

// The left and right leaves share a hinge. Artwork and ink foreshorten together.
function spread(t) {
    const open = ease(t, 19.15, 20.65);
    const turn = ease(t, 24.46, 26);
    if (open < 1) library(t);
    if (turn > 0) warm(t);
    const spine = X * (1 - turn) ** 2;
    for (const side of [-1, 1]) {
        const width = side === -1 ? open * spine : X * open * (1 - turn ** 2);
        if (!width) continue;
        ctx.save();
        ctx.translate(spine, 0);
        ctx.scale(width / X, 1);
        ctx.translate(-X, 0);
        clip(side < 0 ? 0 : X - 1, 0, X + 1, H, () => {
            fill(linear(0, 0, W, H, '#602344', '#90213c', '#b34438'));
            waves(t, honey, 149);
            waves(t + 2, honey, 126, true);
            type('Her fikir kendi rafında.', X, 448, 122, ivory,
                { enter: phase(t, 19.59, 20.64) });
            type('Her not kendi kitabında.', X, 636, 121, gold,
                { face: serif, enter: phase(t, 20.77, 21.9) });
            const bend = 0.1 + 0.85 * sin(Math.PI * (open - turn));
            const shade = linear(X, 0, X + side * X, 0, '#341327b5', '#ffc07850', '#77153720', '#52173777');
            ctx.globalAlpha = bend;
            fill(shade);
        });
        ctx.restore();
    }
}

function warm(t) {
    fill(linear(0, H, W, 0, '#ffc777', '#ffebbd', '#fff0cd'));
    waves(t, honey, 168);
    waves(t + 1.3, honey, 106, true);
}

function simplicity(t) {
    warm(t);
    const flatten = ease(t, 34.36, 35.05);
    ctx.save();
    ctx.translate(X, Y);
    ctx.scale(1 + flatten * 0.13, 1 - flatten);
    const shots = [
        [26, 28.79, 'Göz yormayan', 'sadelik.'],
        [28.79, 31.86, 'Karmaşa yok.', 'Gereksiz kalabalık yok.'],
        [31.86, 35.05, 'Sadece siz ve', 'yazdıklarınız.'],
    ];
    for (const [a, b, first, second] of shots) {
        if (t < a || t >= b) continue;
        type(first, 0, -100, 118, ink, { enter: phase(t, a, a + 0.7),
            leave: b < 35 ? phase(t, b - 0.65, b - 0.16) : 0 });
        type(second, 0, 91, 159, rust, { face: serif, max: 1530, enter: phase(t, a + 0.36, a + 1.21),
            leave: b < 35 ? phase(t, b - 0.47, b) : 0 });
    }
    ctx.restore();
    if (!flatten) return;
    const pull = ease(t, 34.97, 36);
    const edge = W * (1 - pull);
    clip(edge, 0, W - edge, H, () => search(t));
    const length = 850 * flatten * (1 - pull);
    const middle = edge * 0.5;
    glow(edge, Y, 200, '#ffe981a0');
    fill(linear(middle - length, Y, middle + length, Y, '#e48439', ivory, '#ffae31'),
        middle - length, Y - flatten * 4, 2 * length, 8 * flatten);
    spark(middle + length, Y, 35 * flatten * (1 - pull), ivory);
}

function search(t) {
    fill(linear(0, 0, W, H, '#302955', '#473460', '#1e2851'));
    const focus = ease(t, 39.33, 40.79);
    const cx = lerp(1600, 285, focus) + 45 * cos(t * 1.9);
    const cy = 460 + 81 * sin(t * 1.45);
    glow(cx, cy, 892, '#b75279a6');
    for (let i = 0; i < 19; i++) {
        const a = t * 0.71 + i * 0.12;
        const r = 148 + i * 32 + 50 * sin(t * 1.82 + i * 0.31);
        ring(cx, cy, r, i % 6 === 0 ? '#f9ad7fb0' : '#f3a2a53d', 1.4, a, a + 5.7);
        if (i % 6 === 0) spark(cx + cos(a) * r, cy + sin(a) * r, 12, gold);
    }
    if (t < 36) return;
    const second = t >= 40.08;
    const start = second ? 40.08 : 36;
    const side = second ? 1 : -1;
    const x = X + side * 204;
    glow(x, Y, 804, '#3023489c');
    const exit = second ? 0 : ease(t, 39.32, 40.08);
    const move = (1 - arrive(phase(t, start + 0.34, start + 1.38))) * 1750;
    type(second ? 'Düzenli yapıyla' : 'Aradığınızı', x, 433 - exit * 660, 136, ivory,
        { weight: 585, from: -1, enter: phase(t, start, start + 0.89) });
    type(second ? 'hızla ulaşın.' : 'saniyeler içinde bulun.', x + side * (move + 1700 * exit),
        622, 139, '#ffbd86', { face: serif, max: 1310 });
}

const copy = [
    ['PDF dahil', 'üç farklı', 'çıktı seçeneği.'],
    ['Tek dokunuşla', 'düzenli', 'belgeler.'],
    ['Paylaşmaya', 'hazır', 'çıktılar.'],
];

// Morph the perimeter of each column into a moving drop using radial interpolation.
function outputPanels(t) {
    const close = ease(t, 51.25, 52.61);
    const merge = ease(t, 52.05, 53.16);
    if (close > 0) velvet(t);
    for (let i = 0; i < 3; i++) {
        const home = (i - 1) * panelWidth;
        const x = X + home * (1 - merge);
        const y = Y + 115 * sin(merge * Math.PI) * (i === 1 ? 1 : -1);
        ctx.save();
        ctx.translate(x, y);
        if (close === 0) {
            ctx.beginPath();
            ctx.rect(-320, -Y, 640, H);
        } else {
            ctx.beginPath();
            for (let j = 0; j <= 144; j++) {
                const a = j * tau / 144;
                const rect = Math.min(324 / Math.abs(cos(a)), 547 / Math.abs(sin(a)));
                const blob = 199 + 32 * cos(a * 3 + t * 4 + i) + 14 * sin(a * 4 + t * 5);
                const r = lerp(rect, blob, close) * (1 - merge ** 2);
                ctx.lineTo(r * cos(a), r * sin(a));
            }
            ctx.closePath();
        }
        ctx.clip();
        ctx.translate(-X - home, -Y);
        panel(i, t, formats);
        const start = 45 + i * 1.37;
        if (close > 0) {
            const light = i === 2 ? '#44f5d6' : '#ffedad';
            glow(X + home - 70, Y - 82, 234, light + Math.round(close * 188).toString(16).padStart(2, '0'));
        }
        group(X + home, Y, close * (i - 1) * 0.7, 1 - close, () => {
            copy[i].forEach((text, line) => {
                const cue = start + line * 0.21;
                type(text, 0, (line - 1) * 121, line === 2 ? 100 : 80, formats[i][2],
                    { face: line === 2 ? serif : sans, enter: phase(t, cue, cue + 0.75), max: 543 });
            });
        });
        ctx.restore();
    }
    if (merge > 0) dive(t, 53.3, 54, 302 * merge, () => velvet(t));
}

window.prepare = async () => {
    for (const family of [sans, serif]) {
        const faces = await document.fonts.load('600 100px ' + family, 'Tertap Ğğ Şş Iı İi Öö Üü Çç');
        if (!faces.length) throw Error(family);
    }
    await prepareMark();
};

window.renderFrame = frameIndex => {
    if (!Number.isInteger(frameIndex) || frameIndex < 0 || frameIndex >= 1800)
        throw new RangeError('Geçersiz kare numarası');
    ctx.reset();
    const t = frameIndex / 30;
    if (t < 7) mind(t);
    else if (t < 13.63) brand(t, false);
    else if (t < 15) split(t, 13.63, 15, shelves, () => brand(t, false));
    else if (t < 19.15) library(t);
    else if (t < 26) spread(t);
    else if (t < 36) simplicity(t);
    else if (t < 43.52) search(t);
    else if (t < 45) split(t, 43.52, 45, formats, () => search(t));
    else if (t < 54) outputPanels(t);
    else brand(t, true);
};
