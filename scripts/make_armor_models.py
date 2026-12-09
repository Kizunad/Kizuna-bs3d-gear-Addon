#!/usr/bin/env python3
"""生成 Gear 自制护甲的 bbmodel、物品模型 JSON 和贴图：几何、配色写在本脚本里，输出可逐字节重现。

不走 Bong 导入；坐标直接写成绑定骨枢轴局部像素，贴图用标准库编码 PNG，不依赖第三方包。
"""

import argparse
import base64
import json
import struct
import uuid
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RESOURCE = ROOT / "src/main/resources"
NAMESPACE = uuid.UUID("6f1f0a52-6a43-4b3c-9d8e-2f4a1c7b5e30")
TEXTURE_SIZE = 64

# 缝铁麻布衬：布面甲。厚麻布衬里竖向绗缝，胸腹、后背各三排小铁片缝在布上，片间露布；
# 贴身一层（比躯干大 0.5），领口、下摆一圈包边；两肩垂一片短披膊盖住上臂上部，压在铁臂甲护肩里面；
# 下摆续到胯，前后各两片摆片挂在大腿骨上跟腿走，两侧开衩。坐标为绑定骨枢轴局部像素，胸骨 −z 朝前。
PLATE_COLUMNS = ((-4.4, -1.8), (-1.3, 1.3), (1.8, 4.4))
PLATE_ROWS = ((1.0, 3.0), (-2.3, -0.3), (-5.6, -3.6))
LINER_BODY = [
    ("body", [-4.5, -8.0, -2.5], [4.5, 4.3, 2.5], "quilt"),
    ("collar", [-3.0, 3.5, -2.8], [3.0, 4.4, 2.8], "binding"),
    ("hem", [-4.7, -8.0, -2.7], [4.7, -7.1, 2.7], "binding"),
] + [
    (f"plate_{side}_{row}{column}", [x0, y0, z0], [x1, y1, z1], "plate")
    for side, (z0, z1) in (("front", (-2.8, -2.5)), ("back", (2.5, 2.8)))
    for row, (y0, y1) in enumerate(PLATE_ROWS)
    for column, (x0, x1) in enumerate(PLATE_COLUMNS)
]
LINER_SHOULDER_LEFT = [
    ("spaulder", [-1.0, 0.4, -2.5], [3.5, 2.4, 2.5], "quilt"),
    ("spaulder_hem", [-1.0, -0.3, -2.75], [3.75, 0.7, 2.75], "binding"),
]
LINER_TASSET_LEFT = [
    ("tasset_front", [-1.85, -3.2, -2.65], [2.3, 0.5, -2.1], "skirt"),
    ("tasset_back", [-1.85, -3.2, 2.1], [2.3, 0.5, 2.65], "skirt"),
]


def sided(cubes, side):
    """左边的块按 x 镜像成右边，块名加左右前缀。"""
    if side == "left":
        return [(f"left_{name}", low, high, material) for name, low, high, material in cubes]
    return [(f"right_{name}", [-high[0], low[1], low[2]], [-low[0], high[1], high[2]], material)
            for name, low, high, material in cubes]


LINER = {
    "id": "feng_tie_ma_bu_chen",
    "file": "FengTieMaBuChen",
    "painter": "liner",
    "segments": [("liner_body", "chest", LINER_BODY)] + [
        (f"liner_{side}_arm", f"{side[0]}_upper_arm", sided(LINER_SHOULDER_LEFT, side)) for side in ("left", "right")
    ] + [
        (f"liner_{side}_tasset", f"{side[0]}_thigh", sided(LINER_TASSET_LEFT, side)) for side in ("left", "right")
    ],
}

