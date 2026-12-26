#!/usr/bin/env python3
"""把各模型窗口交的行头包灌成 Gear 的模型、穿戴清单、物品模型、语言和「人 → 一身」表。

每包一个目录 model-source/attire/<组>/：
  outfits.json  件 → set、armor、grams、slots、excludes（同 model-source/outfits/outfits.json，多 excludes）；
                有护甲的再写 max_damage、repair，armor 为空的是装饰，不许带耐久
  lang.json     zh_cn、en_us 两份，每件一个名字和一条 .description
  sets.json     可省；人 → title、items（按穿的先后）、skin（可省，包内 skins/<人>.png）
  models/<件>/<件>.bbmodel  顶层组名就是 segment，坐标已减去绑定骨枢轴，会晃的骨套在里面
  icons/<件>.png            32×32；没有图标的件不进创造标签页，只能用指令拿

手里拿的和背上背的不是穿的衣物：层写 bs3d_gear:hand_prop（两手都拿时左手那件写
bs3d_gear:hand_prop_left）、bs3d_gear:back_prop，只给人物整身用，不进创造标签页。
"""

import argparse
import json
import re
import shutil
import struct
from pathlib import Path

import import_bong_wear
import make_outfits

ROOT = Path(__file__).resolve().parents[1]
RESOURCE = ROOT / "src/main/resources"
SOURCE = ROOT / "model-source/attire"
RIG = json.loads((RESOURCE / "assets/bs3d_gear/rig.json").read_text(encoding="utf-8"))["bones"]
LANG = ROOT / "scripts/attire_lang.json"
PROP_LAYERS = {"bs3d_gear:hand_prop", "bs3d_gear:hand_prop_left", "bs3d_gear:back_prop"}
LAYERS = PROP_LAYERS | {
    "head", "eyes", "face", "neck", "left_shoulder", "right_shoulder", "left_wrist", "right_wrist", "left_leg",
    "right_leg", "left_foot", "right_foot", "cape", "cloth_body", "cloth_legs", "belt",
    "armor_head", "armor_body", "armor_arms", "armor_legs", "armor_feet"}
FIELDS = {"set", "armor", "grams", "slots", "excludes"}
ARMOR_FIELDS = {"max_damage", "repair"}
ICON_SIZE = 32


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def png_size(path):
    return struct.unpack(">II", path.read_bytes()[16:24])


def problems_of(item_id, item, folder, lang):
    """一件的数据毛病，一次全列出来，免得交包的人改一条跑一趟。"""
    found = []
    if not re.fullmatch(r"[a-z][a-z0-9_]*", item_id):
        found.append("id 只能用小写字母、数字、下划线")
    wanted = FIELDS | (ARMOR_FIELDS if item.get("armor") else set())
    if set(item) - wanted or wanted - {"excludes"} - set(item):
        found.append(f"字段要正好是 {sorted(wanted)}（有护甲的才写耐久和修补材料）")
        return found
    layers = {slot["layer"] for slot in item["slots"]}
    excludes = item.get("excludes", [])
    if unknown := (layers | set(excludes)) - LAYERS:
        found.append(f"不认识的层 {sorted(unknown)}")
    if layers & set(excludes) or len(set(excludes)) != len(excludes):
        found.append("excludes 重复，或写了自己占的层")
    if unknown := {slot["bone"] for slot in item["slots"]} - set(RIG):
        found.append(f"不认识的骨 {sorted(unknown)}")
    if len(item["armor"]) > 1:
        found.append("armor 最多写一个部位")
    path = folder / "models" / item_id / f"{item_id}.bbmodel"
    if not path.is_file():
        found.append(f"缺 {path.relative_to(ROOT)}")
    elif [group["name"] for group in read(path)["outliner"]] != [slot["segment"] for slot in item["slots"]]:
        found.append("模型顶层组和 slots 的 segment 对不上（顺序也要一样）")
    for locale in ("zh_cn", "en_us"):
        for suffix in ("", ".description"):
            if not lang.get(locale, {}).get(f"item.bs3d_gear.{item_id}{suffix}"):
                found.append(f"lang.json 缺 {locale} 的{'说明' if suffix else '名字'}")
    icon = folder / "icons" / f"{item_id}.png"
    if icon.is_file() and png_size(icon) != (ICON_SIZE, ICON_SIZE):
        found.append(f"图标要 {ICON_SIZE}×{ICON_SIZE}")
    return found


def load():
    """读全部包，校验并合并；返回 件 → (数据, 包目录)、语言、人表。"""
    items, language, people, problems = {}, {"zh_cn": {}, "en_us": {}}, {}, []
    taken = set(make_outfits.load_items())
    for folder in sorted(path for path in SOURCE.iterdir() if path.is_dir()):
        lang = read(folder / "lang.json")
        for item_id, item in read(folder / "outfits.json").items():
            mine = problems_of(item_id, item, folder, lang)
            if item_id in items or item_id in taken:
                mine.append("id 和别的件重复")
            problems += [f"{folder.name}/{item_id}：{text}" for text in mine]
            items[item_id] = (item, folder)
        for locale in language:
            language[locale].update(lang.get(locale, {}))
        for person, outfit in (read(folder / "sets.json") if (folder / "sets.json").is_file() else {}).items():
            if person in people:
                problems.append(f"{folder.name}：人物 {person} 重复")
            people[person] = (outfit, folder)
    problems += person_problems(items, people) + repeated_names(language)
    if problems:
        raise SystemExit("行头包有问题：\n" + "\n".join(problems))
    return items, language, people


