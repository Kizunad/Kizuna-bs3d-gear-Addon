package dev.kizuna.bs3dgear;

import com.google.gson.JsonParser;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.server.PlayerStorage;
import dev.kizuna.bs3dgear.server.armor.ArmorLimits;
import dev.kizuna.bs3dgear.server.armor.ArmorPart;
import dev.kizuna.bs3dgear.server.armor.GearArmor;
import dev.kizuna.bs3dgear.server.armor.GearComponents;
import dev.kizuna.bs3dgear.server.armor.WornGear;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;

/** 物品组件登记的防御：零件封顶、全身封顶、保护类附魔、荆棘、挨打掉耐久与碎裂、重连复活重算。 */
public final class GearArmorDataGameTest {
    private static final Identifier LINER = GearArmorGameTest.id("feng_tie_ma_bu_chen");
    private static final double LINER_ARMOR = 4;
    private static final int LINER_DURABILITY = 200;
    private static final double NECK_ARMOR = 1.5;
    private static final double WAR_LEGS_ARMOR = 5;
    private static final double WAR_FEET_ARMOR = 2;
    private static final double WRIST_ARMOR = 1.5;
    private static final double SHOULDER_ARMOR = 1.5;
    private static final Identifier ARM_GUARD = GearArmorGameTest.id("tie_bi_jia");
    private static final double ARM_GUARD_ARMOR = 4;
    private static final double WAR_CHEST_ARMOR = 6;
    private static final double WRIST_TOUGHNESS = 0.75;
    private static final double PIECE_CAP_HEAD = 1;
    private static final double PIECE_TOUGHNESS_CAP = 1;
    private static final double TOTAL_ARMOR_CAP = 24;
    private static final double CAPPED_HEAVY_SUIT = 3 + 8 + 6 + 3;
    private static final double TOTAL_TOUGHNESS_CAP = 8;
    private static final double HEAVY_KNOCKBACK = 0.4;
    private static final double HEAVY_BODY_ARMOR = 10;
    private static final int MAX_PROTECTION = 4;
    private static final float FEATHER_FALLING_PER_LEVEL = 3;
    private static final int FEATHER_FALLING = 4;
    // 荆棘每级 15% 触发，十级必定触发，触发时磨损被附魔物品 2 点。
    private static final int SURE_THORNS = 10;
    private static final int THORNS_ITEM_DAMAGE = 2;
    private static final float HIT = 8;
    private static final int HIT_DURABILITY = 2;
    private static final double EPSILON = 1.0E-9;

