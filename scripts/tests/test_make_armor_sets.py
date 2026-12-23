import json
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import make_armor_sets as sets  # noqa: E402

FACE_AXES = {"right": (2, 1), "left": (2, 1), "front": (0, 1), "back": (0, 1), "top": (0, 2), "bottom": (0, 2)}


def design(item_id):
    return json.loads((sets.SOURCE / item_id / "design.json").read_text(encoding="utf-8"))


class ArmorSetTest(unittest.TestCase):
    def test_faces_stay_inside_the_texture_at_one_texel_per_pixel(self):
        # 一格贴图对一像素：每面贴图矩形和这面的长宽相差不到一格，且不越出贴图。
        for item_id in sets.ITEMS:
            source = design(item_id)
            width, height = source["texture"]
            for cube in source["cubes"]:
                size = [b - a for a, b in zip(cube["from"], cube["to"])]
                self.assertTrue(all(side > 0 for side in size), (item_id, cube["name"]))
                for face, (x, y, w, h) in cube["faces"].items():
                    self.assertTrue(0 <= x and x + w <= width and 0 <= y and y + h <= height, (item_id, cube["name"]))
                    for texels, axis in zip((w, h), FACE_AXES[face]):
                        self.assertLess(abs(texels - max(1, size[axis])), 1, (item_id, cube["name"], face))

    def test_every_segment_has_cubes_and_sits_near_its_bone(self):
        for item_id in sets.ITEMS:
            source = design(item_id)
            for segment in source["segments"]:
                cubes = [c for c in source["cubes"] if c["segment"] == segment["segment"]]
                self.assertTrue(cubes, (item_id, segment))
                side = {"l_": 1, "r_": -1}.get(segment["bone"][:2], 0)
                for cube in cubes:
                    middle = (cube["from"][0] + cube["to"][0]) / 2
                    self.assertGreaterEqual(middle * side, 0, (item_id, cube["name"], "左右绑反"))

    def test_brigandine_elbow_guard_is_behind_the_arm(self):
        # 臂骨和别的骨一样 −z 朝前（PA 骨架脚趾在脚的 −z 侧），护肘要在 +z 一侧。
        elbows = [c for c in design("mian_jia_bi")["cubes"] if c["name"].startswith("elbow")]
        self.assertTrue(elbows)
        for cube in elbows:
            self.assertGreater(cube["from"][2], 0)


if __name__ == "__main__":
    unittest.main()
