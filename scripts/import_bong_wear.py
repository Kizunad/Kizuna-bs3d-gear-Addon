#!/usr/bin/env python3
"""导入穿搭，两处来源：
- bong-source/：取自 Bong 固定提交的 14 件，路径照原仓，逐文件核对 Git blob；不需要 Bong 仓。
- model-source/ghost/<id>/：鬼市独卖的盔甲，design.json（底子遮罩加凸出部件）和 texture.png，由 ghost_wear.py 生成模型。
"""

import argparse
import copy
import hashlib
import json
import math
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import ghost_wear  # noqa: E402

ROOT = Path(__file__).resolve().parents[1]
SOURCE_REF = "c01576513e451490bd73df12513227bb8637222b"
RESOURCE = ROOT / "src/main/resources"
SOURCE = ROOT / "bong-source"
RIG = json.loads((RESOURCE / "assets/bs3d_gear/rig.json").read_text())
SOURCE_BLOBS = {
    "can_bu_tou_jin": ("CanBuTouJin", "5594039d03d519f20959480edcf36bf2b788582b", "残布头巾"),
    "cu_bu_bang_tui": ("CuBuBangTui", "682dcc5b4a2645ef699e64eb0272c3e9f9e4a19d", "粗布绑腿"),
    "cu_bu_mian_jin": ("CuBuMianJin", "e9af01961946c7b831d402b6919bcc3182f2bb37", "粗布面巾"),
    "cu_ma_dou_peng": ("CuMaDouPeng", "dd9b9f6732da9e238cecbe8421fdd9b57aff165a", "粗麻斗篷"),
    "gu_pian_jian_jia": ("GuPianJianJia", "a8b9da7882a67e6ca8dfc8a0b7979be1e30ef611", "骨片肩甲"),
    "ku_cao_guo_jiao": ("KuCaoGuoJiao", "43c092a231605c923059f9e82529535020449808", "枯草裹脚"),
    "pi_sheng_hu_wan": ("PiShengHuWan", "883d7e724beed8a607dab0cb2616dfa77ef342af", "皮绳护腕"),
    "shou_ya_xiang_lian": ("ShouYaXiangLian", "a3637fe605af6eef6350e1fd6c74cdf7ba73b84c", "兽牙项链"),
    "xiu_pian_hu_mu": ("XiuPianHuMu", "35821c574d5430b47804c56ebad3c43d8418eedf", "锈片护目"),
    "war_helm": ("WarHelm", "9387d3ddec4a005f37a3e1975343ce8bda382f93", "战盔"),
    "war_chest": ("WarChest", "c1bbb4591083c11c700c446379a42d411fcc2003", "战甲"),
    "war_legs": ("WarLegs", "a79216855975d4855ddd1edf85a674f3071e2f0d", "战裙与战靴"),
    "war_cloak": ("WarCloak", "e1fff92a6b4e8939b9f47dbfeacd6af7ccf59556", "战披风"),
    "war_suit": ("WarSuit", "6ba71262c855c99cd19d2a035becb434bbb5431e", "战装套装"),
}
ENGLISH = ("Ragged Turban", "Linen Leg Wraps", "Linen Face Wrap", "Coarse Hemp Cloak",
           "Bone Plate Pauldron", "Dry Grass Foot Wraps", "Leather Cord Bracers", "Fang Necklace",
           "Rust Plate Goggles", "War Helm", "War Chest", "War Legs and Boots", "War Cloak", "War Suit")
