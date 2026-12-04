"""Frames from frames.swift to an animated WebP: frames_to_webp.py <dir> <first> <last> <out.webp>"""
import sys
from pathlib import Path
from PIL import Image

src, first, last, out = Path(sys.argv[1]), int(sys.argv[2]), int(sys.argv[3]), sys.argv[4]
frames = [Image.open(src / f"f{i:04d}.png").convert("RGB").resize((1280, 720), Image.LANCZOS)
          for i in range(first, last)]
frames[0].save(out, save_all=True, append_images=frames[1:], duration=67, loop=0, quality=80, method=6)
print(f"{len(frames)} frames, {Path(out).stat().st_size // 1024} KB")
