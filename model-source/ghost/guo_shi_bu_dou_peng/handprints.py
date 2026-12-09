"""在 gpt-image 画好的斗篷贴图上补一只手印（背面外侧板 x12-21 y1-16），并把近黑的格提成深褐灰。
画图模型在 10 格宽的板上画不出手形，这一步手工补。v2（orch 12-08）：一只 7×8 的手，
掌 4 宽、四指各 1 格、指间留 1 格缝、拇指斜出 2 格；红比布上血迹亮一档，周围一圈干净布色衬出来。"""
import sys
from PIL import Image

RED = (152, 46, 34, 255)          # 布上原有血迹约 (112,54,32)，这里亮一档
CLOTH = (170, 152, 112)           # 手印四周一圈干净布色，和原格 6:4 混，免得像贴了块标签
HAND = [                          # 7 宽 × 8 高，X＝手印
    "....X..",                    # 中指尖
    "..X.X.X",                    # 无名指、中指、食指
    "X.X.X.X",                    # 小指起
    "X.X.X.X",
    ".XXXXX.",                    # 掌根连指
    ".XXXX.X",                    # 拇指斜出第 2 格
    ".XXXXX.",                    # 拇指斜出第 1 格
    ".XXXX..",                    # 掌底
]
OX, OY = 13, 5                    # 板 x12-21 y1-16；顶上 2 行被背披挡住，翻片已挪到下摆

src, out = sys.argv[1], sys.argv[2]
im = Image.open(src).convert("RGBA")
px = im.load()
fixed = 0
for y in range(im.height):
    for x in range(im.width):
        r, g, b, a = px[x, y]
        if a and max(r, g, b) < 45:
            px[x, y] = (64, 56, 44, 255)
            fixed += 1
cells = {(OX + c, OY + r) for r, row in enumerate(HAND) for c, ch in enumerate(row) if ch == "X"}
for x, y in cells:
    for dx in (-1, 0, 1):
        for dy in (-1, 0, 1):
            p = (x + dx, y + dy)
            if p not in cells and 12 <= p[0] <= 21 and 1 <= p[1] <= 16:
                o = px[p]
                px[p] = tuple(round(0.6 * c + 0.4 * v) for c, v in zip(CLOTH, o[:3])) + (255,)
for p in cells:
    px[p] = RED
im.save(out)
print("near-black lifted", fixed, "hand cells", len(cells))
