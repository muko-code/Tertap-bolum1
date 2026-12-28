'use strict';

const canvas = document.querySelector('canvas');
const ctx = canvas.getContext('2d', { alpha: false, willReadFrequently: true });
const W = canvas.width, H = canvas.height, X = W / 2, Y = H / 2;
const tau = 2 * Math.PI;
const { sin, cos } = Math;
const ivory = '#fff4d9', gold = '#ffca70', ink = '#12343a', rust = '#aa402b';
const sans = '"Manrope Variable"', serif = 'Display';
const clamp = v => Math.max(0, Math.min(1, v));
const lerp = (a, b, v) => a + (b - a) * v;
const phase = (t, a, b) => clamp((t - a) / (b - a));
// Cubic Bézier with control points (1/3,0) and (2/3,1).
function ease(t, a = 0, b = 1) {
    const p = phase(t, a, b);
    return p * p * (3 - 2 * p);
}
const arrive = p => 1 - (1 - clamp(p)) ** 4;
function group(x, y, angle, scale, draw) {
    if (scale <= 0) return;
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate(angle);
    ctx.scale(scale, scale);
    draw();
    ctx.restore();
}
function clip(x, y, w, h, draw) {
    ctx.save();
    ctx.beginPath();
    ctx.rect(x, y, w, h);
    ctx.clip();
    draw();
    ctx.restore();
}
function fill(color, x = 0, y = 0, w = W, h = H) {
    ctx.fillStyle = color;
    ctx.fillRect(x, y, w, h);
}
function stops(gradient, colors) {
    colors.forEach((c, i) => gradient.addColorStop(i / (colors.length - 1), c));
    return gradient;
}
const linear = (x, y, a, b, ...colors) => stops(ctx.createLinearGradient(x, y, a, b), colors);
function glow(x, y, r, color) {
    const gradient = ctx.createRadialGradient(x, y, 0, x, y, r);
    gradient.addColorStop(0, color);
    gradient.addColorStop(1, color.slice(0, 7) + '00');
    fill(gradient, x - r, y - r, r * 2, r * 2);
}
function ring(x, y, r, color, weight = 1.5, start = 0, end = tau) {
    if (r <= 0) return;
    ctx.beginPath();
    ctx.arc(x, y, r, start, end);
    ctx.strokeStyle = color;
    ctx.lineWidth = weight;
    ctx.stroke();
}
function spark(x, y, r, color = ivory) {
    if (r <= 0) return;
    group(x, y, 0, r, () => {
        ctx.beginPath();
        ctx.moveTo(0, -1.45);
        for (let i = 0; i < 4; i++) {
            ctx.quadraticCurveTo(0, 0, 1.45, 0);
            ctx.rotate(tau / 4);
        }
        ctx.fillStyle = color;
        ctx.fill();
    });
}

// Mask each line and carry the words through its edge, preserving their typeset positions.
function type(text, x, y, size, color, {
    face = sans, weight = face === sans ? 600 : 460, max = 1680,
    enter = 1, leave = 0, from = 1, stagger = 0.28,
} = {}) {
    if (enter <= 0 || leave >= 1) return;
    if (!/^[ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZabcçdefgğhıijklmnoöprsştuüvyz. ]+$/u.test(text))
        throw Error(text);
    const setFont = () => {
        ctx.font = `${weight} ${size}px ${face}`;
        ctx.letterSpacing = -size * (face === serif ? 0.027 : 0.032) + 'px';
    };
    setFont();
    const measure = value => ctx.measureText(value).width;
    if (measure(text) > max) {
        size *= max / measure(text);
        setFont();
    }
    const left = x - measure(text) / 2;
    const words = [...text.matchAll(/\S+/gu)];
    ctx.fillStyle = color;
    clip(left - size * 0.15, y - size * 0.68, max + size * 0.3, size * 1.37, () => {
        words.forEach(({ 0: word, index }, i) => {
            const delay = stagger * i / Math.max(1, words.length - 1);
            const p = arrive((enter - delay) / (1 - stagger));
            const q = ease((leave - delay) / (1 - stagger));
            if (p <= 0 || q >= 1) return;
            const dx = left + measure(text.slice(0, index + word.length)) - measure(word);
            ctx.fillText(word, dx, y + size * (0.33 + from * 1.46 * (1 - p - q)));
        });
    });
}

