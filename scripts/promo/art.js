'use strict';

const canvas = document.querySelector('canvas');
const ctx = canvas.getContext('2d', { alpha: false, willReadFrequently: true });
const W = canvas.width, H = canvas.height, X = W / 2, Y = H / 2;
const black = '#0A0A0B', white = '#FAFAFA', gray = '#E5E5E5';
const amber = '#FFB13B', copper = '#D65A14';
const font = '"Manrope Variable"';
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

// Mask each line and carry the words through its edge, preserving their typeset positions.
function type(text, x, y, size, color, {
    weight = 400, max = 1680, accent = null, align = 'center',
    enter = 1, leave = 0, from = 1, stagger = 0.28,
} = {}) {
    if (enter <= 0 || leave >= 1) return;
    if (!/^[ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZabcçdefgğhıijklmnoöprsştuüvyz. ]+$/u.test(text))
        throw Error(text);
    const setFont = () => {
        ctx.font = `${weight} ${size}px ${font}`;
        ctx.letterSpacing = -size * (weight >= 600 ? 0.048 : 0.031) + 'px';
    };
    setFont();
    const measure = value => ctx.measureText(value).width;
    if (measure(text) > max) {
        size *= max / measure(text);
        setFont();
    }
    const width = measure(text);
    const left = x - width * ({ left: 0, center: 0.5, right: 1 })[align];
    const words = [...text.matchAll(/\S+/gu)];
    ctx.fillStyle = color;
    clip(left - size * 0.15, y - size * 0.68, width + size * 0.3, size * 1.37, () => {
        words.forEach(({ 0: word, index }, i) => {
            const delay = stagger * i / Math.max(1, words.length - 1);
            const p = arrive((enter - delay) / (1 - stagger));
            const q = ease((leave - delay) / (1 - stagger));
            if (p <= 0 || q >= 1) return;
            const dx = left + measure(text.slice(0, index + word.length)) - measure(word);
            const baseline = y + size * (0.34 + from * 1.46 * (1 - p - q));
            if (accent && word.endsWith('.')) {
                ctx.fillText(word.slice(0, -1), dx, baseline);
                ctx.fillStyle = accent;
                ctx.fillText('.', left + width - measure('.'), baseline);
                ctx.fillStyle = color;
            } else {
                ctx.fillText(word, dx, baseline);
            }
        });
    });
}

// The disk itself becomes the next black background as its edge leaves the frame.
function disk(radius) {
    if (radius <= 0) return;
    ctx.beginPath();
    ctx.arc(X, Y, radius, 0, 2 * Math.PI);
    ctx.fillStyle = black;
    ctx.fill();
    ctx.strokeStyle = amber;
    ctx.lineWidth = 3;
    ctx.stroke();
}

function dive(t, start, end, radius) {
    const p = phase(t, start, end);
    disk(lerp(radius, Math.hypot(X, Y) + 6, p * p * (2 - p)));
}

const logo = new Image();
async function prepareMark() {
    logo.src = 'assets/tertap.png';
    await logo.decode();
}

// Work in coordinates of the 280 px crop of the transparent launcher foreground.
// Three straight masks trace the stem, crossbar and diagonals of the actual mark.
function monogram(age, y, size, final) {
    if (age <= 0) return;
    const duration = final ? 1.18 : 1.58;
    const p = clamp(age / duration);
    group(X, y, 0, size / 280, () => {
        ctx.translate(-140, -140);
        ctx.imageSmoothingQuality = 'high';
        const draw = () => ctx.drawImage(logo, 76, 76, 280, 280, 0, 0, 280, 280);
        if (p === 1) return draw();

        const stem = ease(p, 0, 0.57);
        const bar = ease(p, final ? 0 : 0.5, 0.79);
        const arms = ease(p, 0.43, 1);
        ctx.save();
        ctx.beginPath();
        ctx.rect(49, final ? 0 : 280 * (1 - stem), 48, 280 * stem);
        ctx.rect(73 * (1 - bar), 0, 155 * bar, 47);
        ctx.rect(97, 47, 183 * arms, 233);
        // The high tip of the K lies above the crossbar's lower edge.
        ctx.rect(155, 0, Math.max(0, 183 * arms - 58), 47);
        ctx.clip();
        draw();
        ctx.restore();
    });
}
