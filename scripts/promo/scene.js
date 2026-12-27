'use strict';

const canvas = document.querySelector('canvas');
const ctx = canvas.getContext('2d', { alpha: false, willReadFrequently: true });
const { width, height } = canvas;
const ivory = '#fff6e3';
const amber = '#ffc477';
const sans = '"Manrope Variable"';
const display = 'Display';
const accent = { face: display, color: amber };
const brand = { face: display, weight: 560, letters: true, duration: 1 };
const fast = { duration: 0.36, out: 0.2 };
const left = { x: 210, align: 'left', motion: 'slide' };

// Seconds, text, optical centre and type size. Lines sharing an end time build together.
const cues = [
    [0, 1.04, 'Zihin.', 540, 246, { ...fast, ...accent, motion: 'focus' }],
    [0.99, 3.08, 'Fikirler birikir.', 444, 137, { ...fast, x: 835, motion: 'slide' }],
    [1.91, 3.08, 'Planlar çoğalır.', 620, 148, { ...fast, ...accent, x: 1050 }],
    [3.04, 4.63, 'Her şey birbirine karışır.', 540, 122, { ...fast, motion: 'focus' }],
    [4.61, 6, 'Bir düzen gerekir.', 540, 148, { ...fast, color: amber }],

    [6, 15, 'Tertap.', 540, 296, { ...brand, shift: -105, shiftAt: 8.8 }],
    [9.12, 15, 'Düşünceleriniz için', 676, 72, { weight: 450 }],
    [10.42, 15, 'tertipli bir alan.', 776, 86, accent],

    [15, 17.45, 'İç içe düzen.', 540, 174, { ...left, letters: true }],
    [17.39, 21, 'Klasörler.', 350, 130, left],
    [18.27, 21, 'Bölümler.', 529, 130, { ...left, x: 350 }],
    [19.22, 21, 'Sayfalar.', 708, 136, { ...left, ...accent, x: 490 }],
    [20.94, 24, 'Notlarınızı katman katman', 464, 101],
    [21.44, 24, 'yerleştirin.', 620, 154, accent],

    [24, 26.9, 'Göz yormayan', 438, 114, { weight: 430 }],
    [24.51, 26.9, 'sadelik.', 620, 188, { ...accent, letters: true }],
    [26.84, 30.12, 'Karmaşa yok.', 453, 112],
    [28.12, 30.12, 'Gereksiz düğmeler yok.', 609, 112, { color: amber }],
    [30.06, 33, 'Sadece siz ve', 450, 103, { weight: 430 }],
    [30.43, 33, 'fikirleriniz.', 615, 166, { ...accent, motion: 'focus' }],

    [33, 36.47, 'Aradığınızı', 434, 148, left],
    [33.56, 36.47, 'saniyeler içinde bulun.', 615, 99, { ...left, ...accent }],
    [36.41, 39.27, 'Etiketlerle', 454, 127, { ...left, weight: 450 }],
    [36.77, 39.27, 'gruplayın.', 631, 166, { ...left, color: amber }],
    [39.21, 42, 'Tek bir kelimeyle', 447, 119],
    [39.64, 42, 'ulaşın.', 618, 163, { ...accent, letters: true }],

    [42, 45.28, 'Verileriniz tamamen', 451, 110],
    [42.61, 45.28, 'cihazınızda kalır.', 617, 132, accent],
    [45.22, 47.31, 'İnternet gerekmez.', 540, 124, { motion: 'focus' }],
    [47.25, 50, 'Kendi notlarınızın', 453, 110, { weight: 460 }],
    [47.61, 50, 'sahibi siz olun.', 617, 133, accent],

    [50, 52.7, 'Tek dokunuşla', 451, 116, left],
    [50.43, 52.7, 'düzenli belgeler.', 610, 127, { ...left, ...accent }],
    [52.64, 55, 'Paylaşmaya hazır', 449, 113],
    [52.98, 55, 'çıktılar.', 610, 160, { ...accent, motion: 'slide' }],

    [55, 57.11, 'Zihninizi hafifletin.', 540, 139, { ...accent, motion: 'focus' }],
    [57.05, 60, 'Tertap.', 455, 279, { ...brand, duration: 0.7, out: 0 }],
    [57.94, 60, 'Google Play Store üzerinde.', 707, 63, { weight: 490, out: 0 }],
];

