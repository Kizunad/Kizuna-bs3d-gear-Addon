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

# 贴图分区：(左, 上, 右, 下)，单位为贴图像素。
LINEN = (0, 0, 32, 32)
IRON = (32, 0, 48, 16)
BAND = (32, 16, 48, 24)
STITCH = (48, 0, 64, 16)
ARM_IRON = (48, 16, 64, 32)
LEATHER = (32, 24, 48, 32)

# 缝铁麻布衬：麻布夹袄，胸前两排、背后一块缝上的铁片，下摆和领口一圈深色布边，两肩各一片护肩铁。
LINER = {
    "id": "feng_tie_ma_bu_chen",
    "file": "FengTieMaBuChen",
    "segments": [
        ("liner_body", "chest", [
            ("torso", [-4.4, -7.6, -2.4], [4.4, 4.1, 2.4], LINEN),
            ("plates_front_upper", [-3.2, -0.6, -2.65], [3.2, 3.2, -2.4], IRON),
            ("plates_front_lower", [-3.2, -5.2, -2.65], [3.2, -1.2, -2.4], IRON),
            ("plates_back", [-3.2, -5.2, 2.4], [3.2, 3.2, 2.65], IRON),
            ("hem", [-4.6, -8.0, -2.6], [4.6, -6.9, 2.6], BAND),
            ("collar", [-2.4, 3.8, -2.6], [2.4, 4.5, 2.6], BAND),
        ]),
        ("liner_left_arm", "l_upper_arm", [
            ("sleeve_left", [-1.3, -2.6, -2.35], [3.35, 2.35, 2.35], STITCH),
            ("shoulder_plate_left", [-0.6, 1.0, -2.6], [3.6, 2.6, 2.6], IRON),
        ]),
        ("liner_right_arm", "r_upper_arm", [
            ("sleeve_right", [-3.35, -2.6, -2.35], [1.3, 2.35, 2.35], STITCH),
            ("shoulder_plate_right", [-3.6, 1.0, -2.6], [0.6, 2.6, 2.6], IRON),
        ]),
    ],
}

# 铁臂甲左臂，坐标为左上臂、左前臂骨枢轴局部像素；右臂按 x 取镜像。三片叠瓦护肩、上臂前后外三面护板，
# 肘后护碗带外侧护翼，前臂四面合成护筒，两道皮带束住，手背一片护板。贴身的内侧只有皮。
ARM_GUARD_LEFT = [
    ("upper", "l_upper_arm", [
        ("pauldron_cap", [-0.8, 1.6, -2.95], [3.9, 3.0, 2.95], ARM_IRON),
        ("pauldron_lame_1", [0.0, 0.6, -2.9], [4.0, 1.7, 2.9], ARM_IRON),
        ("pauldron_lame_2", [0.6, -0.4, -2.85], [4.05, 0.7, 2.85], ARM_IRON),
        ("rerebrace_front", [-0.9, -2.95, -2.75], [3.2, -0.3, -2.45], ARM_IRON),
        ("rerebrace_back", [-0.9, -2.95, 2.45], [3.2, -0.3, 2.75], ARM_IRON),
        ("rerebrace_outer", [3.45, -2.95, -2.45], [3.75, -0.3, 2.45], ARM_IRON),
        ("upper_strap", [-1.35, -2.2, -2.8], [3.8, -1.7, 2.8], LEATHER),
    ]),
    ("lower", "l_forearm", [
        ("couter_cup", [-1.7, -1.1, 2.3], [1.7, 0.9, 3.1], ARM_IRON),
        ("couter_wing", [2.2, -1.0, 0.5], [2.9, 0.7, 2.9], ARM_IRON),
        ("vambrace_front", [-2.1, -3.9, -2.7], [2.1, -1.0, -2.3], ARM_IRON),
        ("vambrace_back", [-2.1, -3.9, 2.3], [2.1, -1.0, 2.7], ARM_IRON),
        ("vambrace_outer", [2.3, -3.9, -2.3], [2.7, -1.0, 2.3], ARM_IRON),
        ("vambrace_inner", [-2.35, -3.9, -2.3], [-2.05, -1.0, 2.3], LEATHER),
        ("wrist_strap", [-2.4, -3.75, -2.8], [2.8, -3.35, 2.8], LEATHER),
        ("hand_plate", [2.1, -5.6, -1.8], [2.5, -3.8, 1.8], ARM_IRON),
    ]),
]


