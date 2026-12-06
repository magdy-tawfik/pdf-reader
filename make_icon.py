from PIL import Image, ImageDraw
import os

S = 512
img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(img)

# rounded background with a soft vertical gradient
bg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
bd = ImageDraw.Draw(bg)
for y in range(S):
    t = y / (S - 1.0)
    r = int(31 + (23 - 31) * t)
    g = int(111 + (86 - 111) * t)
    b = int(92 + (74 - 92) * t)
    bd.line([(0, y), (S, y)], fill=(r, g, b, 255))
mask = Image.new("L", (S, S), 0)
ImageDraw.Draw(mask).rounded_rectangle([0, 0, S - 1, S - 1], radius=112, fill=255)
img.paste(bg, (0, 0), mask)

# page with folded corner (safe area inside the mask)
px0, py0, px1, py1 = 140, 104, 372, 408
fold = 74
page = [(px0, py0), (px1 - fold, py0), (px1, py0 + fold), (px1, py1), (px0, py1)]
d.polygon(page, fill=(255, 255, 255, 255))
d.polygon([(px1 - fold, py0), (px1, py0 + fold), (px1 - fold, py0 + fold)], fill=(210, 210, 205, 255))

# gold text lines
line_color = (184, 137, 43, 255)
ys = [212, 248, 284, 320]
widths = [168, 168, 132, 168]
for y, w in zip(ys, widths):
    d.rounded_rectangle([px0 + 30, y, px0 + 30 + w, y + 15], radius=7, fill=line_color)

# small bookmark accent
d.rounded_rectangle([px1 - 62, py0 - 8, px1 - 22, py0 + 54], radius=6, fill=(201, 162, 39, 255))

out = "/tmp/pdfreader/res"
sizes = {"mipmap-mdpi": 48, "mipmap-hdpi": 72, "mipmap-xhdpi": 96, "mipmap-xxhdpi": 144, "mipmap-xxxhdpi": 192}
for folder, px in sizes.items():
    p = os.path.join(out, folder)
    os.makedirs(p, exist_ok=True)
    img.resize((px, px), Image.LANCZOS).save(os.path.join(p, "ic_launcher.png"))
img.resize((512, 512), Image.LANCZOS).save("/tmp/pdfreader/icon-512.png")
print("icons written")
