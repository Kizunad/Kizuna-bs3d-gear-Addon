package dev.kizuna.bs3dgear;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.server.PlayerStorage;
import dev.kizuna.bs3dgear.server.armor.ArmorLimits;
import dev.kizuna.bs3dgear.server.armor.ArmorPart;
import dev.kizuna.bs3dgear.server.armor.GearArmor;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** 八套成套护具：整套同穿、混搭、披肩和别的披风互斥、按料分档、修补材料和附魔。 */
public final class GearSetsGameTest {
    private static final double EPSILON = 1.0E-9;
    private static final double ARM_SHARE = 2.0 / 3;
    private static final String MANTLE = "shou_pi_pi_jian";

    @GameTest
    public void everySuitIsWornWholeWithVanillaBoots(GameTestHelper context) {
        // 八套都不占脚位：一套全穿上，还能套原版靴子；读数等于各件相加。
        for (var suit : GearSets.Suit.values()) {
            try (var fixture = new GearTestPlayer(context)) {
                var player = fixture.player;
                double expected = 0;
                int count = 0;
                for (var piece : GearSets.PIECES) {
                    if (piece.suit() == suit) {
                        GearArmorGameTest.wear(player, GearArmorGameTest.id(piece.id()));
                        expected += piece.armor();
                        count++;
                    }
                }
                worn(context, player, count);
                armor(context, player, expected, suit.name());
                player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                context.assertTrue(player.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS),
                        suit + " 穿全了套不上原版靴子");
            }
        }
        context.succeed();
    }

    @GameTest
    public void piecesOfDifferentSuitsMixButOneLayerHoldsOnePiece(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, GearArmorGameTest.id("suo_zi_dou_mou"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id("mian_jia_shen"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id("tie_bi_jia"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id("zha_jia_qun"));
            var parts = GearArmor.parts(player);
            reading(context, parts, ArmorPart.HEAD, 2.25);
            reading(context, parts, ArmorPart.BODY, 5.25);
            reading(context, parts, ArmorPart.ARMS, 4);
            reading(context, parts, ArmorPart.LEGS, 5.5);
            for (String same : new String[] {"pi_jia_kui", "zha_jia_shen", "pi_jia_bi", "biao_bang_tui"}) {
                rejected(context, player, same);
            }
            worn(context, player, 4);
        }
        context.succeed();
    }

    @GameTest
    public void wolfMantleGoesOverBodyArmorButNotWithAnotherCloak(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, GearArmorGameTest.id("zha_jia_shen"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id(MANTLE));
            // 披肩是身上的零件，加在身甲上，没到身的零件上限。
            var body = GearArmor.parts(player).get(ArmorPart.BODY);
            context.assertTrue(Math.abs(body.layerArmor() - 7) < EPSILON
                    && Math.abs(body.pieceArmorCapped() - 0.5) < EPSILON, "披肩没按零件加在身上：" + body);
            rejected(context, player, "cu_ma_dou_peng");
            rejected(context, player, "war_cloak");
        }
        try (var fixture = new GearTestPlayer(context)) {
            GearArmorGameTest.wear(fixture.player, GearArmorGameTest.id("war_cloak"));
            rejected(context, fixture.player, MANTLE);
        }
        context.succeed();
    }

    @GameTest
    public void heavierMaterialsGuardBetterOnEveryPart(GameTestHelper context) {
        // 山贼 < 皮 < 棉甲 < 锁子 < 札甲 < 山文甲，逐部位比护甲和耐久。读数取自真实物品。
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            var previousArmor = new EnumMap<ArmorPart, Double>(ArmorPart.class);
            var previousDurability = new EnumMap<ArmorPart, Integer>(ArmorPart.class);
            for (var piece : GearSets.PIECES) {
                var stack = WearableItems.create(GearArmorGameTest.id(piece.id()));
                context.assertTrue(stack.getMaxDamage() == piece.durability() && stack.isDamageableItem(),
                        piece.id() + " 的耐久不符：" + stack.getMaxDamage());
                if (piece.suit() == GearSets.Suit.ESCORT || piece.suit() == GearSets.Suit.RATTAN
                        || piece.id().equals(MANTLE)) {
                    continue;
                }
                GearArmorGameTest.wear(player, stack);
                var entry = GearArmor.parts(player).entrySet().iterator().next();
                double armor = entry.getValue().armor();
                Double weaker = previousArmor.put(entry.getKey(), armor);
                Integer frailer = previousDurability.put(entry.getKey(), piece.durability());
                context.assertTrue(weaker == null || weaker < armor, piece.id() + " 的护甲没比轻一档的高");
                context.assertTrue(frailer == null || frailer < piece.durability(), piece.id() + " 没比轻一档的耐用");
                undress(player);
            }
        }
        for (String[] pair : new String[][] {{"shan_zei_kui", "pi_jia_kui"}, {"tie_pian_hu_xin", "pi_jia_shen"},
                {"shan_zei_chan_shou", "pi_jia_bi"},
                {"teng_kui", "pi_jia_kui"}, {"teng_shen", "pi_jia_shen"}, {"teng_bi", "pi_jia_bi"}, {"teng_tui", "pi_jia_tui"}}) {
            context.assertTrue(GearSets.piece(pair[0]).grams() < GearSets.piece(pair[1]).grams(),
                    pair[0] + " 应比 " + pair[1] + " 轻");
        }
        context.succeed();
    }

    @GameTest
    public void everyPieceStaysBetweenLeatherAndNetherite(GameTestHelper context) {
        // 每件不低于同部位的原版皮甲、不高于下界合金；原版没有臂甲，臂按胸甲的三分之二折。披肩是零件，只查上限。
        for (var piece : GearSets.PIECES) {
            var stack = WearableItems.create(GearArmorGameTest.id(piece.id()));
            var part = ArmorPart.coverage(WearableItems.definition(stack)).parts().iterator().next();
            Item leather = switch (part) {
                case HEAD -> Items.LEATHER_HELMET;
                case BODY, ARMS -> Items.LEATHER_CHESTPLATE;
                case LEGS -> Items.LEATHER_LEGGINGS;
                case FEET -> Items.LEATHER_BOOTS;
            };
            Item netherite = switch (part) {
                case HEAD -> Items.NETHERITE_HELMET;
                case BODY, ARMS -> Items.NETHERITE_CHESTPLATE;
                case LEGS -> Items.NETHERITE_LEGGINGS;
                case FEET -> Items.NETHERITE_BOOTS;
            };
            double scale = part == ArmorPart.ARMS ? ARM_SHARE : 1;
            double low = vanilla(leather, Attributes.ARMOR, part) * scale;
            double high = vanilla(netherite, Attributes.ARMOR, part) * scale;
            context.assertTrue(piece.armor() + EPSILON >= low || piece.id().equals(MANTLE),
                    piece.id() + " 不如同部位的皮甲：" + piece.armor() + " < " + low);
            context.assertTrue(piece.armor() < high, piece.id() + " 不低于下界合金：" + piece.armor() + " ≥ " + high);
            context.assertTrue(piece.toughness() <= ArmorLimits.DEFAULTS.partToughness(),
                    piece.id() + " 的韧性超过钻石：" + piece.toughness());
        }
        context.succeed();
    }

    private static double vanilla(Item item, Holder<Attribute> attribute, ArmorPart part) {
        var modifiers = new ItemStack(item).getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,
                ItemAttributeModifiers.EMPTY);
        return modifiers.compute(attribute, 0, part.slot());
    }

    @GameTest
    public void repairMaterialAndEnchantmentsFollowThePart(GameTestHelper context) {
        repairs(context, "zha_jia_shen", Items.IRON_INGOT);
        repairs(context, "pi_jia_shen", Items.LEATHER);
        repairs(context, "biao_hao_kan", BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("white_wool")));
        repairs(context, MANTLE, Items.LEATHER);
        var enchantments = context.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var respiration = enchantments.getOrThrow(Enchantments.RESPIRATION).value();
        var protection = enchantments.getOrThrow(Enchantments.PROTECTION).value();
        var unbreaking = enchantments.getOrThrow(Enchantments.UNBREAKING).value();
        var featherFalling = enchantments.getOrThrow(Enchantments.FEATHER_FALLING).value();
        for (var piece : GearSets.PIECES) {
            var stack = WearableItems.create(GearArmorGameTest.id(piece.id()));
            boolean head = ArmorPart.coverage(WearableItems.definition(stack)).parts().equals(Set.of(ArmorPart.HEAD));
            boolean mantle = piece.id().equals(MANTLE);
            supports(context, respiration, stack, head, piece.id() + " 水下呼吸");
            supports(context, protection, stack, !mantle, piece.id() + " 保护");
            supports(context, unbreaking, stack, true, piece.id() + " 耐久");
            supports(context, featherFalling, stack, false, piece.id() + " 摔落保护");
            // 原版标签只许进 enchantable/*，免得被按标签发货的系统当寻常货抽出去。
            var foreign = stack.getItem().builtInRegistryHolder().tags().map(TagKey::location)
                    .filter(tag -> tag.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
                            && !tag.getPath().startsWith("enchantable/"))
                    .collect(Collectors.toSet());
            context.assertTrue(foreign.isEmpty(), piece.id() + " 进了别的原版标签：" + foreign);
        }
        context.succeed();
    }

    private static void repairs(GameTestHelper context, String id, Item material) {
        var stack = WearableItems.create(GearArmorGameTest.id(id));
        context.assertTrue(stack.isValidRepairItem(new ItemStack(material)), id + " 不能用 " + material + " 修补");
        context.assertTrue(!stack.isValidRepairItem(new ItemStack(Items.STICK)), id + " 不该能用木棍修补");
    }

    private static void supports(GameTestHelper context, Enchantment enchantment, ItemStack stack, boolean expected,
                                 String message) {
        context.assertTrue(enchantment.isSupportedItem(stack) == expected, message + " 应为 " + expected);
    }

    private static void rejected(GameTestHelper context, ServerPlayer player, String id) {
        var before = ((PlayerStorage) player).bs3d$getInventory().getWornWearablesList();
        try {
            GearArmorGameTest.wear(player, GearArmorGameTest.id(id));
        } catch (IllegalArgumentException expected) {
            context.assertTrue(before.equals(((PlayerStorage) player).bs3d$getInventory().getWornWearablesList()),
                    "拒绝 " + id + " 时改动了身上的穿戴");
            return;
        }
        throw context.assertionException(id + " 和同一层的穿戴叠穿了");
    }

    private static void undress(ServerPlayer player) {
        var storage = (PlayerStorage) player;
        var previous = storage.bs3d$getInventory();
        storage.bs3d$setInventory(previous.toBuilder().setRevision(previous.getRevision() + 1)
                .clearWornWearables().build());
    }

    private static void worn(GameTestHelper context, ServerPlayer player, int expected) {
        int actual = ((PlayerStorage) player).bs3d$getInventory().getWornWearablesCount();
        context.assertTrue(actual == expected, "身上件数不符：" + actual + "，预期 " + expected);
    }

    private static void reading(GameTestHelper context, Map<ArmorPart, GearArmor.PartArmor> parts, ArmorPart part,
                                double expected) {
        context.assertTrue(Math.abs(parts.get(part).armor() - expected) < EPSILON,
                part + " 读数不符：" + parts.get(part).armor() + "，预期 " + expected);
    }

    private static void armor(GameTestHelper context, ServerPlayer player, double expected, String suit) {
        double actual = GearArmor.parts(player).values().stream().mapToDouble(GearArmor.PartArmor::armor).sum();
        context.assertTrue(Math.abs(actual - expected) < EPSILON, suit + " 整套护甲 " + actual + "，预期 " + expected);
    }
}