# 物品提示里的一句描述（中文、英文）：普通穿搭只是外观，战装按铁甲算防御、与原版同部位盔甲互斥。
DESCRIPTIONS = {
    "can_bu_tou_jin": ("戴在头上，只是外观", "Worn on the head; appearance only"),
    "cu_bu_bang_tui": ("绑在两条小腿上，只是外观", "Wrapped around both shins; appearance only"),
    "cu_bu_mian_jin": ("蒙在脸上，只是外观", "Worn over the face; appearance only"),
    "cu_ma_dou_peng": ("披在背后，只是外观", "Worn on the back; appearance only"),
    "gu_pian_jian_jia": ("戴在左肩，只是外观", "Worn on the left shoulder; appearance only"),
    "ku_cao_guo_jiao": ("裹在两只脚上，只是外观", "Wrapped around both feet; appearance only"),
    "pi_sheng_hu_wan": ("系在两只手腕上，只是外观", "Tied around both wrists; appearance only"),
    "shou_ya_xiang_lian": ("挂在脖子上，只是外观", "Worn around the neck; appearance only"),
    "xiu_pian_hu_mu": ("戴在眼前，只是外观", "Worn over the eyes; appearance only"),
    "war_helm": ("按铁头盔算防御；不能和原版头盔同穿",
                 "Defends like an iron helmet; cannot be worn with a vanilla helmet"),
    "war_chest": ("按铁胸甲算防御；不能和原版胸甲同穿",
                  "Defends like an iron chestplate; cannot be worn with a vanilla chestplate"),
    "war_legs": ("按铁护腿加铁靴子算防御；不能和原版护腿、靴子同穿",
                 "Defends like iron leggings and boots; cannot be worn with vanilla leggings or boots"),
    "war_cloak": ("披在背后，只是外观", "Worn on the back; appearance only"),
    "war_suit": ("一件占头甲、身甲、腿甲、脚甲和披风位，按整套铁甲算防御；不能和原版盔甲同穿",
                 "One piece fills head, body, legs, feet and cloak; defends like a full iron set; "
                 "cannot be worn with vanilla armor"),
}
# 战装防御按原版铁甲给值，用原版物品组件登记；整件跨几个甲层时耐久按铁胸甲的一倍半。
IRON_DURABILITY = {"war_helm": 165, "war_chest": 240, "war_legs": 360, "war_suit": 360}
# 每件战装的护甲修饰：（修饰 id 后缀，原版槽组，数值）。头、胸单件挂 armor 槽组，由覆盖部位定落点；
# 跨甲层的护腿、整套按槽组拆开，按部位护甲据此分到腿和脚，合计仍是铁甲值（护腿 7、整套 15）。
IRON_ARMOR = {
    "war_helm": [("armor", "armor", 2)],
    "war_chest": [("armor", "armor", 6)],
    "war_legs": [("armor_legs", "legs", 5), ("armor_feet", "feet", 2)],
    "war_suit": [("armor_head", "head", 2), ("armor_body", "chest", 6),
                 ("armor_legs", "legs", 5), ("armor_feet", "feet", 2)],
}
IRON_ENCHANTABILITY = 9
# 不随 Bong 导入、由本仓自写的文字（护甲说明、零件提示），和导入文字一起写进语言文件。
EXTRA_LANG = (ROOT / "scripts/armor_lang.json", ROOT / "scripts/outfit_lang.json",
              ROOT / "scripts/attire_lang.json", ROOT / "scripts/guide_lang.json")
GHOST_SOURCE = ROOT / "model-source/ghost"
# 鬼市盔甲：id → (模型文件名, 部位, 中文名, 英文名, 中文描述, 英文描述)。名字和描述待 Gemini 4 定稿。
# 防御照原版同部位铁甲（IRON_ARMOR 同一取值规矩），只占一个部位的写 armor 槽组。
GHOST_ITEMS = {
    "po_mian_tie_kui": ("PoMianTieKui", "head", "破面铁盔", "Broken-Visor Iron Helm",
                        "半边面甲裂了一大块，护身本事同铁头盔一样，戴了就套不上寻常头盔。",
                        "Half the visor is split wide open. It guards like an iron helmet, and no ordinary "
                        "helmet fits over it."),
    "xue_wu_zha_jia": ("XueWuZhaJia", "chest", "血污札甲", "Blood-Fouled Lamellar",
                       "黑渍干在层层铁片缝中，防身抵得上铁胸甲，不可再与寻常胸甲同穿。",
                       "Black stains have dried between the rows of iron plates. Protects like an iron "
                       "chestplate; cannot be worn with an ordinary one."),
    "xing_tu_tie_jing": ("XingTuTieJing", "legs", "刑徒铁胫", "Convict's Iron Greaves",
                         "脚踝悬着半截断链，防御抵铁护腿加铁靴，只是再穿不上寻常护腿与靴子。",
                         "Half a broken chain hangs at one ankle. Protects like iron leggings plus iron "
                         "boots, and leaves no room for ordinary leggings or boots."),
    "guo_shi_bu_dou_peng": ("GuoShiBuDouPeng", "cloak", "裹尸布斗篷", "Shroud Cloak",
                            "背上印着张开五指的红手印，灰白下摆烂成条。披着只作外观，半点不加防御。",
                            "A red handprint, five fingers spread, marks the back; the grey-white hem is in "
                            "ribbons. Worn for looks only, with no defense at all."),
}
WAR_BINDINGS = {
    "armorHead": ("armor_head", "head"), "armorBody": ("armor_body", "chest"),
    "armorLeftArm": ("armor_body", "l_upper_arm"), "armorRightArm": ("armor_body", "r_upper_arm"),
    "armorLeftLeg": ("armor_legs", "l_thigh"), "armorRightLeg": ("armor_legs", "r_thigh"),
    "armorLeftBoot": ("armor_feet", "l_foot"), "armorRightBoot": ("armor_feet", "r_foot"),
    "cloak": ("cape", "chest"),
}


