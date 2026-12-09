"""鬼市盔甲：设计 JSON（底子遮罩、凸出部件）加 64×32 贴图，生成 BS3D 读的 bbmodel。

设计 JSON 用模型空间绝对像素坐标：Y 向上、脚底为 0，人物面朝 −Z，人物自己的左手边是 +X，和 rig.json 一致。
底子盒照原版人形盔甲层由本脚本生成，设计里只写透明遮罩和凸出部件。

贴图朝向照原版 ModelPart 的盒式 UV：右侧面（−X）在 (u, v+d)、正面在 (u+d, v+d)、左侧面在 (u+d+w, v+d)、
背面在 (u+2d+w, v+d)，顶面 (u+d, v)、底面 (u+d+w, v)。每一面都按「从外面正看、不镜像」铺，相邻两面在贴图上的
接缝就是模型上的那条棱。BS3D 逐面 UV 的角点顺序见 backpack3d ModelAsset.FACE_VERTICES，这里逐面求出 uv 和旋转。
"""

import base64
import json
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RIG = json.loads((ROOT / "src/main/resources/assets/bs3d_gear/rig.json").read_text())
# 贴图 1 格 = 1 像素；方块多了按这个顺序放大，密度不变。
TEXTURE_SIZES = ((64, 32), (64, 64), (128, 64), (128, 128))
FACES = ("right", "left", "front", "back", "top", "bottom")
BB_FACE = {"right": "west", "left": "east", "front": "north", "back": "south", "top": "up", "bottom": "down"}
# BS3D ModelAsset：面序 west、east、north、south、up、down；顶点编号第 0、1、2 位分别取 x、y、z 的 to。
BS3D_FACE_VERTICES = {"west": (0, 4, 6, 2), "east": (5, 1, 3, 7), "north": (1, 0, 2, 3),
                      "south": (4, 5, 7, 6), "up": (2, 6, 7, 3), "down": (1, 5, 4, 0)}
MASK_FACES = ("front", "right", "left", "back", "top")


class Box:
    """原版人形盔甲层的一个盒子。pieces 自上而下按贴图行切段：(段, 骨, 层, 行数)，段为 None 的那截不出方块。
    ref 是取样对照：(原版贴图名, uv 起点, 是否左右镜像)，原版左臂、左腿就是右边镜像过来的。"""

    def __init__(self, name, low, size, inflate, uv, pieces, ref=None, hidden=()):
        self.name, self.low, self.size, self.inflate, self.uv = name, low, size, inflate, uv
        self.pieces, self.ref, self.hidden = pieces, ref, hidden


