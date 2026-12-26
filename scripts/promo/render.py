"""Cut the actual recorder timeline into four scenes and compose a 22 s portrait master."""
import json
import os
from pathlib import Path
import subprocess

from PIL import Image, ImageDraw, ImageFont

TEMP = Path(os.environ["RUNNER_TEMP"])
FONT = next(Path("app/src/main/assets/fonts").glob("RobotoSerif[[]*.ttf"))
RAW = "tertap-raw.mp4"
MASTER = "tertap-tanitim.mp4"
FPS = 30
CUTS = [0, 5, 10, 16, 22]
WIDTH, HEIGHT = 738, 1640
LEFT, TOP = (1080 - WIDTH) // 2, 210


def probe(path):
    result = subprocess.check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-show_entries",
        "stream=codec_name,width,height,pix_fmt,duration,nb_frames", "-of", "json", path
    ])
    return json.loads(result)["streams"][0]


def artwork():
    # Opaque black matte with a transparent screen aperture. Supersample the bezel.
    k = 3
    matte = Image.new("RGBA", (1080*k, 1920*k), "black")
    pen = ImageDraw.Draw(matte)
    for pad, color in [(5, "#41423F"), (4, "#A6A49E"), (3, "#191A18"), (0, (0, 0, 0, 0))]:
        pen.rounded_rectangle(tuple(k*v for v in (LEFT-pad, TOP-pad, LEFT+WIDTH+pad-1,
                                                   TOP+HEIGHT+pad-1)), k*(48+pad), fill=color)
    matte.resize((1080, 1920), Image.Resampling.LANCZOS).save(TEMP / "matte.png")

    # Some system images do not paint show_touches for synthetic input.
    # An unobtrusive ring follows each actual down/move/up path in the master.
    ring = Image.new("RGBA", (144, 144))
    ImageDraw.Draw(ring).ellipse((9, 9, 134, 134), fill=(255, 245, 218, 58),
                                 outline=(255, 245, 218, 205), width=5)
    ring.resize((48, 48), Image.Resampling.LANCZOS).save(TEMP / "ring.png")


def heading(number, title):
    image = Image.new("RGB", (1080, 190))
    pen = ImageDraw.Draw(image)
    ivory, brass = "#F7F3EB", "#CEA970"
    if number:
        small = ImageFont.truetype(str(FONT), 23)
        pen.text((540, 60), f"0{number}   /   04", font=small, fill=brass, anchor="mm")
        for x in (393, 606):
            pen.line((x, 61, x+81, 61), fill="#67583F", width=2)
        pen.text((540, 126), title, font=ImageFont.truetype(str(FONT), 54),
                 fill=ivory, anchor="mm")
    else:
        logo = ImageFont.truetype(str(FONT), 80)
        pen.text((540, 105), "T E R T A P", font=logo, fill=ivory, anchor="mm")
        pen.line((486, 166, 594, 166), fill=brass, width=3)
    return image


def headers():
    for number, text, first, last in [
        (0, "", 0, 1),
        (1, "Sade Kitap Mizanpajı", 1, 5),
        (2, "Akordeon Raf Kütüphanesi", 5, 10),
        (3, "Yazar Terminali  ·  ~/rehber", 10, 16),
        (4, "Kelime Hedefi & Odak Sayacı", 16, 21),
        (0, "", 21, 22),
    ]:
        title = heading(number, text)
        black = Image.new("RGB", title.size)
        count = (last-first)*FPS
        for i in range(count):
            a = min(1, i/7, (count-1-i)/7)
            yield Image.blend(black, title, a*a*(3-2*a)).tobytes()


def timeline():
    cues, gestures = {}, []
    for line in (TEMP / "cues.txt").read_text().splitlines():
        name, *values = line.split()
        if name == "touch":
            gestures.append(list(map(int, values)))
        else:
            cues[name] = int(values[0])/1000
    stream = probe(RAW)
    if stream["width"] * 20 != stream["height"] * 9:
        raise ValueError(f"Unexpected screen aspect ratio: {stream}")
    duration = float(stream["duration"])
    # screenrecord starts just before 'go'. Ignore the short encoder pre-roll.
    offset = max(0, min(1.0, duration - cues["end"] - 0.1))
    times = [0, cues["shelf"], cues["guide"], cues["tools"], cues["end"]]
    if duration < times[-1] - 1.2 or any(b <= a for a, b in zip(times, times[1:])):
        raise ValueError(f"Incomplete recording: {duration}s, cues {times}")
    # Map each scene separately. Accelerate into and out of each transition,
    # preserving screenrecord's variable-frame-rate timestamps between gestures.
    pts = "22"
    for i in reversed(range(4)):
        span = times[i+1] - times[i]
        u = f"((T-{times[i]})/{span})"
        ramp = f"{CUTS[i]}+{CUTS[i+1]-CUTS[i]}*({u}-0.025*sin(2*PI*{u}))"
        pts = f"if(lt(T,{times[i+1]}),{ramp},{pts})"

    x, y = "-100", "-100"
    for ms, length, x0, y0, x1, y1 in gestures:
        start, end = ms/1000, (ms+length)/1000
        progress = f"clip((t-{start})/{length/1000},0,1)"
        def axis(v0, v1, fallback):
            return (f"if(between(t,{start},{end+0.075}),"
                    f"({v0}+({v1-v0})*{progress})*{WIDTH}/1080-24,{fallback})")
        x, y = axis(x0, x1, x), axis(y0, y1, y)
    return (
        f"[0:v]trim=start={offset},setpts=PTS-STARTPTS,scale={WIDTH}:{HEIGHT}:flags=lanczos,setsar=1[phone];"
        f"[phone][1:v]overlay=x='{x}':y='{y}':format=yuv444,"
        f"setpts='{pts}/TB',fps={FPS},tpad=stop_mode=clone:stop_duration=2,trim=end_frame=660,"
        f"pad=1080:1920:{LEFT}:{TOP}:black[screen];"
        "[screen][2:v]overlay=format=yuv444[framed];"
        "[framed][3:v]overlay=shortest=1:format=yuv444,format=yuv420p[out]"
    )


def main():
    artwork()
    cmd = [
        "ffmpeg", "-y", "-loglevel", "error", "-filter_complex_threads", "2",
        "-i", RAW, "-i", TEMP/"ring.png", "-i", TEMP/"matte.png",
        "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", "1080x190", "-r", str(FPS), "-i", "-",
        "-filter_complex", timeline(), "-map", "[out]", "-an", "-c:v", "libx264",
        "-crf", "16", "-preset", "slow", "-pix_fmt", "yuv420p", "-movflags", "+faststart", MASTER
    ]
    with subprocess.Popen(cmd, stdin=subprocess.PIPE) as encoder:
        for frame in headers():
            encoder.stdin.write(frame)
        encoder.stdin.close()
        if encoder.wait():
            raise RuntimeError("FFmpeg failed")
    info = probe(MASTER)
    print(info)
    if (info["width"], info["height"], info["codec_name"], info["pix_fmt"],
            int(info["nb_frames"])) != (1080, 1920, "h264", "yuv420p", 660):
        raise ValueError("Unexpected master format")


if __name__ == "__main__":
    main()