def war_components(item_id):
    """原版组件 JSON：按槽组登记的护甲、耐久、铁锭修补、附魔能力。"""
    modifiers = [{"type": "minecraft:armor", "amount": amount, "id": f"bs3d_gear:{item_id}.{suffix}",
                  "operation": "add_value", "slot": slot} for suffix, slot, amount in IRON_ARMOR[item_id]]
    return {"minecraft:attribute_modifiers": modifiers, "minecraft:max_damage": IRON_DURABILITY[item_id],
            "minecraft:repairable": {"items": "minecraft:iron_ingot"},
            "minecraft:enchantable": {"value": IRON_ENCHANTABILITY}}


# 鬼市盔甲照同部位的战甲取值；斗篷只是外观，没有组件。
GHOST_IRON = {"head": "war_helm", "chest": "war_chest", "legs": "war_legs"}
# 带血的旧货，护甲照旧，耐久约为同部位战甲的七成。
GHOST_DURABILITY = {"head": 115, "chest": 170, "legs": 250}


def ghost_components(item_id, slot):
    """鬼市盔甲按同部位的铁甲取值（护甲、修补、附魔），耐久另有一表，修饰 id 换成本件自己的、后缀照旧。"""
    source = GHOST_IRON.get(slot)
    if source is None:
        return None
    components = war_components(source)
    for modifier in components["minecraft:attribute_modifiers"]:
        modifier["id"] = modifier["id"].replace(f"bs3d_gear:{source}.", f"bs3d_gear:{item_id}.")
    components["minecraft:max_damage"] = GHOST_DURABILITY[slot]
    return components


def json_text(value):
    return json.dumps(value, ensure_ascii=False, indent=2) + "\n"


def source_path(item_id, name):
    if item_id.startswith("war_"):
        return f"modelScript/models/armor/warhelm/{name}.bbmodel"
    return f"modelScript/gear/{item_id}/{name}_tex.bbmodel"


def read_source(path, expected):
    data = (SOURCE / path).read_bytes()
    digest = hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest()
    if digest != expected:
        raise ValueError(f"源对象不匹配：{path} ({digest})")
    return json.loads(data)


def descendants(group):
    yield group
    for child in group.get("children", []):
        if isinstance(child, dict):
            yield from descendants(child)


def cube_ids(group):
    return [child for node in descendants(group) for child in node.get("children", [])
            if isinstance(child, str)]


def binding(item_id, name):
    if item_id.startswith("war_"):
        return WAR_BINDINGS[name]
    fixed = {"can_bu_tou_jin": ("head", "head"), "xiu_pian_hu_mu": ("eyes", "head"),
             "shou_ya_xiang_lian": ("neck", "chest")}
    if item_id in fixed:
        return fixed[item_id]
    if item_id == "cu_bu_mian_jin":
        return "face", "head" if name == "head_mount" else "chest"
    if item_id == "gu_pian_jian_jia":
        chest = name.startswith("strap_") or name == "chest_anchor"
        return "left_shoulder", "chest" if chest else "l_upper_arm"
    if item_id == "cu_ma_dou_peng":
        if name == "hood":
            return "cape", "head"
        if name in ("mantle_r", "drape_r"):
            return "cape", "r_upper_arm"
        if name in ("mantle_l", "drape_l"):
            return "cape", "l_upper_arm"
        return "cape", "chest"
    paired = {"cu_bu_bang_tui": ("leg", "shin"), "ku_cao_guo_jiao": ("foot", "foot"),
              "pi_sheng_hu_wan": ("wrist", "forearm")}
    layer, bone = paired[item_id]
    side = "r" if "_r_" in name else "l"
    return ("right_" if side == "r" else "left_") + layer, side + "_" + bone