# 底子：尺寸、外扩、UV 照原版人形盔甲层；铁胸甲袖子只画上臂 5 行，护腿到膝下，铁靴是小腿下半。
# 分段时按 rig.json 的骨切开，弯肘弯膝才跟得上。
BASES = {
    "head": [Box("head", (-4, 24, -4), (8, 8, 8), 1.0, (0, 0), [("armorHead", "head", "armor_head", 8)],
                 ("iron_humanoid", (0, 0), False), ("bottom",))],
    "chest": [
        Box("body", (-4, 12, -2), (8, 12, 4), 1.0, (16, 16), [("armorBody", "chest", "armor_body", 12)],
            ("iron_humanoid", (16, 16), False)),
        Box("right_arm", (-8, 12, -2), (4, 12, 4), 1.0, (40, 16),
            [("armorRightArm", "r_upper_arm", "armor_body", 5), (None, None, None, 7)],
            ("iron_humanoid", (40, 16), False)),
        Box("left_arm", (4, 12, -2), (4, 12, 4), 1.0, (0, 16),
            [("armorLeftArm", "l_upper_arm", "armor_body", 5), (None, None, None, 7)],
            ("iron_humanoid", (40, 16), True)),
    ],
    "legs": [
        Box("right_leg", (-3.9, 0, -2), (4, 12, 4), 0.5, (0, 16),
            [("armorRightLeg", "r_thigh", "armor_legs", 6), (None, None, None, 6)],
            ("iron_humanoid_leggings", (0, 16), False)),
        Box("left_leg", (-0.1, 0, -2), (4, 12, 4), 0.5, (16, 16),
            [("armorLeftLeg", "l_thigh", "armor_legs", 6), (None, None, None, 6)],
            ("iron_humanoid_leggings", (0, 16), True)),
        Box("right_boot", (-3.9, 0, -2), (4, 12, 4), 1.0, (32, 16),
            [(None, None, None, 6), ("armorRightBoot", "r_shin", "armor_feet", 6)],
            ("iron_humanoid", (0, 16), False)),
        Box("left_boot", (-0.1, 0, -2), (4, 12, 4), 1.0, (48, 16),
            [(None, None, None, 6), ("armorLeftBoot", "l_shin", "armor_feet", 6)],
            ("iron_humanoid", (0, 16), True)),
    ],
    # 披风板比原版披风往后挪 1.2 像素，套在铁胸甲（背面 z=3）外面也不打架。
    "cloak": [Box("cape", (-5, 8, 3.2), (10, 16, 1), 0.0, (0, 0), [("cloak", "chest", "cape", 16)])],
}
# 凸出部件挂在哪根骨上就进哪一段；底子没有的骨在这里补段名。部件不写 bone 时挂该部位的第一根骨。
EXTRA_SEGMENTS = {
    "chest": {"pelvis": ("armorPelvis", "armor_body"), "r_forearm": ("armorRightForearm", "armor_body"),
              "l_forearm": ("armorLeftForearm", "armor_body")},
    "legs": {"r_foot": ("armorRightFoot", "armor_feet"), "l_foot": ("armorLeftFoot", "armor_feet")},
    "cloak": {"head": ("cloakHood", "cape"), "r_upper_arm": ("cloakRightArm", "cape"),
              "l_upper_arm": ("cloakLeftArm", "cape")},
}
CUBE_LIMIT = 70
NAMESPACE = uuid.UUID("6f1c3a52-8d0e-4b7a-9a43-0c9e5b2d7f10")


def face_rects(u, v, size):
    """原版盒式 UV：size 为 (w, h, d) 贴图格数，返回每面 (x, y, 宽, 高)。"""
    w, h, d = size
    return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
            "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}


def footprint(size):
    w, h, d = size
    return 2 * d + 2 * w, d + h


def _texture_fraction(face, corner):
    """顶点在该面贴图内的位置（横向 s、纵向 t，0 到 1）；corner 是三个轴各取 0（from）或 1（to）。"""
    x, y, z = corner
    down = 1 - y
    return {"front": (x, down), "back": (1 - x, down), "right": (1 - z, down), "left": (z, down),
            "top": (x, 1 - z), "bottom": (x, 1 - z)}[face]


def face_uv(face, rect):
    """求 BS3D 逐面 uv [u0,v0,u1,v1] 和旋转，使每个角点取到原版朝向的贴图坐标。"""
    x0, y0, width, height = rect
    wanted = []
    for vertex in BS3D_FACE_VERTICES[BB_FACE[face]]:
        corner = (vertex & 1, (vertex >> 1) & 1, (vertex >> 2) & 1)
        s, t = _texture_fraction(face, corner)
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


def part_size(cube):
    return tuple(max(1, round(b - a)) for a, b in zip(cube["from"], cube["to"]))


def texture_size(spec):
    """放得下全部方块的最小贴图尺寸。"""
    for size in TEXTURE_SIZES:
        try:
            _layout(spec, size)
        except _Full:
            continue
        return size
    raise ValueError(f"{spec['id']} 的方块在 128×128 贴图里也放不下")


class _Full(ValueError):
    pass


def layout(spec):
    """底子按原版位置，部件按出现顺序从左上往右下找空位；
    返回 [(段, 骨, 层, 方块, {面: 贴图矩形}, 部件名或 None, 底子盒或 None)]，只含要画的面。"""
    return _layout(spec, texture_size(spec))