const tracks = {};
const clamp = value => Math.max(0, Math.min(1, value));

function sample(name, progress) {
    const track = tracks[name];
    track.animation.currentTime = clamp(progress) * 1000;
    return track.style;
}

function ease(progress) {
    return Number(sample('move', progress).opacity);
}

function layout([start, end, text, y, size, options = {}]) {
    if (!/^[ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZabcçdefgğhıijklmnoöprsştuüvyz. ]+$/u.test(text)) throw new Error(text);
    const { face = sans, weight = face === display ? 410 : 600,
        x = width / 2, align, letters, color = ivory, motion = 'rise',
        duration = 0.75, out = 0.38, shift = 0, shiftAt = 0 } = options;
    const font = `${weight} ${size}px ${face}`;
    const spacing = -size * (face === display ? 0.021 : 0.027) + 'px';
    ctx.font = font;
    ctx.letterSpacing = spacing;
    const measure = str => ctx.measureText(str).width;
    const lineWidth = measure(text);
    const origin = align === 'left' ? x : x - lineWidth / 2;
    if (origin < 96 || origin + lineWidth > width - 96) {
        throw new Error(`Metin güvenli alanı aşıyor: ${text} (${lineWidth}px)`);
    }

    // Measure full prefixes to preserve kerning when letters arrive separately.
    const parts = [...text.matchAll(letters ? /\S/gu : /\S+/gu)];
    const tokens = parts.map(({ 0: word, index }, i) => {
        const w = measure(word);
        const right = measure(text.slice(0, index + word.length));
        return {
            word, x: origin + right - w / 2,
            delay: motion === 'slide' && !letters ? 0 : i * Math.min(letters ? 0.065 : 0.11, duration * 0.65 / parts.length),
            ink: word === '.' ? amber : color,
        };
    });

    return time => {
        if (time < start || time >= end) return;
        const baseline = y + size * 0.33 + shift * ease((time - shiftAt) / 1.05);
        ctx.font = font;
        ctx.letterSpacing = spacing;
        ctx.textAlign = 'center';
        for (const token of tokens) {
            const elapsed = time - start - token.delay;
            if (elapsed < 0) continue;
            const leaving = time > end - out;
            const style = leaving ? sample('exit', 1 - (end - time) / out)
                : sample(motion, elapsed / duration);
            const transform = new DOMMatrix(style.transform);
            ctx.save();
            ctx.globalAlpha = Number(style.opacity);
            ctx.translate(token.x, baseline - size * 0.33);
            ctx.transform(transform.a, transform.b, transform.c, transform.d,
                transform.e * size / 130, transform.f * size / 130);
            ctx.fillStyle = token.ink;
            ctx.fillText(token.word, 0, size * 0.33);
            ctx.restore();
        }
    };
}

// Centre, radii, tilt, twist and brightness of the moving filaments.
// The same curves travel through every cut, from tangled loops to open arcs.
const orbit = [960, 550, 1100, 599, -0.21, 0.43, 0.85];
const layers = [1830, 610, 490, 810, 0.49, 0.45, 1];
const horizon = [780, 1650, 1540, 735, -0.15, 0.24, 0.86];
const poses = [
    [0, [960, 540, 890, 450, 0.24, 0.6, 0.8]],
    [3.8, [960, 530, 1190, 405, -0.5, 1.45, 0.76]],
    [6.7, orbit],
    [14, [935, 570, 1210, 690, 0.14, 0.35, 1]],
    [15.9, layers],
    [20.1, [1760, 570, 410, 605, 0.05, 0.1, 1]],
    [21.8, orbit],
    [24.9, horizon],
    [30, [1100, 1830, 1580, 810, 0.13, 0.18, 0.5]],
    [32.3, horizon],
    [34, [1610, 486, 345, 430, -0.55, 0.68, 1]],
    [38.6, [1570, 555, 285, 380, 0.7, 0.37, 1]],
    [40.2, orbit],
    [44.5, [960, 550, 970, 485, 0, 0.06, 0.74]],
    [46.7, orbit],
    [49.4, [960, 540, 1210, 670, -0.4, 0.38, 0.88]],
    [50.9, layers],
    [52, [1860, 540, 385, 750, -0.35, 0.28, 1]],
    [53.7, horizon],
    [55.2, [975, 1580, 1500, 620, 0.16, 0.35, 1]],
    [57.7, orbit],
    [60, [960, 545, 1060, 590, 0.04, 0.38, 0.85]],
];