def mirror_cube(cube):
    """反射 x，交换东西面；侧面翻 U、顶底面翻 V，并反转 UV 旋转。"""
    low, high = cube["from"][0], cube["to"][0]
    cube["from"][0], cube["to"][0] = -high, -low
    cube["origin"][0] *= -1
    rotation = cube.setdefault("rotation", [0, 0, 0])
    rotation[1], rotation[2] = -rotation[1], -rotation[2]
    faces = cube["faces"]
    west, east = faces.pop("west", None), faces.pop("east", None)
    if east is not None:
        faces["west"] = east
    if west is not None:
        faces["east"] = west
    for name, face in faces.items():
        if "uv" not in face:
            continue
        # 六个面的贴图横向都沿 x（顶底面同原版、Blockbench），左右镜像一律翻 u。
        face["uv"][0], face["uv"][2] = face["uv"][2], face["uv"][0]
        face["rotation"] = (-face.get("rotation", 0)) % 360


# 战裙护胫：源模型侧板外表面正好落在腿面 x=±2 上，和人体腿深度打架、时隐时现；
# 侧板整块往外挪，前后板和绑带的外缘跟到新位置。
GREAVE_OUT = 0.25
GREAVE_EDGE = 2.0


def push_greave(cube):
    name = cube["name"]
    if not name.startswith("greave_"):
        return
    sign = 1 if name.endswith("_l") else -1
    outer = "to" if sign > 0 else "from"
    if abs(cube[outer][0] - sign * GREAVE_EDGE) > 1e-6:
        raise ValueError(f"护胫外缘不在腿面上，源模型变了要重新核对：{name}")
    cube[outer][0] = round(cube[outer][0] + sign * GREAVE_OUT, 6)
    if name.startswith("greave_side_"):
        inner = "from" if sign > 0 else "to"
        cube[inner][0] = round(cube[inner][0] + sign * GREAVE_OUT, 6)
        cube["origin"][0] = round(cube["origin"][0] + sign * GREAVE_OUT, 6)

def adapt(original, item_id):
    model = copy.deepcopy(original)
    if model.get("animations"):
        raise ValueError("源文件出现动画，必须重新核对转换")
    war = item_id.startswith("war_")
    groups = model["outliner"]
    if not war:
        if len(groups) != 1 or groups[0]["name"] != "root" or any(groups[0].get("rotation", [])):
            raise ValueError("gear 根分组与固定契约不符")
        groups = groups[0]["children"]
    groups = [g for g in groups if g["name"] != "reference"]
    elements = {c["uuid"]: c for c in model["elements"]}
    bindings, selected = [], []
    for group in groups:
        layer, bone = binding(item_id, group["name"])
        pivot = RIG["bones"][bone]["pivot"]
        if group["name"] == "armorHead":
            group["rotation"] = [0, 0, 0]
        for node in descendants(group):
            origin = node.setdefault("origin", [0, 0, 0])
            rotation = node.setdefault("rotation", [0, 0, 0])
            if not war:
                origin[0] *= -1
                rotation[1], rotation[2] = -rotation[1], -rotation[2]
            node["origin"] = [round(v - p, 6) for v, p in zip(origin, pivot)]
        for cube_id in cube_ids(group):
            cube = elements[cube_id]
            if not war:
                mirror_cube(cube)
            for key in ("from", "to", "origin"):
                cube[key] = [round(v - p, 6) for v, p in zip(cube[key], pivot)]
            if war:
                push_greave(cube)
            selected.append(cube)
        bindings.append({"segment": group["name"], "layer": layer, "bone": bone})
    if len({c["uuid"] for c in selected}) != len(selected):
        raise ValueError("分段重复引用立方体")
    model["outliner"], model["elements"] = groups, selected
    for texture in model["textures"]:
        if not texture.get("source", "").startswith("data:image/png;base64,"):
            raise ValueError("缺少内嵌 PNG")
        for key in ("path", "relative_path", "folder"):
            texture.pop(key, None)
    return model, bindings


