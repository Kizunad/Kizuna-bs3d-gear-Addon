package dev.kizuna.bs3dgear;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kizuna.backpack3d.item.ContainerItems;
import dev.kizuna.backpack3d.item.ItemMetadata;
import dev.kizuna.backpack3d.item.WearableItems;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;

/** 同时验证专用服务端登记和世界数据加载后的真实物品组件。 */
public final class GearRegistrationGameTest {
    private static final int GEAR_COUNT = 20 + GearSets.PIECES.size() + GearOutfits.PIECES.size()
            + GearAttire.PIECES.size();

    @GameTest
    public void everyWearableIsARealNonContainerItem(GameTestHelper context) {
        int count = 0;
        for (var type : WearableItems.types().values()) {
            if (!type.id().getNamespace().equals("bs3d_gear")) {
                continue;
            }
            var stack = WearableItems.create(type.id());
            context.assertTrue(WearableItems.definition(stack) == type, "物品类型丢失：" + type.id());
            context.assertTrue(ContainerItems.definition(stack) == null, "穿搭不能具有容器容量");
            count++;
        }
        context.assertTrue(count == GEAR_COUNT, "穿搭清单数量不符：" + count);
        context.succeed();
    }

    @GameTest
    public void everyWearableHasADescriptionLine(GameTestHelper context) {
        // 物品提示里的描述由 BS3D 按登记的语言键显示；每件都要有键，语言文件里要有字。
        for (var type : WearableItems.types().values()) {
            if (!type.id().getNamespace().equals("bs3d_gear")) {
                continue;
            }
            String key = ItemMetadata.of(WearableItems.create(type.id())).descriptionTranslationKey();
            String expected = "item.bs3d_gear." + type.id().getPath() + ".description";
            context.assertTrue(key.equals(expected), type.id() + " 的描述键不对：" + key);
            context.assertTrue(Language.getInstance().has(key), "语言文件缺 " + key);
        }
        context.succeed();
    }

    @GameTest
    public void everyWearableIsDrawnAsItsOwnFlatIcon(GameTestHelper context) throws IOException {
        // 照原版盔甲：只有穿在身上是 3D 模型，背包、手持、掉地上、展示框都画 2D 图标；每件一张自己的图，不许借图。
        var mod = FabricLoader.getInstance().getModContainer("bs3d_gear").orElseThrow();
        Map<String, String> owners = new HashMap<>();
        int pending = 0;
        for (var type : WearableItems.types().values()) {
            if (!type.id().getNamespace().equals("bs3d_gear")) {
                continue;
            }
            String id = type.id().getPath();
            if (GearAttire.contains(id) && mod.findPath("assets/bs3d_gear/items/" + id + ".json").isEmpty()) {
                // 图标还没画的行头只能用指令拿，不许进创造标签页。
                context.assertTrue(!GearAttire.piece(id).inTab(), id + " 没有图标却进了创造标签页");
                pending++;
                continue;
            }
            String icon = "bs3d_gear:item/" + id + "_icon";
            var item = json(mod.findPath("assets/bs3d_gear/items/" + id + ".json"), id + " 缺物品定义");
            var model = item.getAsJsonObject("model");
            context.assertTrue(model.get("type").getAsString().equals("minecraft:model")
                    && model.get("model").getAsString().equals(icon), id + " 的物品定义没指向 " + icon);
            var flat = json(mod.findPath("assets/bs3d_gear/models/item/" + id + "_icon.json"), id + " 缺 _icon 模型");
            context.assertTrue(flat.get("parent").getAsString().equals("minecraft:item/generated"),
                    id + "_icon 要用 item/generated");
            context.assertTrue(flat.getAsJsonObject("textures").get("layer0").getAsString().equals(icon),
                    id + "_icon 的 layer0 不是自己的图标");
            var png = mod.findPath("assets/bs3d_gear/textures/item/" + id + "_icon.png");
            context.assertTrue(png.isPresent(), id + " 缺图标贴图");
            byte[] bytes = Files.readAllBytes(png.get());
            var image = ImageIO.read(new ByteArrayInputStream(bytes));
            context.assertTrue(image != null && image.getWidth() == image.getHeight() && image.getWidth() >= 16,
                    id + " 的图标不是方形像素图");
            String previous = owners.put(sha256(bytes), id);
            context.assertTrue(previous == null, id + " 和 " + previous + " 的图标是同一张");
        }
        context.assertTrue(owners.size() + pending == GEAR_COUNT, "图标数量不符：" + owners.size());
        context.succeed();
    }

    private static JsonObject json(Optional<Path> path, String missing) throws IOException {
        if (path.isEmpty()) {
            throw new IllegalStateException(missing);
        }
        return JsonParser.parseString(Files.readString(path.get())).getAsJsonObject();
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