def segments(slot):
    """部位的骨 → (段, 层)：底子各段在前，补的段在后。"""
    table = {}
    for box in BASES[slot]:
        for segment, bone, layer, rows in box.pieces:
            if segment is not None:
                table.setdefault(bone, (segment, layer))
    for bone, value in EXTRA_SEGMENTS.get(slot, {}).items():
        table.setdefault(bone, value)
    return table


def _base_pieces(box):
    """一个底子盒切成的各段方块：侧面按行切，顶面归最上一段、底面归最下一段，切口不画。"""
    u, v = box.uv
    w, h, d = box.size
    full = face_rects(u, v, box.size)
    top = box.low[1] + h
    row = 0
    for segment, bone, layer, rows in box.pieces:
        r0, r1 = row, row + rows
        row = r1
        if segment is None:
            continue
        low = [box.low[0] - box.inflate, top - r1 - (box.inflate if r1 == h else 0), box.low[2] - box.inflate]
        high = [box.low[0] + w + box.inflate, top - r0 + (box.inflate if r0 == 0 else 0),
                box.low[2] + d + box.inflate]
        rects = {}
        for face in full:
            if face in box.hidden or (face == "top" and r0 != 0) or (face == "bottom" and r1 != h):
                continue
            x, y, fw, fh = full[face]
            rects[face] = (x, y + r0, fw, rows) if face not in ("top", "bottom") else (x, y, fw, fh)
        yield segment, bone, layer, {"name": "shell", "from": low, "to": high}, rects


def _layout(spec, texture):
    width, height = texture
    used = [[False] * width for _ in range(height)]

    def claim(u, v, size):
        fw, fh = footprint(size)
        if u + fw > width or v + fh > height or any(used[y][x] for y in range(v, v + fh) for x in range(u, u + fw)):
            return False
        for y in range(v, v + fh):
            for x in range(u, u + fw):
                used[y][x] = True
        return True

    boxes = []
    for box in BASES[spec["slot"]]:
        if not claim(*box.uv, box.size):
            raise ValueError("底子 UV 冲突")
        for segment, bone, layer, cube, rects in _base_pieces(box):
            boxes.append((segment, bone, layer, cube, rects, None, box))
    table = segments(spec["slot"])
    default_bone = next(iter(table))
    for part in spec["parts"]:
        bone = part.get("bone", default_bone)
        if bone not in table:
            raise ValueError(f"{spec['slot']} 部位没有 {bone} 骨的分段约定（{part['name']}）")
        segment, layer = table[bone]
        for cube in part["cubes"]:
            size = part_size(cube)
            spot = next(((u, v) for v in range(height) for u in range(width) if claim(u, v, size)), None)
            if spot is None:
                raise _Full(f"{part['name']}/{cube['name']} 在 {width}×{height} 贴图里放不下")
            boxes.append((segment, bone, layer, cube, face_rects(*spot, size), part["name"], None))
    if len(boxes) > CUBE_LIMIT:
        raise ValueError(f"{spec['id']} 方块 {len(boxes)} 个，超过上限 {CUBE_LIMIT}")
    return boxes


def _box_masks(spec):
    """底子遮罩：{盒名: {面: 行}}；只有一个底子盒时也可以直接写 {面: 行}。"""
    masks = spec.get("base_mask") or {}
    if set(masks) & set(FACES):
        return {BASES[spec["slot"]][0].name: masks}
    return masks


def mask_texels(spec):
    """底子遮罩里标成透明的贴图格（按整盒的原版贴图位置写，分段不影响）。"""
    clear = set()
    for box in BASES[spec["slot"]]:
        faces = _box_masks(spec).get(box.name)
        if not faces:
            continue
        rects = face_rects(*box.uv, box.size)
        for face in MASK_FACES:
            rows = faces.get(face)
            if rows is None:
                continue
            x0, y0, w, h = rects[face]
            if len(rows) != h or any(len(row) != w or set(row) - {"#", "."} for row in rows):
                raise ValueError(f"{box.name} {face} 遮罩须为 {h} 行 × {w} 个 # 或 .")
            clear.update((x0 + x, y0 + y) for y, row in enumerate(rows) for x, mark in enumerate(row) if mark == ".")
    return clear


