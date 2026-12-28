'use strict';

function mind(t) {
    fill(white);
    const gather = ease(t, 3.95, 5.46);
    const move = ease(t, 0.72, 2.18);
    // Pull the four baselines into a shared point without letting them cross.
    group(X, Y, 1.4 * gather ** 2, 1 - gather, () => {
        type('Zihin.', -320 * move, 0, 259 - 58 * move, black,
            { weight: 770, accent: copper, enter: phase(t, 0, 0.72) });
        type('Fikirler birikir.', -382 + 80 * ease(t, 0.82, 4.6), -244, 101, black,
            { weight: 340, enter: phase(t, 0.82, 1.65), from: -1 });
        type('Planlar çoğalır.', 433 - 70 * ease(t, 1.78, 4.4), 22, 93, black,
            { weight: 465, enter: phase(t, 1.78, 2.6) });
        type('Her şey birbirine karışır.', 35 + 85 * ease(t, 2.76, 4.65), 235, 103, black,
            { weight: 360, enter: phase(t, 2.76, 3.64) });
    });
    if (t < 4.57) return;
    dive(t, 6.36, 7, 309 * ease(t, 4.57, 5.5) + 12 * ease(t, 5.5, 6.36));
    const enter = phase(t, 5.14, 5.68), leave = phase(t, 6.1, 6.46);
    type('Bir düzen', X, 478, 87, white, { weight: 350, enter, leave });
    type('gerekir.', X, 589, 103, white, { weight: 730, enter, leave });
}

function brand(t, final) {
    fill(black);
    if (final) {
        const lift = ease(t, 54.9, 56.3);
        type('Zihninizi hafifletin.', X, Y - 695 * lift, 145, white,
            { weight: 520, accent: amber, enter: phase(t, 54, 54.86) });
    }
    const lift = final ? 1 : ease(t, 8.61, 10.21);
    const settle = final ? ease(t, 56.5, 60) : ease(t, 10, 14);
    group(X, Y, 0, 1 + settle * 0.032, () => {
        ctx.translate(-X, -Y);
        monogram(t - (final ? 55.62 : 7), Y - 189 * lift, 410 - 110 * lift, final);
        type('Tertap.', X, 669, 167, white, {
            weight: 740, accent: amber,
            enter: final ? phase(t, 56.63, 57.58) : phase(t, 9.55, 10.62),
        });
        if (final) {
            type('Google Play Store üzerinde.', X, 844, 66, white,
                { weight: 360, enter: phase(t, 57.41, 58.45) });
        } else {
            type('Düşünceleriniz için tertipli bir alan.', X, 844, 64, white,
                { weight: 360, enter: phase(t, 10.74, 12.04) });
        }
    });
}

const panelWidth = W / 3;
const shelves = [white, black, gray];
const formats = [gray, black, gray];
const source = document.createElement('canvas');
source.width = W;
source.height = H;

// Carry the outgoing artwork off the frame in three alternating vertical cuts.
function split(t, start, end, colors, outgoing) {
    outgoing();
    source.getContext('2d').drawImage(canvas, 0, 0);
    for (let i = 0; i < 3; i++) {
        const x = i * panelWidth;
        const p = ease(t, start + 0.13 * i, end - 0.13 * (2 - i));
        const slide = H * p;
        const flip = i === 1;
        clip(x, 0, panelWidth, H, () => {
            fill(colors[i]);
            if (p === 1) return;
            const stretch = H * (1 + 0.16 * Math.sin(p * Math.PI));
            const top = flip ? H - slide - stretch : slide;
            ctx.drawImage(source, x, 0, panelWidth, H, x, top, panelWidth, stretch);
            if (flip && p > 0) fill(amber, x, H - slide - 2, panelWidth, 4);
        });
    }
}

function library(t) {
    const labels = ['Raflar.', 'Kitaplar.', 'İç içe düzen.'];
    for (let i = 0; i < 3; i++) {
        const x = i * panelWidth, start = 15 + i * 0.79;
        clip(x, 0, panelWidth, H, () => {
            fill(shelves[i]);
            const p = phase(t, start, start + 1.04);
            const y = Y - 700 * (1 - p) ** 3 + 54 * Math.sin(3 * Math.PI * p) * (1 - p);
            group(x + panelWidth / 2, y, 0, 0.97 + 0.05 * ease(t, start, 19.15), () => {
                type(labels[i], 0, 0, 103, i === 1 ? white : black,
                    { weight: [360, 740, 530][i], max: 550, accent: i === 1 ? amber : null });
            });
        });
    }
}