// Curved paper borders. Highlights and cast shadows share the same moving contours.
function waves(t, colors, depth, flip = false, lift = 0) {
    ctx.save();
    if (flip) {
        ctx.translate(W, H);
        ctx.rotate(Math.PI);
    }
    colors.forEach((color, i) => {
        const f = t * 0.77 + i * 0.76;
        const y = H - depth + i * 46;
        ctx.beginPath();
        ctx.moveTo(-10, y + sin(f) * 78);
        ctx.bezierCurveTo(480, y + 325 + 90 * cos(f) + lift, 1380, y - 220 + 120 * sin(f) + lift, W + 10, y + 76 * cos(f));
        ctx.lineTo(W + 10, H + 340);
        ctx.lineTo(-10, H + 340);
        ctx.closePath();
        ctx.fillStyle = linear(0, y, W, H, color[0], color[1], color[0]);
        ctx.fill();
        ctx.lineWidth = 2;
        ctx.strokeStyle = '#ffe6a87a';
        ctx.stroke();
    });
    ctx.restore();
}

const sea = [['#093744', '#177a78'], ['#0d5960', '#132938'], ['#1ba296', '#073a4c']];
const honey = [['#ffcc70', '#ffe6a5'], ['#e87b45', '#ffbb50'], ['#a33c36', '#e4613e']];
const jewel = [['#105352', '#0c7162'], ['#0d3738', '#179181'], ['#064341', '#092731']];

function velvet(t, final = false) {
    fill(final ? linear(0, 0, W, H, '#124944', '#052a32', '#07232e') :
        linear(0, 0, W, H, '#083842', '#0e5661', '#082239'));
    glow(X + 90 * sin(t), 270, 900, final ? '#19896780' : '#21b49f69');
    waves(t, final ? jewel : sea, 107, false, 162);
    waves(t + 1.7, final ? jewel : sea, 104, true);
}

// Parametric liquid perimeter with three travelling lobes and a refractive rim.
function liquidPath(t, distortion) {
    ctx.beginPath();
    for (let i = 0; i <= 144; i++) {
        const a = i / 144 * tau;
        const r = 1 + distortion * (0.14 * sin(3 * a + t * 3) + 0.075 * cos(2 * a - t * 4)
            + 0.04 * sin(a * 5 + t * 2));
        ctx.lineTo(cos(a) * r, sin(a) * r);
    }
    ctx.closePath();
}
function pearl(t, x, y, radius, distortion = 0.3) {
    group(x, y, -0.16 + sin(t * 2) * 0.13, radius, () => {
        liquidPath(t, distortion);
        ctx.clip();
        ctx.fillStyle = stops(ctx.createRadialGradient(-0.23, -0.34, 0, 0, 0, 1.1),
            ['#fff7b9', '#ffd778', '#faad54', '#ed7042', '#893653', '#ffcd66']);
        ctx.fill();
        const band = linear(-1, 0, 1, -0.2, '#ffebb1', '#ffab5977', '#f98b6a', '#ffe79a');
        for (let i = 0; i < 6; i++) {
            ctx.beginPath();
            ctx.ellipse(0, -0.12, 0.96 - 0.025 * i, 0.9 - 0.018 * i, -0.7,
                0.9 + 0.04 * i, 2.94 - 0.1 * i);
            ctx.strokeStyle = band;
            ctx.lineWidth = i === 0 ? 0.035 : 0.007;
            ctx.stroke();
        }
        glow(-0.42, -0.59, 0.35, '#fffdd4de');
        ctx.beginPath();
        ctx.ellipse(-0.39, -0.68, 0.26, 0.065, -0.47, 0, tau);
        ctx.fillStyle = '#fffbd4d9';
        ctx.fill();
        liquidPath(t, distortion);
        ctx.lineWidth = 0.034;
        ctx.strokeStyle = '#ffeda1b0';
        ctx.stroke();
    });
}

// The new environment is visible only through the expanding core of the pearl.
function dive(t, start, end, radius, next) {
    const p = phase(t, start, end);
    pearl(t, X, Y, radius + 1750 * p ** 3, 0.24 * (1 - p));
    if (p <= 0) return;
    ctx.save();
    ctx.translate(X, Y);
    const zoom = 1250 * p ** 3;
    ctx.scale(zoom, zoom);
    liquidPath(t, 0.4 * (1 - p));
    ctx.clip();
    ctx.resetTransform();
    next();
    ctx.restore();
}

// Tint the transparent foreground once. No launcher plate is included.
const logo = new Image();
const mark = document.createElement('canvas');
mark.width = mark.height = 280;
const paint = mark.getContext('2d');
function tintLogo(color) {
    paint.clearRect(0, 0, 280, 280);
    paint.drawImage(logo, 76, 76, 280, 280, 0, 0, 280, 280);
    paint.globalCompositeOperation = 'source-in';
    paint.fillStyle = color;
    paint.fillRect(0, 0, 280, 280);
    paint.globalCompositeOperation = 'source-over';
    return mark;
}

