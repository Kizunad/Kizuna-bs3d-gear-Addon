#!/usr/bin/env python3
"""生成江湖行头（衣裳、帽、鞋、披风、挂件）的模型、穿戴清单、物品模型和附魔标签。

源文件在 model-source/outfits/：outfits.json 写护甲、克重和层位，有护甲的再写耐久和修补材料，<id>/<id>.bbmodel 是自制模型，
坐标已减去绑定骨枢轴，一格贴图对一像素。名字和说明写在 scripts/outfit_lang.json，由 import_bong_wear.py 并进语言文件。
"""

import argparse
import json
from pathlib import Path

import import_bong_wear

ROOT = Path(__file__).resolve().parents[1]
RESOURCE = ROOT / "src/main/resources"
SOURCE = ROOT / "model-source/outfits"
LANG = ROOT / "scripts/outfit_lang.json"
TAGS = RESOURCE / "data/minecraft/tags/item/enchantable"
# 占甲位的照成套护具附魔：部位标签，和按修补材料定的附魔能力。
ARMOR_TAGS = {"armor_head": "head_armor", "armor_body": "chest_armor", "armor_arms": "chest_armor",
              "armor_legs": "leg_armor", "armor_feet": "foot_armor"}
ENCHANTABILITY = {"minecraft:leather": 15}


def load_items():
    return json.loads((SOURCE / "outfits.json").read_text(encoding="utf-8"))


def model_name(item_id):
    return "".join(word.capitalize() for word in item_id.split("_"))


def armor_tags(item):
    return {ARMOR_TAGS[slot["layer"]] for slot in item["slots"] if slot["layer"] in ARMOR_TAGS}


def components(item_id, item):
    # 有护甲的给一条护甲属性、耐久和修补；零件不进附魔台，占甲位的照护甲附魔。没护甲的只是装饰，不带耐久：
    # 有耐久的穿戴物每挨一下都要磨，玉佩、念珠会被打碎。
    if not item["armor"]:
        return {}
    (amount,) = item["armor"].values()
    result = {"minecraft:attribute_modifiers": [
                {"type": "minecraft:armor", "amount": amount, "id": f"bs3d_gear:{item_id}.armor",
                 "operation": "add_value", "slot": "armor"}],
            "minecraft:max_damage": item["max_damage"], "minecraft:repairable": {"items": item["repair"]}}
    if armor_tags(item):
        result["minecraft:enchantable"] = {"value": ENCHANTABILITY[item["repair"]]}
    return result


def tag_outputs(items):
    """附魔标签里别的条目是手写或别的脚本补的，留着原样，已有的不挪位置，缺的补在后面；没护甲的不留在里面。"""
    wanted = {tag: [] for tag in ("durability", *ARMOR_TAGS.values())}
    for item_id, item in items.items():
        if item["armor"]:
            for tag in {"durability"} | armor_tags(item):
                wanted[tag].append(f"bs3d_gear:{item_id}")
    own = {f"bs3d_gear:{item_id}" for item_id in items}
    outputs = {}
    for tag, ids in wanted.items():
        path = TAGS / f"{tag}.json"
        values = [value for value in json.loads(path.read_text(encoding="utf-8"))["values"]
                  if value not in own or value in ids]
        outputs[path] = import_bong_wear.json_text({"values": values + [value for value in ids if value not in values]})
    return outputs


def catalog_entry(item_id, item, title):
    lines = ["items {", f'  id: "bs3d_gear:{item_id}"',
             f'  description_translation_key: "item.bs3d_gear.{item_id}.description"',
             '  creative_tab: "bs3d_gear:equipment"']
    if registered := components(item_id, item):
        lines.append("  optional_fields { id: \"bs3d_gear:components\" json: '%s' }"
                     % json.dumps(registered, separators=(",", ":")))
    lines += ["  optional_fields { id: \"bs3d_weights:weight\" json: '{\"grams\":%d}' }" % item["grams"],
             "  wearable {", f'    title: "{title}"', f'    model: "bs3d_gear:{item_id}"']
    lines += ['    slots { layer: "%(layer)s" bone: "%(bone)s" segment: "%(segment)s" }' % s for s in item["slots"]]
    return lines + [f'    asset {{ file: "models/{model_name(item_id)}.bbmodel" mode: MODEL_RENDER_MODE_RAW_SEGMENTS',
                    '      open_animation: "" close_animation: "" }', "  }", "}"]


def build_outputs():
    outputs = {}
    items = load_items()
    titles = json.loads(LANG.read_text(encoding="utf-8"))["zh_cn"]
    catalog = ["# 江湖行头，由 scripts/make_outfits.py 生成，不要手改。防御、耐久、修补登记在 bs3d_gear:components，",
               "# 重量登记在 bs3d_weights:weight（克）。", "version: 1"]
    for item_id, item in items.items():
        model = json.loads((SOURCE / item_id / f"{item_id}.bbmodel").read_text(encoding="utf-8"))
        if [group["name"] for group in model["outliner"]] != [slot["segment"] for slot in item["slots"]]:
            raise SystemExit(f"{item_id} 的模型分段和层位对不上")
        outputs[RESOURCE / f"bs3d/gear/models/{model_name(item_id)}.bbmodel"] = import_bong_wear.json_text(model)
        import_bong_wear.item_icon(outputs, item_id)
        catalog += catalog_entry(item_id, item, titles[f"item.bs3d_gear.{item_id}"])
    outputs[RESOURCE / "bs3d/gear/outfits.txtpb"] = "\n".join(catalog) + "\n"
    return outputs | tag_outputs(items)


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
    print(f"江湖行头：{len(load_items())} 件，{len(outputs)} 个生成资源")


if __name__ == "__main__":
    main()