def build_outputs():
    outputs, sources, languages = {}, [], {"zh_cn": {}, "en_us": {}}
    previews = []
    catalog = ["# 固定版本 Bong 穿搭与鬼市盔甲；几何为骨枢轴局部像素。战装四件和鬼市盔甲用 bs3d_gear:components 登记原版护甲组件，"
               "其余只是外观。", "version: 1"]
    for (item_id, (name, blob, title)), english in zip(SOURCE_BLOBS.items(), ENGLISH, strict=True):
        path = source_path(item_id, name)
        model, bindings = adapt(read_source(path, blob), item_id)
        previews.append((item_id, model, bindings))
        components = war_components(item_id) if item_id in IRON_ARMOR else None
        add_item(outputs, catalog, languages, item_id, name, title, english, DESCRIPTIONS[item_id], bindings, model,
                 components)
        sources.append({"id": item_id, "path": path, "blob_sha1": blob, "mirror_x": not item_id.startswith("war_"),
                        "cubes": len(model["elements"]), "bindings": bindings})
    ghost_sources = []
    for item_id, (name, slot, title, english, zh, en) in GHOST_ITEMS.items():
        folder = GHOST_SOURCE / item_id
        design, texture = (folder / "design.json").read_bytes(), (folder / "texture.png").read_bytes()
        spec = {**json.loads(design), "id": item_id, "slot": slot}
        model, bindings = ghost_wear.bbmodel(spec, texture), ghost_wear.bindings(spec)
        previews.append((item_id, model, bindings))
        add_item(outputs, catalog, languages, item_id, name, title, english, (zh, en), bindings, model,
                 ghost_components(item_id, slot))
        ghost_sources.append({"id": item_id, "path": f"model-source/ghost/{item_id}",
                              "design_sha1": hashlib.sha1(design).hexdigest(),
                              "texture_sha1": hashlib.sha1(texture).hexdigest(),
                              "cubes": len(model["elements"]), "bindings": bindings})
    # 鬼市货进 Story 庙会鬼市的独有货标签：标签跨模组合并，Gear 只出数据，Story 不必反过来依赖 Gear。
    outputs[RESOURCE / "data/meridian_story/tags/item/ghost_market/temple_wares.json"] = json_text(
        {"replace": False, "values": [f"bs3d_gear:{item_id}" for item_id in GHOST_ITEMS]})
    outputs[RESOURCE / "bs3d/gear/items.txtpb"] = "\n".join(catalog) + "\n"
    outputs[RESOURCE / "bs3d/gear/sources.json"] = json_text({"repository": "Kizunad/Bong", "commit": SOURCE_REF,
                                                            "models": sources, "ghost": ghost_sources})
    extra = [json.loads(path.read_text(encoding="utf-8")) for path in EXTRA_LANG]
    for locale, values in languages.items():
        for key, value in (entry for part in extra for entry in part[locale].items()):
            if key in values:
                raise ValueError(f"自写文字与导入文字重键：{key}")
            values[key] = value
        values["itemGroup.bs3d_gear.equipment"] = "Gear 装备" if locale == "zh_cn" else "Gear Equipment"
        outputs[RESOURCE / f"assets/bs3d_gear/lang/{locale}.json"] = json_text(values)
    outputs[ROOT / "docs/generated/rig-overlays.svg"] = preview_svg(previews)
    return outputs


def add_item(outputs, catalog, languages, item_id, name, title, english, descriptions, bindings, model,
             components=None):
    """一件穿搭的模型、清单条目（有护甲时带原版组件）、物品模型和中英文字。"""
    outputs[RESOURCE / f"bs3d/gear/models/{name}.bbmodel"] = json_text(model)
    description_key = f"item.bs3d_gear.{item_id}.description"
    catalog.extend(["items {", f'  id: "bs3d_gear:{item_id}"',
                    f'  description_translation_key: "{description_key}"',
                    '  creative_tab: "bs3d_gear:equipment"'])
    if components:
        text = json.dumps(components, separators=(",", ":"))
        catalog.append(f"  optional_fields {{ id: \"bs3d_gear:components\" json: '{text}' }}")
    catalog.extend(["  wearable {", f'    title: "{title}"', f'    model: "bs3d_gear:{item_id}"'])
    for b in bindings:
        catalog.append('    slots { layer: "%(layer)s" bone: "%(bone)s" segment: "%(segment)s" }' % b)
    catalog.extend([f'    asset {{ file: "models/{name}.bbmodel" mode: MODEL_RENDER_MODE_RAW_SEGMENTS',
                    '      open_animation: "" close_animation: "" }', "  }", "}"])
    item_icon(outputs, item_id)
    languages["zh_cn"][f"item.bs3d_gear.{item_id}"] = title
    languages["en_us"][f"item.bs3d_gear.{item_id}"] = english
    languages["zh_cn"][description_key], languages["en_us"][description_key] = descriptions



