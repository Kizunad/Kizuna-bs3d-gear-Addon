#!/usr/bin/env python3
"""生成八套成套护具（镖师、山贼、皮甲、棉甲、锁子甲、札甲、山文甲、藤甲，共 30 件）的 bbmodel、穿戴清单、物品模型和附魔标签。

每件的几何和贴图在 model-source/sets/<id>/：design.json 写模型空间绝对像素（脚底 y=0，人面朝 −z，人物左手边 +x，
和 rig.json 一致；臂骨也是 −z 朝前）和每面的贴图矩形，texture.png 一格对一像素。名字和说明写在 scripts/armor_lang.json。
"""

import argparse
import base64
import json
import uuid
from pathlib import Path

import ghost_wear  # 逐面 UV 的求法和鬼市盔甲同一份
import import_bong_wear  # 物品图标两份 json 和导入件同一个出法

ROOT = Path(__file__).resolve().parents[1]
RESOURCE = ROOT / "src/main/resources"
SOURCE = ROOT / "model-source/sets"
RIG = ghost_wear.RIG["bones"]
NAMESPACE = uuid.UUID("0b7f5c1e-93d4-4f0a-8a55-51c2de7746a1")
# 耐久：各部位底数照原版（头 11、身 16、腿 15），臂没有原版对照，取 13；乘每种料的倍数。
DURABILITY_BASE = {"head": 11, "body": 16, "arms": 13, "legs": 15, "cape": 11}
# 每种料：耐久倍数、附魔能力、韧性、默认修补材料。原版倍数：皮 5、锁链和铁 15、钻石 33、下界合金 37；
# 原版韧性：钻石 2、下界合金 3，其余 0。
MATERIALS = {
    "cloth": (5, 15, 0, "#minecraft:wool"),
    "scrap": (5, 12, 0, "minecraft:leather"),
    "leather": (7, 15, 0, "minecraft:leather"),
    "brigandine": (15, 12, 0, "minecraft:iron_ingot"),
    "mail": (17, 12, 0, "minecraft:iron_ingot"),
    "lamellar": (24, 9, 1, "minecraft:iron_ingot"),
    "shanwen": (28, 10, 2, "minecraft:iron_ingot"),
    "rattan": (7, 15, 0, "minecraft:vine"),
}
# id → (模型文件名, 料, 部位, 护甲, 克重[, 修补材料])。护甲和原版同一把尺子，每件不低于同部位的皮甲、不高于下界合金：
# 头 1–3、身 3–8、腿 2–6；原版没有臂甲，臂按身甲的三分之二折（铁臂甲 4 比铁胸甲 6），2–5⅓。
# 镖师、山贼、皮在皮甲到锁链之间，棉甲在锁链到铁之间，锁子甲约等于铁，札甲、山文甲在铁到钻石之间，
# 山文甲最硬，韧性到钻石为止；藤甲和皮甲同档，只是更轻。
# 披肩是披风位的零件，叠在身甲上面，单独一件够不到皮胸甲。
ITEMS = {
    "biao_mao": ("BiaoMao", "cloth", "head", 1, 300),
    "biao_hao_kan": ("BiaoHaoKan", "cloth", "body", 3, 900),
    "biao_hu_wan": ("BiaoHuWan", "cloth", "arms", 2, 600, "minecraft:leather"),
    "biao_bang_tui": ("BiaoBangTui", "cloth", "legs", 2, 700),
    "shan_zei_kui": ("ShanZeiKui", "scrap", "head", 1, 600),
    "shou_pi_pi_jian": ("ShouPiPiJian", "scrap", "cape", 0.5, 1500),
    "tie_pian_hu_xin": ("TiePianHuXin", "scrap", "body", 3, 2200, "minecraft:iron_ingot"),
    "shan_zei_chan_shou": ("ShanZeiChanShou", "scrap", "arms", 2, 500),
    "pi_jia_kui": ("PiJiaKui", "leather", "head", 1.25, 900),
    "pi_jia_shen": ("PiJiaShen", "leather", "body", 3.5, 3500),
    "pi_jia_bi": ("PiJiaBi", "leather", "arms", 2.25, 1200),
    "pi_jia_tui": ("PiJiaTui", "leather", "legs", 2.5, 2200),
    "mian_jia_kui": ("MianJiaKui", "brigandine", "head", 2, 1800),
    "mian_jia_shen": ("MianJiaShen", "brigandine", "body", 5.25, 6500),
    "mian_jia_bi": ("MianJiaBi", "brigandine", "arms", 3.5, 2400),
    "mian_jia_tui": ("MianJiaTui", "brigandine", "legs", 4.25, 3600),
    "suo_zi_dou_mou": ("SuoZiDouMou", "mail", "head", 2.25, 2000),
    "suo_zi_shan": ("SuoZiShan", "mail", "body", 6, 8000),
    "zha_jia_kui": ("ZhaJiaKui", "lamellar", "head", 2.5, 2600),
    "zha_jia_shen": ("ZhaJiaShen", "lamellar", "body", 7, 9500),
    "zha_jia_bi": ("ZhaJiaBi", "lamellar", "arms", 4.5, 3800),
    "zha_jia_qun": ("ZhaJiaQun", "lamellar", "legs", 5.5, 6000),
    "shan_wen_kui": ("ShanWenKui", "shanwen", "head", 2.75, 2900),
    "shan_wen_shen": ("ShanWenShen", "shanwen", "body", 7.5, 11500),
    "shan_wen_bi": ("ShanWenBi", "shanwen", "arms", 5, 4500),
    "shan_wen_qun": ("ShanWenQun", "shanwen", "legs", 5.75, 7200),
    "teng_kui": ("TengKui", "rattan", "head", 1.25, 600),
    "teng_shen": ("TengShen", "rattan", "body", 3.5, 2400),
    "teng_bi": ("TengBi", "rattan", "arms", 2.25, 800),
    "teng_tui": ("TengTui", "rattan", "legs", 2.5, 1500),
}
LAYERS = {"head": "armor_head", "body": "armor_body", "arms": "armor_arms", "legs": "armor_legs", "cape": "cape"}
# 附魔台和铁砧按标签挑物品；臂甲照铁臂甲归胸甲。披肩是零件，和身甲、臂甲同穿，不再给附魔，只算耐久附魔。
TAGS = {"head": "head_armor", "body": "chest_armor", "arms": "chest_armor", "legs": "leg_armor"}