    @GameTest
    public void piecesCapPerPartAndToughnessCapsAcrossBody(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, LINER);
            value(context, player, Attributes.ARMOR, LINER_ARMOR);
            for (String piece : new String[] {"wrist_guard", "neck_guard", "eye_guard", "face_guard"}) {
                GearArmorGameTest.wear(player, testId(piece));
            }
            // 护腕归臂、护颈归身，各 1.5 都没到部位上限；头上 0.5 + 0.75 封顶 1；零件韧性 0.75 + 0.5 全身封顶 1。
            value(context, player, Attributes.ARMOR, LINER_ARMOR + WRIST_ARMOR + NECK_ARMOR + PIECE_CAP_HEAD);
            value(context, player, Attributes.ARMOR_TOUGHNESS, PIECE_TOUGHNESS_CAP);
            value(context, player, Attributes.KNOCKBACK_RESISTANCE, 0);
            undress(player);
            value(context, player, Attributes.ARMOR, 0);
            value(context, player, Attributes.ARMOR_TOUGHNESS, 0);
        }
        context.succeed();
    }

    @GameTest
    public void partReadingsSplitWholeSuitsAndKeepArmsApart(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, GearArmorGameTest.id("war_legs"));
            GearArmorGameTest.wear(player, LINER);
            GearArmorGameTest.wear(player, testId("wrist_guard"));
            var parts = GearArmor.parts(player);
            // 战裙与战靴一件占腿、脚：腿 5、脚 2，共用一条耐久；衬甲只在身；护腕只在臂，是零件。
            reading(context, parts.get(ArmorPart.LEGS).layerArmor(), WAR_LEGS_ARMOR, "腿");
            reading(context, parts.get(ArmorPart.FEET).layerArmor(), WAR_FEET_ARMOR, "脚");
            reading(context, parts.get(ArmorPart.BODY).armor(), LINER_ARMOR, "身");
            reading(context, parts.get(ArmorPart.ARMS).layerArmor(), 0, "臂甲层");
            reading(context, parts.get(ArmorPart.ARMS).pieceArmorCapped(), WRIST_ARMOR, "臂零件");
            reading(context, parts.get(ArmorPart.ARMS).toughness(), WRIST_TOUGHNESS, "臂韧性");
            context.assertTrue(!parts.containsKey(ArmorPart.HEAD), "没戴头的部位不应有读数");
            reading(context, parts.get(ArmorPart.LEGS).durability().orElseThrow(), 1, "腿耐久");
            reading(context, parts.get(ArmorPart.FEET).durability().orElseThrow(), 1, "脚耐久");
        }
        context.succeed();
    }

    @GameTest
    public void armGuardSitsOnItsOwnLayerBesideBodyArmorAndArmsReadBySpan(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, GearArmorGameTest.id("war_chest"));
            GearArmorGameTest.wear(player, ARM_GUARD);
            GearArmorGameTest.wear(player, testId("wrist_guard"));
            GearArmorGameTest.wear(player, testId("shoulder_guard"));
            var parts = GearArmor.parts(player);
            // 臂甲占自己的甲层，和战甲同穿；臂的零件合计 1.5 + 1.5 按臂的上限 2 封顶。
            reading(context, parts.get(ArmorPart.BODY).layerArmor(), WAR_CHEST_ARMOR, "身甲层");
            reading(context, parts.get(ArmorPart.ARMS).layerArmor(), ARM_GUARD_ARMOR, "臂甲层");
            double armPieceCap = ArmorLimits.DEFAULTS.pieceArmor(ArmorPart.ARMS);
            reading(context, parts.get(ArmorPart.ARMS).pieceArmorCapped(), armPieceCap, "臂零件");
            // 臂甲 4 加零件 2 超过臂的总上限，读数停在上限。
            double armCap = ArmorLimits.DEFAULTS.partArmor(ArmorPart.ARMS);
            reading(context, parts.get(ArmorPart.ARMS).armor(), armCap, "臂合计");
            value(context, player, Attributes.ARMOR, WAR_CHEST_ARMOR + armCap);
            // 挨打按段：上臂只算肩零件，前臂和手只算腕零件，两段都带臂甲。
            var upper = GearArmor.span(player, GearArmor.Span.UPPER_ARM).orElseThrow();
            var lower = GearArmor.span(player, GearArmor.Span.LOWER_ARM).orElseThrow();
            reading(context, upper.armor(), Math.min(armCap, ARM_GUARD_ARMOR + SHOULDER_ARMOR), "上臂");
            reading(context, lower.armor(), Math.min(armCap, ARM_GUARD_ARMOR + WRIST_ARMOR), "前臂和手");
            context.assertTrue(GearArmor.span(player, GearArmor.Span.NECK).isEmpty(), "没戴颈零件时颈段应为空");
        }
        context.succeed();
    }

    @GameTest
    public void fullArmorStopsAtThePartLimit(GameTestHelper context) {
        // 界面按这个画满格：测试重甲的身甲层 10 加零件超过总上限，满格就是总上限；臂至少够铁臂甲。
        reading(context, GearArmor.fullArmor(ArmorPart.BODY), ArmorLimits.DEFAULTS.partArmor(ArmorPart.BODY), "身满格");
        double arms = GearArmor.fullArmor(ArmorPart.ARMS);
        context.assertTrue(arms >= ARM_GUARD_ARMOR && arms <= ArmorLimits.DEFAULTS.partArmor(ArmorPart.ARMS),
                "臂满格应在铁臂甲和总上限之间：" + arms);
        context.succeed();
    }

    @GameTest
    public void clothesGoUnderArmorAndStopAtThePartLimit(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            var limits = ArmorLimits.DEFAULTS;
            // 单穿衣裳：上衣 4、裤子 3，各自停在零件上限（皮甲那一档）。
            GearArmorGameTest.wear(player, testId("cloth_shirt"));
            GearArmorGameTest.wear(player, testId("cloth_trousers"));
            value(context, player, Attributes.ARMOR,
                    limits.pieceArmor(ArmorPart.BODY) + limits.pieceArmor(ArmorPart.LEGS));
            // 外面还能套札甲和裙甲：甲层照读，合计停在下界合金那一档。
            GearArmorGameTest.wear(player, GearArmorGameTest.id("zha_jia_shen"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id("zha_jia_qun"));
            var parts = GearArmor.parts(player);
            var body = parts.get(ArmorPart.BODY);
            reading(context, body.layerArmor(), GearSets.piece("zha_jia_shen").armor(), "身甲层");
            reading(context, body.pieceArmorCapped(), limits.pieceArmor(ArmorPart.BODY), "身零件");
            reading(context, body.armor(), limits.partArmor(ArmorPart.BODY), "身合计");
            reading(context, parts.get(ArmorPart.LEGS).armor(), limits.partArmor(ArmorPart.LEGS), "腿合计");
            value(context, player, Attributes.ARMOR,
                    limits.partArmor(ArmorPart.BODY) + limits.partArmor(ArmorPart.LEGS));
        }
        context.succeed();
    }

    @GameTest
    public void wholeBodyArmorAndToughnessStopAtConfiguredLimits(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, testId("heavy_suit"));
            // 四处各自先停在部位上限（3 + 8 + 6 + 3），韧性每处停在 2。
            value(context, player, Attributes.ARMOR, CAPPED_HEAVY_SUIT);
            GearArmor.parts(player).forEach((part, reading) ->
                    reading(context, reading.toughness(), ArmorLimits.DEFAULTS.partToughness(), part + " 韧性"));
            GearArmorGameTest.wear(player, ARM_GUARD);
            GearArmorGameTest.wear(player, testId("wrist_guard"));
            value(context, player, Attributes.ARMOR, TOTAL_ARMOR_CAP);
            value(context, player, Attributes.ARMOR_TOUGHNESS, TOTAL_TOUGHNESS_CAP);
            value(context, player, Attributes.KNOCKBACK_RESISTANCE, HEAVY_KNOCKBACK);
            undress(player);
            value(context, player, Attributes.KNOCKBACK_RESISTANCE, 0);
        }
        context.succeed();
    }

    @GameTest
    public void protectionEnchantmentsCountWornGearOnMatchingParts(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            var level = context.getLevel();
            var liner = WearableItems.create(LINER);
            liner.enchant(enchantment(context, Enchantments.PROTECTION), MAX_PROTECTION);
            // 摔落保护和原版一样只能附在脚甲上（附魔台、铁砧按 enchantable/foot_armor 标签挑物品）；
            // 附上以后槽组是 armor，穿在哪个部位都算。测试脚件不在标签里，直接附魔，等同命令附魔。
            var featherFalling = enchantment(context, Enchantments.FEATHER_FALLING);
            context.assertTrue(!featherFalling.value().isSupportedItem(liner), "身甲不应能附摔落保护");
            context.assertTrue(featherFalling.value().isSupportedItem(WearableItems.create(
                    GearArmorGameTest.id("war_legs"))), "带靴的战裙应能附摔落保护");
            var boots = WearableItems.create(testId("foot_guard"));
            boots.enchant(featherFalling, FEATHER_FALLING);
            var generic = player.damageSources().generic();
            var fall = player.damageSources().fall();
            protection(context, EnchantmentHelper.getDamageProtection(level, player, generic), 0);
            GearArmorGameTest.wear(player, liner);
            protection(context, EnchantmentHelper.getDamageProtection(level, player, generic), MAX_PROTECTION);
            protection(context, EnchantmentHelper.getDamageProtection(level, player, fall), MAX_PROTECTION);
            GearArmorGameTest.wear(player, boots);
            float feather = FEATHER_FALLING * FEATHER_FALLING_PER_LEVEL;
            protection(context, EnchantmentHelper.getDamageProtection(level, player, fall), MAX_PROTECTION + feather);
        }
        context.succeed();
    }

    @GameTest
    public void hitsWearDurabilityAndThornsWearsItsOwnPiece(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            fixture.login();
            var player = fixture.player;
            player.setGameMode(GameType.SURVIVAL);
            GearArmorGameTest.wear(player, LINER);
            // 原版 generic 伤害带 bypasses_armor，不磨护甲；用生物近战。
            var zombie = context.spawn(EntityTypes.ZOMBIE, 1, 1, 1);
            zombie.setNoAi(true /* noAi */);
            player.hurtServer(context.getLevel(), player.damageSources().mobAttack(zombie), HIT);
            int hitDamage = linerDamage(player);
            context.assertTrue(hitDamage == HIT_DURABILITY, "挨打掉耐久不符：" + hitDamage);
            zombie.discard();
        }
        // 荆棘这半换一个新身体：部位按瞄准随机，两下落在同一个要害上会打死人，
        // 死时穿戴物先被卸下，荆棘就没东西可算。
        try (var fixture = new GearTestPlayer(context)) {
            fixture.login();
            var player = fixture.player;
            player.setGameMode(GameType.SURVIVAL);
            var zombie = context.spawn(EntityTypes.ZOMBIE, 1, 1, 1);
            zombie.setNoAi(true /* noAi */);
            var thorny = WearableItems.create(LINER);
            thorny.enchant(enchantment(context, Enchantments.THORNS), SURE_THORNS);
            GearArmorGameTest.wear(player, thorny);
            float before = zombie.getHealth();
            context.assertTrue(zombie.doHurtTarget(context.getLevel(), player), "僵尸没打中");
            context.assertTrue(player.isAlive(), "僵尸一下打死了新身体，比不出荆棘");
            context.assertTrue(zombie.getHealth() < before, "穿戴物上的荆棘没有反伤");
            // 僵尸一下不足 4 点，磨 1 点；荆棘再磨 2 点。
            int expected = 1 + THORNS_ITEM_DAMAGE;
            int thornsDamage = linerDamage(player);
            context.assertTrue(thornsDamage == expected, "荆棘磨损没写回：" + thornsDamage);
            zombie.discard();
        }
        context.succeed();
    }

    @GameTest
    public void hitsWearTheGownButNotTheTrinkets(GameTestHelper context) {
        // 念珠、玉佩是装饰，挨打不磨也不碎；同时穿着的长衫照磨。
        try (var fixture = new GearTestPlayer(context)) {
            fixture.login();
            var player = fixture.player;
            player.setGameMode(GameType.SURVIVAL);
            for (String id : new String[] {"chang_shan", "nian_zhu", "yu_pei"}) {
                GearArmorGameTest.wear(player, GearArmorGameTest.id(id));
            }
            var zombie = context.spawn(EntityTypes.ZOMBIE, 1, 1, 1);
            zombie.setNoAi(true /* noAi */);
            player.hurtServer(context.getLevel(), player.damageSources().mobAttack(zombie), HIT);
            zombie.discard();
            var worn = WornGear.read(player);
            context.assertTrue(worn.size() == 3, "挨一下后身上的件数不符：" + worn.size());
            for (var piece : worn) {
                boolean gown = WearableItems.definition(piece.stack()).id().getPath().equals("chang_shan");
                context.assertTrue(piece.stack().getDamageValue() == (gown ? HIT_DURABILITY : 0),
                        piece.stack() + " 的磨损不符：" + piece.stack().getDamageValue());
            }
        }
        context.succeed();
    }

    @GameTest
    public void ghostIronIsAsStrongAsWarIronButWearsOutSooner(GameTestHelper context) {
        // 鬼市三件铁货是带血旧货：护甲同战甲（别处已核），耐久约七成。
        Map.of("po_mian_tie_kui", 115, "xue_wu_zha_jia", 170, "xing_tu_tie_jing", 250).forEach((id, durability) ->
                context.assertTrue(WearableItems.create(GearArmorGameTest.id(id)).getMaxDamage() == durability,
                        id + " 的耐久不符"));
        context.succeed();
    }

    @GameTest
    public void brokenPieceIsRemovedFromItsLayerAndArmorDrops(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            fixture.login();
            var player = fixture.player;
            player.setGameMode(GameType.SURVIVAL);
            var worn = WearableItems.create(LINER);
            worn.setDamageValue(LINER_DURABILITY - 1);
            GearArmorGameTest.wear(player, worn);
            value(context, player, Attributes.ARMOR, LINER_ARMOR);
            var zombie = context.spawn(EntityTypes.ZOMBIE, 1, 1, 1);
            zombie.setNoAi(true /* noAi */);
            player.hurtServer(context.getLevel(), player.damageSources().mobAttack(zombie), HIT);
            zombie.discard();
            var data = ((PlayerStorage) player).bs3d$getInventory();
            context.assertTrue(data.getWornWearablesCount() == 0, "碎了的穿戴物没有卸下");
            context.assertTrue(!player.getInventory().hasAnyMatching(stack -> stack.is(worn.getItem())),
                    "碎了的穿戴物回到了背包");
            value(context, player, Attributes.ARMOR, 0);
        }
        context.succeed();
    }

    @GameTest
    public void reconnectAndRespawnRebuildComponentArmor(GameTestHelper context) {
        // 死亡掉落归 BS3D 管；开 keepInventory 验复活后按留下的穿戴重算。
        boolean previousKeep = GearArmorGameTest.keepInventory(context, true);
        try {
            rebuildComponentArmor(context);
        } finally {
            GearArmorGameTest.keepInventory(context, previousKeep);
        }
        context.succeed();
    }

    private static void rebuildComponentArmor(GameTestHelper context) {
        var original = new GearTestPlayer(context);
        var profile = original.player.getGameProfile();
        try (original) {
            original.login();
            GearArmorGameTest.wear(original.player, LINER);
            GearArmorGameTest.wear(original.player, testId("neck_guard"));
            value(context, original.player, Attributes.ARMOR, LINER_ARMOR + NECK_ARMOR);
        }
        try (var reconnect = new GearTestPlayer(context, profile)) {
            reconnect.login();
            value(context, reconnect.player, Attributes.ARMOR, LINER_ARMOR + NECK_ARMOR);
            reconnect.player.setHealth(0);
            reconnect.player.die(reconnect.player.damageSources().genericKill());
            var players = reconnect.player.level().getServer().getPlayerList();
            var respawned = players.respawn(reconnect.player, false /* alive */, Entity.RemovalReason.KILLED);
            value(context, respawned, Attributes.ARMOR, LINER_ARMOR + NECK_ARMOR);
        }
    }

    @GameTest
    public void componentsOutsideTheArmorSetAreRejected(GameTestHelper context) {
        var registries = context.getLevel().registryAccess();
        var piece = ArmorPart.coverage(WearableItems.definition(WearableItems.create(testId("neck_guard"))));
        var id = testId("rejected");
        rejected(context, () -> GearComponents.decode(JsonParser.parseString(
                "{\"minecraft:equippable\":{\"slot\":\"chest\"}}").getAsJsonObject(), registries, piece, id));
        rejected(context, () -> GearComponents.decode(JsonParser.parseString(
                "{\"minecraft:attribute_modifiers\":[{\"type\":\"minecraft:knockback_resistance\",\"amount\":0.1,"
                        + "\"id\":\"gear_test:kb\",\"operation\":\"add_value\",\"slot\":\"armor\"}]}")
                .getAsJsonObject(), registries, piece, id));
        rejected(context, () -> GearComponents.decode(JsonParser.parseString(
                "{\"minecraft:attribute_modifiers\":[{\"type\":\"minecraft:armor\",\"amount\":1,"
                        + "\"id\":\"gear_test:hand\",\"operation\":\"add_value\",\"slot\":\"mainhand\"}]}")
                .getAsJsonObject(), registries, piece, id));
        // 占腿、脚两处的整甲：护甲不分部位写，或写到没占的头上，都拒绝；零件不能按槽组写。
        var legsAndFeet = ArmorPart.coverage(WearableItems.definition(
                WearableItems.create(GearArmorGameTest.id("war_legs"))));
        for (String slot : new String[] {"armor", "head"}) {
            rejected(context, () -> GearComponents.decode(JsonParser.parseString(
                    "{\"minecraft:attribute_modifiers\":[{\"type\":\"minecraft:armor\",\"amount\":1,"
                            + "\"id\":\"gear_test:split\",\"operation\":\"add_value\",\"slot\":\"" + slot + "\"}]}")
                    .getAsJsonObject(), registries, legsAndFeet, id));
        }
        rejected(context, () -> GearComponents.decode(JsonParser.parseString(
                "{\"minecraft:attribute_modifiers\":[{\"type\":\"minecraft:armor\",\"amount\":1,"
                        + "\"id\":\"gear_test:piece_slot\",\"operation\":\"add_value\",\"slot\":\"chest\"}]}")
                .getAsJsonObject(), registries, piece, id));
        context.succeed();
    }

    private static int linerDamage(ServerPlayer player) {
        return WornGear.read(player).stream()
                .map(WornGear.Worn::stack)
                .filter(stack -> WearableItems.definition(stack).id().equals(LINER))
                .findFirst().orElseThrow().getDamageValue();
    }

    private static void undress(ServerPlayer player) {
        var storage = (PlayerStorage) player;
        var previous = storage.bs3d$getInventory();
        var next = previous.toBuilder()
                .setRevision(previous.getRevision() + 1)
                .clearWornWearables()
                .build();
        storage.bs3d$setInventory(next);
    }

    private static Holder<Enchantment> enchantment(GameTestHelper context, ResourceKey<Enchantment> key) {
        return context.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    private static void value(GameTestHelper context, ServerPlayer player, Holder<Attribute> attribute,
                              double expected) {
        double actual = player.getAttributeValue(attribute);
        context.assertTrue(Math.abs(actual - expected) < EPSILON,
                attribute.getRegisteredName() + " 不符：" + actual + "，预期 " + expected);
    }

    private static void reading(GameTestHelper context, double actual, double expected, String part) {
        context.assertTrue(Math.abs(actual - expected) < EPSILON, part + "读数不符：" + actual + "，预期 " + expected);
    }

    private static void protection(GameTestHelper context, float actual, float expected) {
        context.assertTrue(Math.abs(actual - expected) < EPSILON, "附魔保护不符：" + actual + "，预期 " + expected);
    }

    private static void rejected(GameTestHelper context, Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw context.assertionException("应拒绝的组件被接受");
    }

    private static Identifier testId(String path) {
        return Identifier.fromNamespaceAndPath("gear_test", path);
    }
}