# 铁臂甲左臂，坐标为左上臂、左前臂骨枢轴局部像素；右臂按 x 取镜像。按真甲分三段，不用等宽横条堆：
# 上臂是一只阶梯成圆顶的护肩（顶上收窄一级，外侧一道竖脊，下沿卷边画在贴图上）压着一片略窄的上臂甲；
# 肘甲跟前臂走，后侧一只凸起的护肘碗（中心鼓包）向外接一片护翼成 L 形，弯臂时盖住关节；
# 前臂一整片弧形臂鞲（外侧收一级成弧，上口、腕口包边画在贴图上），两道皮带各一枚铁扣。
# 手臂内侧贴着躯干，所有块在内侧都止于臂内 0.05，不往躯干里伸。
# 每面贴图一格对一像素（16px 密度），各面按材料和朝向单独画明暗、铆钉和包边。
ARM_GUARD_LEFT = [
    ("upper", "l_upper_arm", [
        ("pauldron_cap", [-0.95, 1.5, -2.55], [3.55, 2.7, 2.55], "dome"),
        ("pauldron", [-0.95, -1.3, -2.95], [4.0, 1.5, 2.95], "pauldron"),
        ("pauldron_keel", [4.0, -1.1, -0.45], [4.35, 2.2, 0.45], "keel"),
        ("rerebrace", [-0.95, -3.0, -2.5], [3.45, -1.3, 2.5], "rerebrace"),
    ]),
    ("lower", "l_forearm", [
        ("couter_cup", [-1.7, -1.6, 2.6], [2.7, 1.8, 3.2], "couter"),
        ("couter_boss", [-0.7, -0.6, 3.2], [1.0, 1.0, 3.55], "boss"),
        ("couter_wing", [2.7, -1.3, 0.9], [3.15, 1.0, 3.2], "couter"),
        ("vambrace", [-1.95, -5.6, -2.55], [2.15, -2.0, 2.55], "vambrace"),
        ("vambrace_outer", [2.15, -5.6, -2.1], [2.6, -2.0, 2.1], "vambrace"),
        ("strap_elbow", [-1.95, -3.3, -2.75], [2.8, -2.8, 2.75], "leather"),
        ("strap_wrist", [-1.95, -4.9, -2.75], [2.8, -4.4, 2.75], "leather"),
        ("buckle_elbow", [-1.2, -3.4, -2.95], [-0.1, -2.7, -2.75], "buckle"),
        ("buckle_wrist", [-1.2, -5.0, -2.95], [-0.1, -4.3, -2.75], "buckle"),
    ]),
]


def mirrored(cubes, side):
    """左臂的块按 x 镜像成右臂：x 取反后交换上下界，块名加左右前缀。
    上面的坐标按「−z 朝前」写；臂骨在游戏里是 +z 朝前（客户端实拍 1209-054643-vs 定的），输出时 z 取反。"""
    result = []
    for name, low, high, material in cubes:
        low, high = [low[0], low[1], -high[2]], [high[0], high[1], -low[2]]
        if side == "left":
            result.append((f"left_{name}", low, high, material))
        else:
            result.append((f"right_{name}", [-high[0], low[1], low[2]], [-low[0], high[1], high[2]], material))
    return result


ARM_GUARD = {
    "id": "tie_bi_jia",
    "file": "TieBiJia",
    "painter": "arm_guard",
    "segments": [
        (f"guard_{side}_{span}", bone if side == "left" else "r" + bone[1:], mirrored(cubes, side))
        for side in ("left", "right") for span, bone, cubes in ARM_GUARD_LEFT
    ],
}
MODELS = [LINER, ARM_GUARD]


def json_text(value):
    return json.dumps(value, ensure_ascii=False, indent=2) + "\n"


def stable_uuid(*parts):
    return str(uuid.uuid5(NAMESPACE, "/".join(parts)))


def noise(x, y, seed):
    """确定性的像素抖动，取值 -1..1。"""
    value = (x * 374761393 + y * 668265263 + seed * 2147483647) & 0xFFFFFFFF
    value = ((value ^ (value >> 13)) * 1274126177) & 0xFFFFFFFF
    return ((value >> 8) & 0xFF) / 127.5 - 1


def shade(color, amount):
    return tuple(max(0, min(255, round(channel + amount))) for channel in color)


def png_bytes(pixel, width=TEXTURE_SIZE, height=TEXTURE_SIZE):
    rows = []
    for y in range(height):
        row = bytearray([0])
        for x in range(width):
            value = pixel(x, y)
            row.extend(value if len(value) == 4 else value + (255,))
        rows.append(bytes(row))

    def chunk(kind, data):
        payload = kind + data
        return struct.pack(">I", len(data)) + payload + struct.pack(">I", zlib.crc32(payload) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)
    body = zlib.compress(b"".join(rows), 9)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", body) + chunk(b"IEND", b"")