def stable_uuid(*parts):
    return str(uuid.uuid5(NAMESPACE, "/".join(parts)))


def bbmodel(item_id, file, design, texture):
    """顶层每段一组，坐标减去绑定骨枢轴，和 import_bong_wear 的输出同形。"""
    bones = {segment["segment"]: segment["bone"] for segment in design["segments"]}
    groups = {name: {"name": name, "origin": [0, 0, 0], "rotation": [0, 0, 0],
                     "uuid": stable_uuid(item_id, name), "children": []} for name in bones}
    elements = []
    for index, cube in enumerate(design["cubes"]):
        pivot = RIG[bones[cube["segment"]]]["pivot"]
        low, high = cube["from"], cube["to"]
        origin = cube.get("origin") or [(a + b) / 2 for a, b in zip(low, high)]
        faces = {}
        for face, rect in cube["faces"].items():
            uv, rotation = ghost_wear.face_uv(face, rect)
            faces[ghost_wear.BB_FACE[face]] = {"uv": uv, "texture": 0, **({"rotation": rotation} if rotation else {})}
        local = [[round(v - p, 6) for v, p in zip(point, pivot)] for point in (low, high, origin)]
        element = {"name": cube["name"], "box_uv": False, "rescale": False, "type": "cube",
                   "uuid": stable_uuid(item_id, cube["segment"], cube["name"], str(index)),
                   "from": local[0], "to": local[1], "origin": local[2],
                   "rotation": cube.get("rotation", [0, 0, 0]), "faces": faces}
        elements.append(element)
        groups[cube["segment"]]["children"].append(element["uuid"])
    width, height = design["texture"]
    return {"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": file,
            "resolution": {"width": width, "height": height}, "elements": elements, "outliner": list(groups.values()),
            "textures": [{"name": f"{item_id}.png", "id": "0", "width": width, "height": height, "uv_width": width,
                          "uv_height": height, "uuid": stable_uuid(item_id, "texture"),
                          "source": "data:image/png;base64," + base64.b64encode(texture).decode()}]}