function poseAt(time) {
    const next = poses.findIndex(([at]) => at > time);
    const [start, from] = poses[next - 1];
    const [end, to] = poses[next];
    const p = ease((time - start) / (end - start));
    return from.map((v, i) => v + (to[i] - v) * p);
}

function bloom(x, y, radius, rgb, alpha) {
    const light = ctx.createRadialGradient(x, y, 0, x, y, radius);
    light.addColorStop(0, `rgba(${rgb},${alpha})`);
    light.addColorStop(1, `rgba(${rgb},0)`);
    ctx.fillStyle = light;
    ctx.fillRect(x - radius, y - radius, radius * 2, radius * 2);
}

function backdrop(time) {
    const [x, y, rx, ry, angle, twist, intensity] = poseAt(time);
    const pulse = Math.sin(time * 0.76);
    ctx.fillStyle = '#060b17';
    ctx.fillRect(0, 0, width, height);
    bloom(390 + 210 * pulse, 20, 1250, '35,72,127', 0.43);
    bloom(1630, 1060, 1180, '21,46,88', 0.33);

    ctx.save();
    ctx.translate(x, y);
    ctx.rotate(angle + 0.045 * pulse);
    ctx.globalAlpha = intensity;
    const gold = '255,165,65';
    const blue = '95,156,255';
    const glint = 1.06 + 0.54 * Math.sin(0.57 * time) + (x - 960) / 680;
    const gx = rx * Math.cos(glint);
    const gy = ry * Math.sin(glint);
    bloom(gx, gy, 550, gold, 0.21);
    bloom(-gx, -gy, 490, blue, 0.16);
    const stroke = ctx.createLinearGradient(-gx, -gy, gx, gy);
    stroke.addColorStop(0, '#88bfff');
    stroke.addColorStop(0.39, '#526ba122');
    stroke.addColorStop(0.6, '#87593233');
    stroke.addColorStop(0.93, '#ffac52');
    stroke.addColorStop(1, '#ffe2a9');
    ctx.strokeStyle = stroke;
    for (let i = -22; i <= 22; i++) {
        const u = i / 22;
        const rotation = u * twist + 0.07 * Math.sin(time * 0.86 + 3 * u);
        const a = rx + 140 * u;
        const b = ry + 105 * u;
        const offset = 78 * Math.sin(u * 2 + time * 0.43);
        ctx.globalAlpha = intensity * (i === 0 ? 0.93 : 0.28 * (1 - u * u));
        ctx.lineWidth = i === 0 ? 2.2 : 1.3;
        ctx.beginPath();
        ctx.ellipse(offset, 0, a, b, rotation, 0, Math.PI * 2);
        ctx.stroke();

        if (i === 0) {
            const px = offset + gx * Math.cos(rotation) - gy * Math.sin(rotation);
            const py = gx * Math.sin(rotation) + gy * Math.cos(rotation);
            bloom(px, py, 112, gold, 0.21);
            bloom(px, py, 28, gold, 0.56);
            ctx.fillStyle = '#fff1c5';
            ctx.beginPath();
            ctx.arc(px, py, 5, 0, Math.PI * 2);
            ctx.fill();
        }
    }
    ctx.restore();
}

let lines;
window.prepare = async () => {
    const sampleText = cues.map(cue => cue[2]).join(' ');
    for (const face of [sans, display]) {
        const loaded = await document.fonts.load(`600 100px ${face}`, sampleText);
        if (!loaded.length) throw new Error(`Yazı tipi yüklenemedi: ${face}`);
    }
    for (const element of document.querySelectorAll('i')) {
        const [animation] = element.getAnimations();
        tracks[element.id] = { animation, style: getComputedStyle(element) };
    }
    lines = cues.map(layout);
};

window.drawFrame = time => {
    backdrop(time);
    for (const draw of lines) draw(time);
    return canvas.toDataURL('image/png').split(',')[1];
};