# ---- 逐面贴图：每个面在贴图上占自己的一格，按材料和朝向画。 ----

# BS3D ModelAsset 每面四个角点的编号（第 0 位 x、第 1 位 y、第 2 位 z 取 to）。
BS3D_FACE_VERTICES = {"west": (0, 4, 6, 2), "east": (5, 1, 3, 7), "north": (1, 0, 2, 3),
                      "south": (4, 5, 7, 6), "up": (2, 6, 7, 3), "down": (1, 5, 4, 0)}
FACES = ("north", "east", "south", "west", "up", "down")

# 配色取原版铁甲的亮灰，往暗处多加两档，好画包边和铆钉阴影；皮带取熟皮。
IRON_HI = (236, 237, 238)
IRON_LIGHT = (205, 207, 210)
IRON_MID = (174, 176, 181)
IRON_SHADE = (144, 147, 153)
IRON_DARK = (102, 105, 112)
IRON_DEEP = (70, 73, 80)
LEATHER_LIGHT = (148, 102, 62)
LEATHER_BASE = (118, 79, 47)
LEATHER_DARK = (78, 51, 30)
THREAD = (204, 180, 132)


def face_size(face, low, high):
    dx, dy, dz = (max(1, round(b - a)) for a, b in zip(low, high))
    return {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy),
            "up": (dx, dz), "down": (dx, dz)}[face]


def texture_fraction(face, corner):
    """角点在该面贴图里的位置（横 s、纵 t，0 到 1），侧面上方对贴图上方，与原版盒式 UV 同向。"""
    x, y, z = corner
    down = 1 - y
    return {"north": (x, down), "south": (1 - x, down), "west": (1 - z, down), "east": (z, down),
            "up": (x, 1 - z), "down": (x, 1 - z)}[face]