def components(item_id, material, part, armor, repair=None):
    factor, enchantability, toughness, default_repair = MATERIALS[material]
    values = [("armor", armor)] + ([("armor_toughness", toughness)] if toughness else [])
    result = {"minecraft:attribute_modifiers": [
        {"type": f"minecraft:{kind}", "amount": amount, "id": f"bs3d_gear:{item_id}.{kind}",
         "operation": "add_value", "slot": "armor"} for kind, amount in values],
        "minecraft:max_damage": DURABILITY_BASE[part] * factor,
        "minecraft:repairable": {"items": repair or default_repair}}
    if part in TAGS:
        result["minecraft:enchantable"] = {"value": enchantability}
    return result


def catalog_entry(item_id, title, file, segments, component, grams):
    lines = ["items {", f'  id: "bs3d_gear:{item_id}"',
             f'  description_translation_key: "item.bs3d_gear.{item_id}.description"',
             '  creative_tab: "bs3d_gear:equipment"',
             "  optional_fields { id: \"bs3d_gear:components\" json: '%s' }"
             % json.dumps(component, separators=(",", ":")),
             "  optional_fields { id: \"bs3d_weights:weight\" json: '{\"grams\":%d}' }" % grams,
             "  wearable {", f'    title: "{title}"', f'    model: "bs3d_gear:{item_id}"']
    lines += ['    slots { layer: "%(layer)s" bone: "%(bone)s" segment: "%(segment)s" }' % s for s in segments]
    return lines + [f'    asset {{ file: "models/{file}.bbmodel" mode: MODEL_RENDER_MODE_RAW_SEGMENTS',
                    '      open_animation: "" close_animation: "" }', "  }", "}"]


def tag_outputs():
    """附魔标签里别的物品是手写的，留着原样，已有的不挪位置，只把本脚本缺的补在后面。"""
    wanted = {"durability": list(ITEMS)}
    for item_id, (_, _, part, *_rest) in ITEMS.items():
        if part in TAGS:
            wanted.setdefault(TAGS[part], []).append(item_id)
    outputs = {}
    for tag, ids in wanted.items():
        path = RESOURCE / f"data/minecraft/tags/item/enchantable/{tag}.json"
        ids = [f"bs3d_gear:{item_id}" for item_id in ids]
        values = json.loads(path.read_text(encoding="utf-8"))["values"]
        outputs[path] = import_bong_wear.json_text({"values": values + [value for value in ids if value not in values]})
    return outputs


def build_outputs():
    outputs = tag_outputs()
    titles = json.loads((ROOT / "scripts/armor_lang.json").read_text(encoding="utf-8"))["zh_cn"]
    catalog = ["# 八套成套护具，由 scripts/make_armor_sets.py 生成，不要手改。防御、耐久、修补、附魔登记在 bs3d_gear:components，",
               "# 重量登记在 bs3d_weights:weight（克）。", "version: 1"]
    for item_id, (file, material, part, armor, grams, *repair) in ITEMS.items():
        folder = SOURCE / item_id
        design = json.loads((folder / "design.json").read_text(encoding="utf-8"))
        if {segment["layer"] for segment in design["segments"]} != {LAYERS[part]}:
            raise SystemExit(f"{item_id} 的层和部位 {part} 对不上")
        model = bbmodel(item_id, file, design, (folder / "texture.png").read_bytes())
        outputs[RESOURCE / f"bs3d/gear/models/{file}.bbmodel"] = import_bong_wear.json_text(model)
        import_bong_wear.item_icon(outputs, item_id)
        catalog += catalog_entry(item_id, titles[f"item.bs3d_gear.{item_id}"], file, design["segments"],
                                 components(item_id, material, part, armor, *repair), grams)
    outputs[RESOURCE / "bs3d/gear/sets.txtpb"] = "\n".join(catalog) + "\n"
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
    print(f"成套护具：{len(ITEMS)} 件，{len(outputs)} 个生成资源")


if __name__ == "__main__":
    main()
