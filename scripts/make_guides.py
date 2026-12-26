#!/usr/bin/env python3
"""生成暂停菜单里的「江湖行头」「人物行头」两页图鉴，按套列出每件的图标、名字和说明。

只列进了创造标签页的件：没有图标的、手里拿的和背上背的道具不列，图标补上后重跑就有。
套名写在 scripts/guide_lang.json 的 guide.bs3d_gear.set.*，SETS 把清单里的套名对到键。
成套护具那页 armor_guide.json 是手写的，不归这里管。
"""

import argparse

import import_bong_wear
import make_attire
import make_outfits

ROOT = make_outfits.ROOT
DIALOGS = make_outfits.RESOURCE / "data/bs3d_gear/dialog"
SETS = {
    "斗笠蓑衣": "rain", "劲装": "fighter", "道士": "daoist", "僧人": "monk", "书生": "scholar", "披风面巾": "cloaks",
    "女子襦裙": "ruqun", "乞丐": "beggar", "猎户": "hunter", "商贾": "merchant",
    "捕快": "constable", "夜行衣": "night", "内廷": "court", "剑炉·湖边": "forge_old", "剑炉·成名": "forge_young",
    "行剑": "wanderer", "茜红": "madder", "鬼市主事": "warden", "药王洞隐医": "healer", "戏台大花脸": "opera",
    "悬空寺老僧": "cliff_monk", "守墓人": "tomb_keeper", "山贼头目": "bandit_chief", "鬼市旧货摊主": "oddsman",
    "鬼市旧书摊主": "bookseller", "鬼市药婆": "herbwife", "鬼市当摊掌柜": "pawner", "总镖头": "escort_chief",
    "钱庄掌柜": "banker", "赌坊庄家": "dealer", "说书先生": "storyteller", "老铁匠": "blacksmith",
    "镖师": "escort", "货郎": "peddler", "樵夫": "woodcutter", "店小二": "waiter", "掌柜": "innkeeper",
    "趟子手": "young_escort", "郎中": "apothecary", "轿夫": "sedan_bearer", "农夫": "farmer", "渔夫": "fisherman",
    "船夫": "boatman", "更夫": "watchman",
    "面具": "masks", "披风": "capes", "头饰": "headwear", "挂件": "pendants", "零件": "pieces"}


def text(key):
    return {"translate": key}


def entry(item_id):
    name = f"item.bs3d_gear.{item_id}"
    return {"type": "minecraft:item", "item": {"id": f"bs3d_gear:{item_id}"},
            "description": {"contents": {**text(name), "extra": [{"text": "\n"}, text(f"{name}.description")]}}}


def page(title, sets):
    """sets：件 → 套名，按清单顺序；同一套的归到一起。"""
    groups = {}
    for item_id, name in sets.items():
        groups.setdefault(name, []).append(item_id)
    body = []
    for name, ids in groups.items():
        if name not in SETS:
            raise SystemExit(f"图鉴不认识这一套「{name}」，在 make_guides.py 的 SETS 和 guide_lang.json 里补上")
        body.append({"type": "minecraft:plain_message", "contents": text(f"guide.bs3d_gear.set.{SETS[name]}")})
        body += [entry(item_id) for item_id in ids]
    return import_bong_wear.json_text({"type": "minecraft:notice", "title": text(title), "body": body})


def build_outputs():
    outfits = {item_id: item["set"] for item_id, item in make_outfits.load_items().items()}
    items, _, _ = make_attire.load()
    attire = {item_id: item["set"] for item_id, (item, folder) in items.items()
              if make_attire.in_tab(item, folder, item_id)}
    return {DIALOGS / "outfit_guide.json": page("guide.bs3d_gear.outfit.title", outfits),
            DIALOGS / "attire_guide.json": page("guide.bs3d_gear.attire.title", attire)}, len(outfits), len(attire)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    outputs, outfits, attire = build_outputs()
    for path, value in outputs.items():
        if not args.check:
            path.write_text(value, encoding="utf-8")
        elif not path.exists() or path.read_text(encoding="utf-8") != value:
            raise SystemExit(f"生成资源漂移：{path.relative_to(ROOT)}")
    print(f"图鉴：江湖行头 {outfits} 件，人物行头 {attire} 件")


if __name__ == "__main__":
    main()