// Clip along the joins of the T, the upper arm and the lower arm of the monogram.
const cuts = [
    new Path2D('M0 0 H160 V50 H97 V280 H0 Z'),
    new Path2D('M160 0 H280 V139 H97 V50 H160 Z'),
    new Path2D('M97 139 H280 V280 H97 Z'),
];
const layers = [];
async function prepareMark() {
    logo.src = 'assets/tertap.png';
    await logo.decode();
    for (const color of ['#042a36', '#1da894', '#e4863d', '#ffca71']) {
        layers.push(await createImageBitmap(tintLogo(color)));
    }
}
function monogram(t, age, y, size, final) {
    const arrival = phase(age, 0, 1.72);
    const expansion = arrive(arrival);
    if (!arrival) return;
    group(X, y, 0, expansion * size / 280, () => {
        // The refracted pinpoints follow a spiral, then curl back into the silhouette.
        const burst = phase(age, 0.13, final ? 1.64 : 2.36);
        if (burst > 0 && burst < 1) {
            for (let i = 0; i < 72; i++) {
                const p = phase(burst, (i % 9) * 0.022, 1);
                const a = i * 2.39996 + 1.9 * p;
                const r = (210 + 246 * (0.5 + 0.5 * cos(13 * i))) * sin(p * Math.PI);
                const length = 0.045 * sin(p * Math.PI);
                ring(0, 0, r, i % 3 ? '#ffce7bba' : '#74dfca', 3, a, a + length);
                if (i % 5 === 0) spark(r * cos(a), r * sin(a), 7 * sin(p * Math.PI));
            }
        }
        // Unfurl a rosette of elliptical orbits behind the mark.
        const turn = (1 - expansion) * 2.4 + t * 0.14;
        for (let i = 0; i < 18; i++) {
            const a = turn + Math.PI * i / 18;
            ctx.beginPath();
            ctx.ellipse(0, 0, 280 + 12 * sin(t * 2 + i * 0.7), 211 + 15 * cos(2 * t + i),
                a, 0, tau * expansion);
            ctx.strokeStyle = final ? '#f6cc8230' : '#a0f2d030';
            ctx.lineWidth = 1.1;
            ctx.stroke();
        }
        for (let i = 0; i < 3; i++) {
            const a = turn * 2 + i * tau / 3;
            const r = 254 + i * 18;
            ring(0, 0, r, '#ffda878a', 1.5, a, a + 1.35 * expansion);
            spark(r * cos(a), r * sin(a), 8 + 2 * sin(i + t), gold);
        }
        glow(0, 0, 253, '#083334bd');
        const shine = phase(age, 1.43, 2.64) * 720 - 200;
        const foil = paint.createLinearGradient(shine - 135, 0, shine + 15, 115);
        const base = final ? '#ffce78' : ivory;
        stops(foil, [base, base, final ? '#fff9e1' : '#ffd16c', base, base]);
        tintLogo(foil);
        // The final reveal fans open as whole stamps. The first builds from three cuts.
        for (let n = 0; n < (final ? 1 : cuts.length); n++) {
            const progress = phase(age, n * 0.11, 1.44 + n * 0.11);
            const pull = (1 - progress) ** 3;
            const angle = n * tau / 3 + 3.6 + 3 * pull;
            const spring = sin(progress * 3 * Math.PI) * 0.24 * (1 - progress);
            group(final ? 0 : cos(angle) * 480 * pull, final ? 0 : sin(angle) * 480 * pull,
                (final ? -1.4 : 1.9) * pull, 1 - pull + spring, () => {
                for (let j = 0; j <= 4; j++) {
                    const depth = (4 - j) / 4;
                    const separation = depth * (8 + 130 * pull);
                    ctx.save();
                    ctx.rotate(depth * pull * (final ? 2.7 : 0.47));
                    ctx.translate(-140 - 0.41 * separation, -140 + separation);
                    if (!final && arrival < 1) ctx.clip(cuts[n]);
                    if (!j) {
                        ctx.shadowBlur = 22;
                        ctx.shadowColor = '#03232899';
                        ctx.shadowOffsetY = 14;
                    }
                    ctx.drawImage(layers[j] || mark, 0, 0);
                    ctx.restore();
                }
            });
            if (!final && arrival === 1) break; // One intact silhouette after assembly.
        }
        spark(116, -134, 22 * sin(Math.PI * phase(age, 1.74, 2.28)));
    });
}