def repeated_names(language):
    """中英文名字在全 Gear 里不许重复，玩家靠名字分东西。"""
    found = []
    others = [read(ROOT / "scripts" / name) for name in ("armor_lang.json", "outfit_lang.json")]
    for locale, mine in language.items():
        owners = {}
        for table in [part[locale] for part in others] + [mine]:
            for key, name in table.items():
                if key.startswith("item.") and not key.endswith(".description"):
                    first = owners.setdefault(name, key)
                    if first != key:
                        found.append(f"{locale} 重名「{name}」：{first.split('.')[2]}、{key.split('.')[2]}")
    return found


def person_problems(items, people):
    own = set(items) | set(make_outfits.load_items())
    found = []
    for person, (outfit, folder) in people.items():
        layers = []
        for full in outfit["items"]:
            item_id = full.removeprefix("bs3d_gear:")
            if item_id not in own:
                found.append(f"{person}：没有 {full}")
            elif item_id in items:
                layers += {slot["layer"] for slot in items[item_id][0]["slots"]}
        if repeated := {layer for layer in layers if layers.count(layer) > 1}:
            found.append(f"{person}：同一层穿了两件 {sorted(repeated)}")
        if outfit.get("skin") and not (folder / outfit["skin"]).is_file():
            found.append(f"{person}：缺皮肤 {outfit['skin']}")
    return found


def in_tab(item, folder, item_id):
    layers = {slot["layer"] for slot in item["slots"]}
    return (folder / "icons" / f"{item_id}.png").is_file() and not layers & PROP_LAYERS


def catalog_entry(item_id, item, title, tab):
    lines = make_outfits.catalog_entry(item_id, item, title)
    if not tab:
        lines.remove('  creative_tab: "bs3d_gear:equipment"')
    at = next(index for index, line in enumerate(lines) if line.startswith("    asset {"))
    lines[at:at] = [f'    excludes: "{layer}"' for layer in item.get("excludes", [])]
    return lines


def build_outputs():
    items, language, people = load()
    outputs, copies = {}, {}
    catalog = ["# 人物行头和头身外观，由 scripts/make_attire.py 生成，不要手改。", "version: 1"]
    for item_id, (item, folder) in items.items():
        model = read(folder / "models" / item_id / f"{item_id}.bbmodel")
        outputs[RESOURCE / f"bs3d/gear/models/{make_outfits.model_name(item_id)}.bbmodel"] = (
            import_bong_wear.json_text(model))
        icon = folder / "icons" / f"{item_id}.png"
        if icon.is_file():
            import_bong_wear.item_icon(outputs, item_id)
            copies[RESOURCE / f"assets/bs3d_gear/textures/item/{item_id}_icon.png"] = icon
        title = language["zh_cn"][f"item.bs3d_gear.{item_id}"]
        catalog += catalog_entry(item_id, item, title, in_tab(item, folder, item_id))
    outputs[RESOURCE / "bs3d/gear/attire.txtpb"] = "\n".join(catalog) + "\n"
    language["zh_cn"]["commands.bs3d_gear.dress"] = "%s，%s 件，已备齐"
    language["en_us"]["commands.bs3d_gear.dress"] = "%s: %s pieces ready"
    outputs[LANG] = import_bong_wear.json_text(language)
    table = {}
    for person, (outfit, folder) in people.items():
        table[person] = {"title": outfit["title"], "items": outfit["items"]}
        if outfit.get("skin"):
            table[person]["skin"] = f"bs3d_gear:textures/entity/dress/{person}.png"
            copies[RESOURCE / f"assets/bs3d_gear/textures/entity/dress/{person}.png"] = folder / outfit["skin"]
    outputs[RESOURCE / "bs3d/gear/dress.json"] = import_bong_wear.json_text(table)
    outputs |= make_outfits.tag_outputs({item_id: item for item_id, (item, _) in items.items()})
    return outputs, copies, len(items), len(people)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    outputs, copies, items, people = build_outputs()
    for path, value in outputs.items():
        if args.check:
            if not path.exists() or path.read_text(encoding="utf-8") != value:
                raise SystemExit(f"生成资源漂移：{path.relative_to(ROOT)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(value, encoding="utf-8")
    for path, source in copies.items():
        if args.check:
            if not path.exists() or path.read_bytes() != source.read_bytes():
                raise SystemExit(f"图片和行头包里的不一样：{path.relative_to(ROOT)}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(source, path)
    print(f"行头包：{items} 件，{people} 个人")


if __name__ == "__main__":
    main()