def regions(spec):
    """每个画了的面：(贴图矩形, 部件名或 None, 方块名, 面名)，供引导图和提示词用。"""
    return [(rect, part, cube["name"], face)
            for segment, bone, layer, cube, rects, part, box in layout(spec) for face, rect in rects.items()]


def reference(spec, x, y):
    """底子格 (x, y) 对应的原版盔甲贴图格：(贴图名, x, y)；没有对照或不是底子格时为 None。"""
    for box in BASES[spec["slot"]]:
        if box.ref is None:
            continue
        name, (ru, rv), mirror = box.ref
        for face, (fx, fy, fw, fh) in face_rects(*box.uv, box.size).items():
            if fx <= x < fx + fw and fy <= y < fy + fh:
                i, j = x - fx, y - fy
                if mirror:
                    face = {"left": "right", "right": "left"}.get(face, face)
                    i = fw - 1 - i
                rx, ry, _, _ = face_rects(ru, rv, box.size)[face]
                return name, rx + i, ry + j
    return None


def _uuid(item_id, *names):
    return str(uuid.uuid5(NAMESPACE, "/".join((item_id,) + names)))


def bbmodel(spec, texture_png):
    """生成和 import_bong_wear 输出同形的 bbmodel：顶层每段一组，坐标减去绑定骨枢轴。"""
    item_id = spec["id"]
    elements, groups = [], {}
    for segment, bone, layer, cube, rects, part, box in layout(spec):
        pivot = RIG["bones"][bone]["pivot"]
        low, high = cube["from"], cube["to"]
        origin = cube.get("origin") or [(a + b) / 2 for a, b in zip(low, high)]
        faces = {}
        for face, rect in rects.items():
            coords, rotation = face_uv(face, rect)
            entry = {"uv": coords, "texture": 0}
            if rotation:
                entry["rotation"] = rotation
            faces[BB_FACE[face]] = entry
        name = cube["name"]
        element = {"name": name, "box_uv": False, "rescale": False, "type": "cube",
                   "uuid": _uuid(item_id, segment, part or "base", name),
                   "from": [round(v - p, 6) for v, p in zip(low, pivot)],
                   "to": [round(v - p, 6) for v, p in zip(high, pivot)],
                   "origin": [round(v - p, 6) for v, p in zip(origin, pivot)],
                   "rotation": list(cube.get("rotation", [0, 0, 0])), "faces": faces}
        elements.append(element)
        group = groups.setdefault(segment, {"name": segment, "origin": [0, 0, 0], "rotation": [0, 0, 0],
                                            "uuid": _uuid(item_id, segment), "children": []})
        if part is None:
            group["children"].append(element["uuid"])
            continue
        child = next((c for c in group["children"] if isinstance(c, dict) and c["name"] == part), None)
        if child is None:
            child = {"name": part, "origin": [0, 0, 0], "rotation": [0, 0, 0],
                     "uuid": _uuid(item_id, segment, part), "children": []}
            group["children"].append(child)
        child["children"].append(element["uuid"])
    width, height = texture_size(spec)
    return {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False},
            "name": item_id, "resolution": {"width": width, "height": height},
            "elements": elements, "outliner": list(groups.values()),
            "textures": [{"name": f"{item_id}.png", "id": "0", "width": width, "height": height,
                          "uv_width": width, "uv_height": height, "uuid": _uuid(item_id, "texture"),
                          "source": "data:image/png;base64," + base64.b64encode(texture_png).decode()}]}


def bindings(spec):
    seen = []
    for segment, bone, layer, *_ in layout(spec):
        if (segment, layer, bone) not in seen:
            seen.append((segment, layer, bone))
    return [{"segment": s, "layer": layer, "bone": b} for s, layer, b in seen]
