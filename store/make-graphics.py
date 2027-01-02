"""Builds the store screenshots and Google Play banners from raw phone screenshots.

    python3 store/make-graphics.py <raw folder>

The raw folder holds ios-<game>-<shot>.png (1320 x 2868) and and-<game>-<shot>.png
(1080 x 1920), taken from the running games. Needs Google Chrome and macOS's sips.
"""
import os, subprocess, sys, tempfile
from concurrent.futures import ThreadPoolExecutor

RAW, HERE = os.path.abspath(sys.argv[1]), os.path.dirname(os.path.abspath(__file__))
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
GAMES = {
    "ball": dict(folder="ball-puzzle", bg="linear-gradient(160deg,#e2503f,#a82a22)", ink="#fff4de", shots=[
        ("five", "The pocket ball puzzle<br>you remember"),
        ("bowling", "Tilt the ball to<br>knock down all ten"),
        ("maze", "Find the way<br>past the holes"),
        ("golf", "Putt around<br>the pond"),
        ("rivers", "Cross the rivers,<br>mind the drops"),
        ("levels", "42 levels to solve,<br>and a new one every day")],
        title="BALL<br>PUZZLE", line="Tilt. Roll. Settle every ball.", banner=("five", 14, 959, 1292, 490, -8, 36)),
    "ring": dict(folder="ring-toss", bg="linear-gradient(160deg,#ffc24d,#ee9420)", ink="#1b2f4a", shots=[
        ("rainbow", "The water ring toss<br>you remember"),
        ("jelly", "Press to pump,<br>tilt to steer"),
        ("puffer", "Slip past<br>the pufferfish"),
        ("paddles", "Time it between<br>the paddles"),
        ("levels", "27 tanks to clear,<br>and a new one every day")],
        title="RING<br>TOSS", line="Press. Tilt. Ring every peg.", banner=("rainbow", 68, 651, 1190, 470, 8, -24)),
}
FONT = "font-family:ui-rounded,system-ui;font-weight:900"


def shoot(job):
    out, w, h, html = job
    with tempfile.TemporaryDirectory() as tmp:
        page, png = f"{tmp}/p.html", f"{tmp}/p.png"
        open(page, "w").write(f"<meta charset=utf-8><body style='margin:0;width:{w}px;height:{h}px;overflow:hidden;position:relative;{html}</body>")
        subprocess.run([CHROME, "--headless=new", f"--user-data-dir={tmp}/c", "--allow-file-access-from-files", "--hide-scrollbars",
                        f"--window-size={w},{h}", f"--screenshot={png}", f"file://{page}"], check=True, capture_output=True)
        # JPEG: both stores refuse transparency.
        os.makedirs(os.path.dirname(out), exist_ok=True)
        subprocess.run(["sips", "-s", "format", "jpeg", "-s", "formatOptions", "92", png, "--out", out], check=True, capture_output=True)


jobs = []
for key, g in GAMES.items():
    for store, prefix, w, h in (("app-store-iphone", "ios", 1320, 2868), ("google-play-phone", "and", 1080, 1920)):
        for n, (shot, text) in enumerate(g["shots"], 1):
            sw, top, r = w * 0.84, h * 0.185, w * (0.1 if prefix == "ios" else 0.05)
            jobs.append((f"{HERE}/{g['folder']}/{store}/{n}-{shot}.jpg", w, h, f"""background:{g['bg']}'>
<div style='position:absolute;top:0;width:100%;height:{top}px;display:flex;align-items:center;justify-content:center;text-align:center;{FONT};font-size:{w * 0.078}px;line-height:1.12;color:{g['ink']}'><div>{text}</div></div>
<div style='position:absolute;left:{(w - sw) / 2 - w * .012}px;top:{top}px;border:{w * .012}px solid #17191d;border-radius:{r + w * .012}px;box-shadow:0 {w * .02}px {w * .06}px rgba(0,0,0,.4);overflow:hidden;font-size:0'><img style='width:{sw}px;border-radius:{r}px' src='file://{RAW}/{prefix}-{key}-{shot}.png'></div>"""))
    shot, x, y, cw, size, turn, drop = g["banner"]
    k = size / cw
    jobs.append((f"{HERE}/{g['folder']}/google-play-feature-graphic.jpg", 1024, 500, f"""background:{g['bg']}'>
<div style='position:absolute;left:64px;top:0;height:500px;display:flex;flex-direction:column;justify-content:center;color:{g['ink']};{FONT}'><div style='font-size:{104 if key == 'ball' else 118}px;line-height:1;text-shadow:0 5px 0 rgba(0,0,0,.18)'>{g['title']}</div><div style='font-size:30px;font-weight:700;margin-top:22px'>{g['line']}</div></div>
<div style='position:absolute;left:{1024 - size - 6}px;top:{drop}px;width:{size}px;height:{size if key == 'ball' else size * 1.66}px;border-radius:{size * .05 if key == 'ball' else size * .09}px;overflow:hidden;transform:rotate({turn}deg);box-shadow:0 18px 44px rgba(0,0,0,.45)'><img style='position:absolute;left:{-x * k}px;top:{-y * k}px;width:{1320 * k}px' src='file://{RAW}/ios-{key}-{shot}.png'></div>"""))

with ThreadPoolExecutor(4) as pool:
    list(pool.map(shoot, jobs))
print(len(jobs), "images")
