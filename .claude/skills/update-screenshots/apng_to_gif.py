#!/usr/bin/env python3
"""Turn Paparazzi's animated PNG into the README's looping GIF, with Pillow only (no ffmpeg).

    python3 -I apng_to_gif.py IN.png OUT.gif [--width 800] [--fps 12] [--frames DIR]

--frames DIR also saves every 12th frame as a PNG, to check the transitions actually play.
"""
import argparse
import os
import sys

from PIL import Image, ImageSequence


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("src")
    ap.add_argument("dst")
    ap.add_argument("--width", type=int, default=800)
    ap.add_argument("--fps", type=int, default=12)
    ap.add_argument("--colors", type=int, default=192)
    ap.add_argument("--frames")
    args = ap.parse_args()

    im = Image.open(args.src)
    frames = []
    for i, frame in enumerate(ImageSequence.Iterator(im)):
        rgb = frame.convert("RGB")
        h = round(rgb.height * args.width / rgb.width)
        rgb = rgb.resize((args.width, h), Image.LANCZOS)
        if args.frames and i % 12 == 0:
            os.makedirs(args.frames, exist_ok=True)
            rgb.save(os.path.join(args.frames, f"f{i:03d}.png"))
        frames.append(rgb)
    if not frames:
        print("no frames in " + args.src, file=sys.stderr)
        return 1

    # One palette for the whole animation, so colours don't flicker between frames.
    sheet = Image.new("RGB", (args.width, frames[0].height * min(len(frames), 8)))
    step = max(1, len(frames) // 8)
    for k, f in enumerate(frames[::step][:8]):
        sheet.paste(f, (0, k * f.height))
    palette = sheet.quantize(colors=args.colors, method=Image.Quantize.MEDIANCUT)
    gif = [f.quantize(palette=palette, dither=Image.Dither.NONE) for f in frames]
    gif[0].save(args.dst, save_all=True, append_images=gif[1:], duration=round(1000 / args.fps),
                loop=0, optimize=True, disposal=1)
    print(f"{args.dst}: {len(gif)} frames, {os.path.getsize(args.dst) / 1e6:.1f} MB")
    return 0


if __name__ == "__main__":
    sys.exit(main())
