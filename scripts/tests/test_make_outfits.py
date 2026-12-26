import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import make_outfits as outfits  # noqa: E402


class OutfitTest(unittest.TestCase):
    def test_every_item_has_its_own_icon_and_words(self):
        icons = {}
        lang = json.loads(outfits.LANG.read_text(encoding="utf-8"))
        for item_id in outfits.load_items():
            icon = (outfits.RESOURCE / f"assets/bs3d_gear/textures/item/{item_id}_icon.png").read_bytes()
            self.assertNotIn(icon, icons, (item_id, icons.get(icon)))
            icons[icon] = item_id
        for locale in ("zh_cn", "en_us"):
            self.assertEqual(len(set(lang[locale].values())), 2 * len(icons), locale)

    def test_names_do_not_repeat_other_gear(self):
        mine = json.loads(outfits.LANG.read_text(encoding="utf-8"))["zh_cn"]
        everything = json.loads((outfits.RESOURCE / "assets/bs3d_gear/lang/zh_cn.json").read_text(encoding="utf-8"))
        others = {value for key, value in everything.items() if key not in mine}
        self.assertFalse(others & set(mine.values()))


if __name__ == "__main__":
    unittest.main()