def mirrored(cubes, side):
    """左臂的块按 x 镜像成右臂：x 取反后交换上下界，块名加左右前缀。"""
    result = []
    for name, low, high, region in cubes:
        if side == "left":
            result.append((f"left_{name}", low, high, region))
        else:
            result.append((f"right_{name}", [-high[0], low[1], low[2]], [-low[0], high[1], high[2]], region))
    return result


ARM_GUARD = {
    "id": "tie_bi_jia",
    "file": "TieBiJia",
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


def texel(x, y):
    """按分区画麻布、铁片、布边、衣袖、臂甲铁和皮带的像素。"""
    if x < 32:
        # 麻布：斜向绗线，粗纱纹理。
        base = (205, 187, 148)
        if (x + y) % 6 == 0 or (x - y) % 6 == 0:
            base = (160, 140, 104)
        return shade(base, noise(x, y, 1) * 10)
    if y < 16 and x < 48:
        # 铁片：四片拼成，片边暗、四角铆钉亮。
        local_x, local_y = (x - 32) % 8, y % 8
        base = (122, 128, 134)
        if local_x in (0, 7) or local_y in (0, 7):
            base = (78, 84, 90)
        if local_x in (1, 6) and local_y in (1, 6):
            base = (205, 210, 214)
        return shade(base, noise(x, y, 2) * 8)
    if y < 16:
        # 衣袖：同一块麻布，横向缝线。
        base = (196, 178, 140)
        if y % 4 == 0:
            base = (150, 130, 96)
        return shade(base, noise(x, y, 3) * 10)
    if x >= 48 and y < 32:
        # 臂甲铁：比衬甲铁片深一档，横向叠瓦，每片下缘一道亮边。
        base = (96, 102, 110)
        if y % 4 == 3:
            base = (168, 174, 180)
        elif y % 4 == 0:
            base = (64, 68, 74)
        return shade(base, noise(x, y, 5) * 7)
    if 24 <= y < 32 and x < 48:
        # 皮带：熟皮褐色，两侧压边。
        base = (122, 84, 52)
        if y in (24, 31):
            base = (82, 54, 32)
        return shade(base, noise(x, y, 6) * 8)
    if y < 24 and x < 48:
        # 布边：深褐色，中间一行针脚。
        base = (101, 76, 50)
        if y == 20 and x % 3 == 0:
            base = (196, 178, 140)
        return shade(base, noise(x, y, 4) * 6)
    return (0, 0, 0, 0)


def png_bytes():
    rows = []
    for y in range(TEXTURE_SIZE):
        row = bytearray([0])
        for x in range(TEXTURE_SIZE):
            pixel = texel(x, y)
            row.extend(pixel if len(pixel) == 4 else pixel + (255,))
        rows.append(bytes(row))

    def chunk(kind, data):
        payload = kind + data
        return struct.pack(">I", len(data)) + payload + struct.pack(">I", zlib.crc32(payload) & 0xFFFFFFFF)

    header = struct.pack(">IIBBBBB", TEXTURE_SIZE, TEXTURE_SIZE, 8, 6, 0, 0, 0)
    body = zlib.compress(b"".join(rows), 9)
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", body) + chunk(b"IEND", b"")


def cube(model_id, name, low, high, region):
    faces = {face: {"uv": list(region), "texture": 0}
             for face in ("north", "east", "south", "west", "up", "down")}
    center = [round((a + b) / 2, 6) for a, b in zip(low, high)]
    return {"name": name, "box_uv": False, "rescale": False, "locked": False, "render_order": "default",
            "allow_mirror_modeling": True, "type": "cube", "uuid": stable_uuid(model_id, name),
            "from": low, "to": high, "autouv": 0, "color": 0, "origin": center, "faces": faces}


def bbmodel(spec):
    elements, outliner = [], []
    for segment, _, cubes in spec["segments"]:
        made = [cube(spec["id"], *entry) for entry in cubes]
        elements.extend(made)
        outliner.append({"name": segment, "origin": [0, 0, 0], "rotation": [0, 0, 0], "color": 0,
                         "uuid": stable_uuid(spec["id"], segment), "export": True, "mirror_uv": False,
                         "isOpen": True, "locked": False, "visibility": True, "autouv": 0,
                         "children": [c["uuid"] for c in made]})
    source = "data:image/png;base64," + base64.b64encode(png_bytes()).decode()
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
