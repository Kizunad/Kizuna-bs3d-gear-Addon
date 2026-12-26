package dev.kizuna.bs3dgear;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.item.WearableLayers;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.tags.DialogTags;

/** 三页图鉴：从真服务器加载的对话框里取，该列的一件不漏、不重、不多，文字键都在语言文件里。 */
public final class GearGuideGameTest {
    private static final Pattern SLOTS = Pattern.compile("(?:^|[；，。])(?:只|一件)?占([^；，。]+)位");

    @GameTest
    public void armorGuideListsEverySetPieceOnce(GameTestHelper context) {
        assertLists(context, "armor_guide", GearSets.PIECES.stream().map(GearSets.Piece::id).toList());
        context.succeed();
    }

    @GameTest
    public void outfitGuideListsEveryPieceOnce(GameTestHelper context) {
        assertLists(context, "outfit_guide", GearOutfits.PIECES.stream().map(GearOutfits.Piece::id).toList());
        context.succeed();
    }

    /** 没图标的件和手里拿的道具不进创造标签页，也不该出现在图鉴里。 */
    @GameTest
    public void attireGuideListsEveryTabPieceOnce(GameTestHelper context) {
        assertLists(context, "attire_guide", GearAttire.PIECES.stream().filter(GearAttire.Piece::inTab)
                .map(GearAttire.Piece::id).toList());
        context.succeed();
    }

    /** 说明里「占某某位」的叫法和 BS3D 穿戴界面用的层名一字不差，占几层写几层。 */
    @GameTest
    public void descriptionsNameSlotsLikeTheEquipmentScreen(GameTestHelper context) throws IOException {
        JsonObject words;
        try (var file = GearGuideGameTest.class.getResourceAsStream("/assets/bs3d_gear/lang/zh_cn.json")) {
            words = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        }
        int checked = 0;
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            var type = WearableItems.definition(item.getDefaultInstance());
            String key = "item.bs3d_gear." + id.getPath() + ".description";
            if (!id.getNamespace().equals("bs3d_gear") || type == null || !words.has(key)) {
                continue;
            }
            var said = SLOTS.matcher(words.get(key).getAsString());
            if (!said.find()) {
                continue;
            }
            Set<String> named = Set.of(said.group(1).split("[、和]"));
            Set<String> worn = type.slots().stream().map(slot -> WearableLayers.label(slot.getLayer()))
                    .collect(Collectors.toSet());
            context.assertTrue(named.equals(worn), id + " 的说明写占 " + named + "，实际占 " + worn);
            checked++;
        }
        context.assertTrue(checked > 100, "只查到 " + checked + " 件写了部位");
        context.succeed();
    }

    private static void assertLists(GameTestHelper context, String page, List<String> pieces) {
        var guide = context.getLevel().registryAccess().lookupOrThrow(Registries.DIALOG)
                .getOrThrow(ResourceKey.create(Registries.DIALOG, Identifier.fromNamespaceAndPath("bs3d_gear", page)));
        context.assertTrue(guide.is(DialogTags.PAUSE_SCREEN_ADDITIONS), page + " 没进暂停菜单");
        var common = guide.value().common();
        assertTranslated(context, common.title());
        List<String> listed = new ArrayList<>();
        for (var body : common.body()) {
            if (body instanceof PlainMessage heading) {
                assertTranslated(context, heading.contents());
            } else if (body instanceof ItemBody entry) {
                var id = BuiltInRegistries.ITEM.getKey(entry.item().create().getItem());
                listed.add(id.getPath());
                var text = entry.description().orElseThrow().contents();
                context.assertTrue(key(text).equals("item.bs3d_gear." + id.getPath()), id + " 配了别件的名字");
                assertTranslated(context, text);
                context.assertTrue(key(text.getSiblings().getLast()).equals(key(text) + ".description"),
                        id + " 配了别件的说明");
                assertTranslated(context, text.getSiblings().getLast());
            }
        }
        context.assertTrue(new HashSet<>(listed).size() == listed.size(), "图鉴里有重复：" + listed);
        context.assertTrue(new HashSet<>(listed).equals(new HashSet<>(pieces)), page + " 和清单对不上：" + listed);
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents words ? words.getKey() : "";
    }

    private static void assertTranslated(GameTestHelper context, Component text) {
        context.assertTrue(Language.getInstance().has(key(text)), "语言文件缺 " + key(text));
    }
}