// The left and right leaves share a hinge. Artwork and ink foreshorten together.
function spread(t) {
    const open = ease(t, 19.15, 20.65);
    const turn = ease(t, 24.46, 26);
    if (open < 1) library(t);
    else fill(white);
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
            const shade = ctx.createLinearGradient(X, 0, X + side * X, 0);
            shade.addColorStop(0, 'rgba(255,255,255,' + fold * 0.17 + ')');
            shade.addColorStop(1, 'rgba(255,255,255,0)');
            fill(shade);
            group(X, Y, 0, 0.98 + 0.04 * ease(t, 20, 24.5), () => {
                type('Her fikir kendi rafında.', 0, -97, 113, white,
                    { weight: 310, enter: phase(t, 19.59, 20.64) });
                type('Her not kendi kitabında.', 0, 86, 135, white,
                    { weight: 730, accent: amber, enter: phase(t, 20.77, 21.9) });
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
    fill(white);
    const flatten = ease(t, 34.36, 35.05);
    const shots = [
        [26, 28.79, 'Göz yormayan', 'sadelik.'],
        [28.79, 31.86, 'Karmaşa yok.', 'Gereksiz kalabalık yok.'],
        [31.86, 35.05, 'Sadece siz ve', 'yazdıklarınız.'],
    ];
    for (const [a, b, first, second] of shots) {
        if (t < a || t >= b) continue;
        group(X, Y, 0, 0.97 + 0.05 * ease(t, a, b), () => {
            ctx.scale(1 + flatten * 0.07, 1 - flatten);
            type(first, 0, -118, 110, black, { weight: 315, enter: phase(t, a, a + 0.7),
                leave: b < 35 ? phase(t, b - 0.65, b - 0.16) : 0 });
            type(second, 0, 86, 192, black, { weight: 760, accent: copper, max: 1570,
                enter: phase(t, a + 0.36, a + 1.21),
                leave: b < 35 ? phase(t, b - 0.47, b) : 0 });
        });
    }
    for (const [cut] of shots.slice(1)) passLine(t, cut, Y - 34, copper);
    if (!flatten) return;
    const edge = W * (1 - ease(t, 34.97, 36));
    fill(black, edge, 0, W - edge, H);
    fill(copper, edge * (1 - flatten) / 2, Y - 2 * flatten, edge * flatten, 4 * flatten);
}

function search(t) {
    fill(black);
    passLine(t, 40.08, Y, amber);
    const second = t >= 40.08;
    const start = second ? 40.08 : 36;
    const side = second ? 1 : -1;
    const align = second ? 'right' : 'left';
    const x = X + side * (763 - 62 * ease(t, start, start + 3.9));
    const exit = second ? 0 : ease(t, 39.32, 40.08);
    const move = (1 - arrive(phase(t, start + 0.34, start + 1.38))) * 1750;
    type(second ? 'Düzenli yapıyla' : 'Aradığınızı', x, 430 - exit * 660, 181, white,
        { align, weight: 755, from: -1, enter: phase(t, start, start + 0.89) });
    type(second ? 'hızla ulaşın.' : 'saniyeler içinde bulun.', x + side * (move + 1700 * exit),
        643, 123, white, { align, weight: 330, accent: amber, max: 1420 });
}

const copy = [
    ['PDF dahil', 'üç farklı', 'çıktı seçeneği.'],
    ['Tek dokunuşla', 'düzenli', 'belgeler.'],
    ['Paylaşmaya', 'hazır', 'çıktılar.'],
];

function outputPanels(t) {
    const close = ease(t, 51.25, 52.61);
    const merge = ease(t, 52.05, 53.16);
    fill(white);
    // Retract the side columns and round the middle column into a single disk.
    for (const i of [0, 2, 1]) {
        const x = X + (i - 1) * panelWidth * (1 - merge);
        const w = panelWidth * (i === 1 ? 1 : 1 - merge);
        const h = lerp(H, panelWidth, close);
        if (!w) continue;
        ctx.save();
        ctx.beginPath();
        ctx.roundRect(x - w / 2, Y - h / 2, w, h, close * w / 2);
        ctx.clip();
        fill(formats[i]);
        const start = 45 + i * 1.37;
        const scale = (1 - close) * (0.96 + 0.05 * ease(t, start, 51.25));
        group(x, Y, 0, scale, () => {
            copy[i].forEach((text, line) => {
                const cue = start + line * 0.21;
                type(text, 0, (line - 1) * 116, line === 2 ? 103 : 79, i === 1 ? white : black,
                    { weight: line === 2 ? 750 : 350, accent: i === 1 ? amber : null,
                        enter: phase(t, cue, cue + 0.75), max: 536 });
            });
        });
        ctx.restore();
    }
    if (close === 1) dive(t, 53.3, 54, panelWidth / 2 + 11 * ease(t, 52.61, 53.3));
}

window.prepare = async () => {
    const faces = await document.fonts.load('600 100px ' + font, 'Tertap Ğğ Şş Iı İi Öö Üü Çç');
    if (!faces.length) throw Error(font);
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
