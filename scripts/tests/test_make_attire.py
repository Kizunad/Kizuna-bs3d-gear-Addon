import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import make_attire as attire  # noqa: E402
import make_outfits as outfits  # noqa: E402

PART_OF_LAYER = {"head": "head", "eyes": "head", "face": "head", "neck": "body", "cape": "body", "cloth_body": "body",
                 "left_shoulder": "arms", "right_shoulder": "arms", "left_wrist": "arms", "right_wrist": "arms",
                 "left_leg": "legs", "right_leg": "legs", "cloth_legs": "legs", "left_foot": "feet",
                 "right_foot": "feet"}
PIECE_CAP = {"head": 1, "body": 3, "arms": 2, "legs": 2, "feet": 1}


class AttireStatsTest(unittest.TestCase):
    def test_armor_sits_on_one_body_part_within_the_piece_range(self):
        # 零件跨两个部位还带护甲，游戏启动会整份拒绝；这里先拦下。
        items = {key: value[0] for key, value in attire.load()[0].items()} | outfits.load_items()
        for item_id, item in items.items():
            layers = {slot["layer"] for slot in item["slots"]}
            if not item["armor"] or any(layer.startswith("armor_") for layer in layers):
                continue
            ((part, amount),) = item["armor"].items()
            self.assertEqual({part}, {PART_OF_LAYER.get(layer, layer) for layer in layers}, item_id)
            self.assertLessEqual(amount, PIECE_CAP[part], item_id)

    def test_decoration_with_durability_is_refused(self):
        items = attire.load()[0]
        item, folder = items["huai_ling"]
        lang = attire.read(folder / "lang.json")
        self.assertEqual([], attire.problems_of("huai_ling", item, folder, lang))
        broken = item | {"max_damage": 55, "repair": "minecraft:string"}
        self.assertTrue(attire.problems_of("huai_ling", broken, folder, lang))


if __name__ == "__main__":
    unittest.main()