def item_icon(outputs, item_id):
    """照原版盔甲：只有穿在身上是 3D 模型；背包、手持、掉地上、展示框都画这件自己的 2D 图标。
    图标 textures/item/<id>_icon.png 是 CPA 照游戏内实拍画的，不是生成物；这里只出指向它的两份 json。"""
    outputs[RESOURCE / f"assets/bs3d_gear/items/{item_id}.json"] = json_text(
        {"model": {"type": "minecraft:model", "model": f"bs3d_gear:item/{item_id}_icon"}})
    outputs[RESOURCE / f"assets/bs3d_gear/models/item/{item_id}_icon.json"] = json_text(
        {"parent": "minecraft:item/generated", "textures": {"layer0": f"bs3d_gear:item/{item_id}_icon"}})


def rotated(point, node):
    origin = node.get("origin", [0, 0, 0])
    x, y, z = [v - p for v, p in zip(point, origin)]
    rx, ry, rz = map(math.radians, node.get("rotation", [0, 0, 0]))
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    return [v + p for v, p in zip((x, y, z), origin)]


def preview_cubes(model, bindings):
    """和 BS3D 一样先应用立方体旋转，再从子到父应用组旋转，最后加回绑定枢轴。"""
    cubes = {cube["uuid"]: cube for cube in model["elements"]}
    result = []

    def visit(group, ancestors, pivot):
        chain = [group] + ancestors
        for child in group["children"]:
            if isinstance(child, dict):
                visit(child, chain, pivot)
                continue
            cube = cubes[child]
            vertices = []
            for corner in range(8):
                point = [cube["to" if corner & (1 << axis) else "from"][axis] for axis in range(3)]
                for node in [cube] + chain:
                    point = rotated(point, node)
                vertices.append([v + p for v, p in zip(point, pivot)])
            result.append(vertices)

    for group, binding in zip(model["outliner"], bindings, strict=True):
        visit(group, [], RIG["bones"][binding["bone"]]["pivot"])
    return result


def preview_svg(previews):
    """静止姿态骨枢轴叠加图；像素坐标不重定比例，可直接检查镜像和段间错位。"""
    row_height, width, scale = 280, 960, 6
    height = 60 + row_height * len(previews)
    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}">',
           '<rect width="100%" height="100%" fill="#fafafa"/>',
           '<g font-family="sans-serif" fill="#25313d" font-size="14">',
           '<text x="16" y="22">Bong wear / PA bind pivots / front, side, back</text>',
           '<text x="16" y="44">Blue: transformed cube edges. Red: shared PA bone pivots. Units: pixels.</text>']
    edges = [(a, a ^ bit) for a in range(8) for bit in (1, 2, 4) if a < (a ^ bit)]
    chains = [("head", "chest", "waist", "pelvis")]
    for side in ("r", "l"):
        chains.extend([("chest", f"{side}_upper_arm", f"{side}_forearm"),
                       ("pelvis", f"{side}_thigh", f"{side}_shin", f"{side}_foot")])
    for row, (item_id, model, bindings) in enumerate(previews):
        top = 60 + row * row_height
        svg.append(f'<text x="16" y="{top + 16}">{item_id}</text>')
        cubes = preview_cubes(model, bindings)
        for view in range(3):
            def project(point):
                horizontal = (point[0], point[2], -point[0])[view]
                return f'{160 + 320 * view + scale * horizontal:.2f},{top + 236 - scale * point[1]:.2f}'

            paths = []
            for cube in cubes:
                points = [project(point) for point in cube]
                paths.extend(f'M{points[a]}L{points[b]}' for a, b in edges)
            svg.append(f'<path d="{" ".join(paths)}" fill="none" stroke="#447fa4" '
                       'stroke-opacity="0.32" stroke-width="0.55"/>')
            for chain in chains:
                points = " ".join(project(RIG["bones"][name]["pivot"]) for name in chain)
                svg.append(f'<polyline points="{points}" fill="none" stroke="#df9696" stroke-width="1"/>')
            for bone in RIG["bones"].values():
                x, y = project(bone["pivot"]).split(",")
                svg.append(f'<circle cx="{x}" cy="{y}" r="2" fill="#c43e3e"/>')
        svg.append(f'<path d="M16,{top + row_height - 8}H944" stroke="#d9dfe5"/>')
    return "\n".join(svg + ["</g>", "</svg>"]) + "\n"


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
    print(f"Bong 穿搭 {len(SOURCE_BLOBS)} 件、鬼市盔甲 {len(GHOST_ITEMS)} 件，{len(outputs)} 个生成资源，固定源校验通过")


if __name__ == "__main__":
    main()