def face_uv(face, rect):
    """求 BS3D 逐面 uv [u0,v0,u1,v1] 和旋转，使每个角点取到上面约定的贴图位置。"""
    x0, y0, width, height = rect
    wanted = []
    for vertex in BS3D_FACE_VERTICES[face]:
        s, t = texture_fraction(face, (vertex & 1, (vertex >> 1) & 1, (vertex >> 2) & 1))
        wanted.append((x0 + s * width, y0 + t * height))
    for turns in range(4):
        # ModelAsset.bakeFace：角点 c 取 coords[(c − turns) mod 4]，coords = (u0,v1),(u1,v1),(u1,v0),(u0,v0)。
        slots = {}
        for corner, (u, v) in enumerate(wanted):
            key = (corner - turns) % 4
            if (slots.setdefault(("u0", "u1", "u1", "u0")[key], u) != u
                    or slots.setdefault(("v1", "v1", "v0", "v0")[key], v) != v):
                break
        else:
            return [slots["u0"], slots["v0"], slots["u1"], slots["v1"]], turns * 90
    raise ValueError(f"{face} 面找不到能对上的 UV 旋转")


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def paint_texel(material, face, x, y, width, height, seed):
    jitter = noise(x, y, seed)
    side = face not in ("up", "down")
    if material == "leather":
        if not side:
            return shade(LEATHER_DARK, jitter * 4)
        # 窄皮带：熟皮，每隔三格一个针脚。
        return shade(THREAD if x % 3 == 1 else LEATHER_BASE, jitter * 6)
    if material == "buckle":
        return shade(IRON_HI if face == "south" else IRON_DARK, jitter * 3)  # 臂骨 +z 朝前
    if material == "boss":
        edge = x in (0, width - 1) or y in (0, height - 1)
        return shade(IRON_SHADE if edge else IRON_HI, jitter * 4)
    if material == "keel":
        # 竖脊：正脊一道亮线，两侧压暗。
        if not side:
            return shade(IRON_DARK, jitter * 4)
        return shade(IRON_HI if face in ("east", "west") else IRON_SHADE, jitter * 4)
    if face == "down":
        return shade(IRON_DEEP if material in ("pauldron", "rerebrace") else IRON_DARK, jitter * 4)
    if face == "up":
        edge = x in (0, width - 1) or y in (0, height - 1)
        return shade(IRON_LIGHT if edge else IRON_MID, jitter * 4)
    # 甲面：底色中灰，离左缘三分之一处一道竖向反光，左右两边收暗成弧；
    # 有卷边的件最下一行亮（卷起的铁边），四行以上的面再压一行暗，臂鞲上口也卷；大面顶角两颗铆钉，钉下一格阴影。
    color = IRON_MID
    sheen = max(1, width // 3)
    if width >= 3:
        if x == sheen:
            color = IRON_HI
        elif x == sheen + 1:
            color = IRON_LIGHT
        elif x in (0, width - 1):
            color = IRON_SHADE
    rolled_bottom = material in ("pauldron", "rerebrace", "vambrace")
    if height >= 2 and rolled_bottom and y == height - 1:
        color = IRON_HI
    elif height >= 4 and rolled_bottom and y == height - 2:
        color = IRON_DARK
    elif height >= 3 and material == "vambrace" and y == 0:
        color = IRON_HI
    elif height >= 4 and material == "vambrace" and y == 1:
        color = IRON_SHADE
    elif material == "dome" and y == 0:
        color = IRON_LIGHT
    if width >= 4 and height >= 3 and material in ("pauldron", "rerebrace", "couter", "vambrace"):
        top = 2 if material == "vambrace" and height >= 4 else 0 if material == "pauldron" else 1
        if y == top and x in (1, width - 2):
            return shade(IRON_HI, 6)
        if y == top + 1 and x in (1, width - 2) and y < height - 2:
            color = IRON_DARK
    return shade(color, jitter * 9)


def layout_faces(spec):
    """把每块的六面按高度排进贴图，返回 {(块名, 面): (x, y, 宽, 高)} 和贴图边长。"""
    entries = []
    for _, _, cubes in spec["segments"]:
        for name, low, high, material in cubes:
            for face in FACES:
                width, height = face_size(face, low, high)
                entries.append((height, width, name, face))
    entries.sort(key=lambda e: (-e[0], -e[1], e[2], FACES.index(e[3])))
    rects, x, y, shelf = {}, 0, 0, 0
    for height, width, name, face in entries:
        if x + width > TEXTURE_SIZE:
            x, y, shelf = 0, y + shelf, 0
        rects[(name, face)] = (x, y, width, height)
        x, shelf = x + width, max(shelf, height)
    if y + shelf > TEXTURE_SIZE:
        raise SystemExit(f"{spec['id']} 贴图排不下：要 {y + shelf} 行")
    return rects


LINEN_LIGHT = (198, 179, 138)
LINEN_BASE = (172, 152, 112)
LINEN_SEAM = (128, 110, 78)
LINEN_UNDER = (112, 96, 68)
BINDING_LIGHT = (124, 95, 64)
BINDING_BASE = (98, 74, 49)
BINDING_DARK = (70, 52, 34)
BINDING_STITCH = (162, 136, 96)


def paint_liner(material, face, x, y, width, height, seed):
    """缝铁麻布衬：平涂，不加抖动。光从上方来：顶面最亮、底面最暗，侧面按行分档。"""
    side = face not in ("up", "down")
    if material == "plate":
        if face == "up":
            return IRON_LIGHT
        if face == "down":
            return IRON_DEEP
        if width < 3 or height < 2:
            return IRON_DARK  # 铁片的薄边
        # 小铁片：四角铆钉；上行受光，下行背光。
        top = y == 0
        if x in (0, width - 1):
            return IRON_HI if top else IRON_LIGHT
        return IRON_MID if top else IRON_SHADE
    if material == "binding":
        if face == "up":
            return BINDING_LIGHT
        if face == "down":
            return BINDING_DARK
        return BINDING_STITCH if x % 3 == 1 else BINDING_BASE  # 包边：一行针脚
    # 麻布：竖向绗缝，每三格一道缝线，缝线左边一格是鼓起受光的一道。
    if face == "down":
        return LINEN_UNDER
    if material == "skirt" and side and y == height - 1:
        return BINDING_BASE  # 摆片下缘包边
    if x % 3 == 2:
        return LINEN_SEAM
    return LINEN_LIGHT if x % 3 == 0 else LINEN_BASE


PAINTERS = {"arm_guard": paint_texel, "liner": paint_liner}


def painted_texture(spec, rects):
    materials = {name: material for _, _, cubes in spec["segments"] for name, _, _, material in cubes}
    painter = PAINTERS[spec["painter"]]
    pixels = {}
    for index, ((name, face), (x0, y0, width, height)) in enumerate(sorted(rects.items())):
        for y in range(height):
            for x in range(width):
                pixels[(x0 + x, y0 + y)] = painter(materials[name], face, x, y, width, height, index + 7)
    return png_bytes(lambda x, y: pixels.get((x, y), (0, 0, 0, 0)))


def cube(model_id, name, low, high, rects):
    faces = {}
    for face in FACES:
        coords, rotation = face_uv(face, rects[(name, face)])
        faces[face] = {"uv": coords, "texture": 0}
        if rotation:
            faces[face]["rotation"] = rotation
    center = [round((a + b) / 2, 6) for a, b in zip(low, high)]
    return {"name": name, "box_uv": False, "rescale": False, "locked": False, "render_order": "default",
            "allow_mirror_modeling": True, "type": "cube", "uuid": stable_uuid(model_id, name),
            "from": low, "to": high, "autouv": 0, "color": 0, "origin": center, "faces": faces}


def bbmodel(spec):
    rects = layout_faces(spec)
    elements, outliner = [], []
    for segment, _, cubes in spec["segments"]:
        made = [cube(spec["id"], name, low, high, rects) for name, low, high, _ in cubes]
        elements.extend(made)
        outliner.append({"name": segment, "origin": [0, 0, 0], "rotation": [0, 0, 0], "color": 0,
                         "uuid": stable_uuid(spec["id"], segment), "export": True, "mirror_uv": False,
                         "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
                         "children": [c["uuid"] for c in made]})
    png = painted_texture(spec, rects)
    source = "data:image/png;base64," + base64.b64encode(png).decode()
    texture = {"name": spec["id"] + ".png", "namespace": "bs3d_gear", "id": "0",
               "width": TEXTURE_SIZE, "height": TEXTURE_SIZE, "uv_width": TEXTURE_SIZE,
               "uv_height": TEXTURE_SIZE, "particle": False, "render_mode": "default", "visible": True,
               "mode": "bitmap", "saved": False, "uuid": stable_uuid(spec["id"], "texture"), "source": source}
    return {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
            "name": spec["file"], "model_identifier": "", "visible_box": [1, 1, 0],
            "resolution": {"width": TEXTURE_SIZE, "height": TEXTURE_SIZE},
            "elements": elements, "outliner": outliner, "textures": [texture]}


def build_outputs():
    outputs = {}
    for spec in MODELS:
        item_id = spec["id"]
        outputs[RESOURCE / f"bs3d/gear/models/{spec['file']}.bbmodel"] = json_text(bbmodel(spec))
        outputs[RESOURCE / f"assets/bs3d_gear/items/{item_id}.json"] = json_text({
            "model": {"type": "minecraft:special", "base": f"bs3d_gear:item/{item_id}",
                      "model": {"type": "bs3d_gear:wearable"}}})
        outputs[RESOURCE / f"assets/bs3d_gear/models/item/{item_id}.json"] = json_text({
            "gui_light": "front", "display": {"gui": {"rotation": [10, 35, 0]},
            "firstperson_righthand": {"scale": [0.5, 0.5, 0.5]},
            "thirdperson_righthand": {"scale": [0.5, 0.5, 0.5]}}})
    return outputs


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    outputs = build_outputs()
    for path, value in outputs.items():
        if args.check:
            if not path.exists() or path.read_text(encoding="utf-8") != value:
                raise SystemExit(f"生成资源漂移：{path.relative_to(ROOT)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(value, encoding="utf-8")
    print(f"自制护甲：{len(MODELS)} 件，{len(outputs)} 个生成资源")


if __name__ == "__main__":
    main()
