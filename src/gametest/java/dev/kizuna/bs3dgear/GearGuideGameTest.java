package dev.kizuna.bs3dgear;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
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

/** 护具图鉴：从真服务器加载的对话框里取，成套护具一件不漏、不重，文字键都在语言文件里。 */
public final class GearGuideGameTest {
    @GameTest
    public void armorGuideListsEverySetPieceOnce(GameTestHelper context) {
        var guide = context.getLevel().registryAccess().lookupOrThrow(Registries.DIALOG)
                .getOrThrow(ResourceKey.create(Registries.DIALOG, Identifier.parse("bs3d_gear:armor_guide")));
        context.assertTrue(guide.is(DialogTags.PAUSE_SCREEN_ADDITIONS), "护具图鉴没进暂停菜单");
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
        for (var piece : GearSets.PIECES) {
            context.assertTrue(listed.contains(piece.id()), "图鉴漏了 " + piece.id());
        }
        context.succeed();
    }

    private static String key(Component text) {
        return text.getContents() instanceof TranslatableContents words ? words.getKey() : "";
    }

    private static void assertTranslated(GameTestHelper context, Component text) {
        context.assertTrue(Language.getInstance().has(key(text)), "语言文件缺 " + key(text));
    }
}
