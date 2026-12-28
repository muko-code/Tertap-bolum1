import { execFileSync, spawn } from 'node:child_process';
import { once } from 'node:events';
import { pipeline } from 'node:stream/promises';
import { chromium } from 'playwright';
import { prepareStage } from './stage.mjs';

const width = 1920;
const height = 1080;
const fps = 30;
const seconds = 60;
const frameCount = seconds * fps;
const output = 'tertap-tanitim.mp4';

async function* frames(page) {
    for (let index = 0; index < frameCount; index++) {
        const png = await page.evaluate(frame => {
            window.renderFrame(frame);
            return document.querySelector('canvas').toDataURL('image/png').split(',')[1];
        }, index);
        yield Buffer.from(png, 'base64');
        if ((index + 1) % 150 === 0) console.log(`${index + 1} / ${frameCount}`);
    }
}

async function render(page) {
    await prepareStage(page);

    // Stream lossless frames with backpressure. Wall clock time never enters the animation.
    const ffmpeg = spawn('ffmpeg', [
        '-hide_banner', '-loglevel', 'error', '-y',
        '-f', 'image2pipe', '-framerate', String(fps), '-c:v', 'png', '-i', 'pipe:0',
        '-an', '-c:v', 'libx264', '-preset', 'fast', '-crf', '16',
        '-vf', 'scale=out_color_matrix=bt709,format=yuv420p',
        '-colorspace', 'bt709', '-color_primaries', 'bt709', '-color_trc', 'bt709',
        '-movflags', '+faststart', output,
    ], { stdio: ['pipe', 'ignore', 'inherit'] });
    const [[code]] = await Promise.all([
        once(ffmpeg, 'close'),
        pipeline(frames(page), ffmpeg.stdin),
    ]);
    if (code !== 0) throw new Error(`FFmpeg çıkış kodu ${code}`);
}

function verify() {
    const { streams: [video] } = JSON.parse(execFileSync('ffprobe', [
        '-v', 'error', '-select_streams', 'v:0', '-count_frames', '-show_entries',
        'stream=codec_name,width,height,pix_fmt,avg_frame_rate,duration,nb_read_frames',
        '-of', 'json', output,
    ]));
    if (video.codec_name !== 'h264' || video.pix_fmt !== 'yuv420p' ||
        video.width !== width || video.height !== height ||
        video.avg_frame_rate !== `${fps}/1` || Number(video.duration) !== seconds ||
        Number(video.nb_read_frames) !== frameCount) {
        throw new Error(`Beklenmeyen video biçimi ${JSON.stringify(video)}`);
    }
    console.log(output, video);
}

const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH });
try {
    await render(await browser.newPage({ viewport: { width, height } }));
} finally {
    await browser.close();
}
verify();
