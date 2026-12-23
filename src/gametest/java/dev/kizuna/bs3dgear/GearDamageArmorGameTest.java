package dev.kizuna.bs3dgear;

import dev.kizuna.meridian.protocol.pb.BodyMessages;
import dev.kizuna.meridian.vanilla.fabric.VanillaDamageFabric;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * 穿在 BS3D 层上的甲，挨打时按命中部位减伤：和同值原版甲一样；肩零件只护上臂，腕零件只护前臂和手，
 * 颈零件护颈；臂甲护整条臂连手，戴上臂甲、护肩都不让上臂比只穿身甲时弱。
 */
public final class GearDamageArmorGameTest {
    // 打得轻：手、颈血少，一下打空了减伤就比不出来。
    private static final double HIT = 1;
    private static final double EPSILON = 1.0E-6;
    private static final Identifier WRIST = Identifier.fromNamespaceAndPath("gear_test", "wrist_guard");
    private static final Identifier SHOULDER = Identifier.fromNamespaceAndPath("gear_test", "shoulder_guard");
    private static final Identifier NECK = Identifier.fromNamespaceAndPath("gear_test", "neck_guard");
    private static final Identifier SHIRT = Identifier.fromNamespaceAndPath("gear_test", "cloth_shirt");
    private static final Identifier WAR_CHEST = GearArmorGameTest.id("war_chest");
    private static final Identifier LINER = GearArmorGameTest.id("feng_tie_ma_bu_chen");
    private static final Identifier ARM_GUARD = GearArmorGameTest.id("tie_bi_jia");

    @GameTest
    public void warChestProtectsTheChestLikeAnIronChestplate(GameTestHelper context) {
        double bare = loss(context, "chest", player -> { });
        double iron = loss(context, "chest",
                player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE)));
        double gear = loss(context, "chest", player -> GearArmorGameTest.wear(player, WAR_CHEST));
        context.assertTrue(iron < bare, "对照：铁胸甲应减伤，bare=" + bare + " iron=" + iron);
        close(context, gear, iron, "战甲在胸口应和铁胸甲（同为 6）一样减伤，bare=" + bare);
        context.succeed();
    }

    @GameTest
    public void wristPiecesGuardForearmsAndHandsOnly(GameTestHelper context) {
        double bareForearm = loss(context, "left_forearm", player -> { });
        double bareHand = loss(context, "right_hand", player -> { });
        double guardedForearm = loss(context, "left_forearm", player -> GearArmorGameTest.wear(player, WRIST));
        double guardedHand = loss(context, "right_hand", player -> GearArmorGameTest.wear(player, WRIST));
        double chestForearm = loss(context, "left_forearm", player -> GearArmorGameTest.wear(player, WAR_CHEST));
        context.assertTrue(guardedForearm < bareForearm, "护腕应护住前臂，bare=" + bareForearm + " 护腕=" + guardedForearm);
        context.assertTrue(guardedHand < bareHand, "护腕应护住手，bare=" + bareHand + " 护腕=" + guardedHand);
        close(context, chestForearm, bareForearm, "身甲不护前臂");

        double chestUpper = loss(context, "left_upper_arm", player -> GearArmorGameTest.wear(player, WAR_CHEST));
        double bothUpper = loss(context, "left_upper_arm", player -> {
            GearArmorGameTest.wear(player, WAR_CHEST);
            GearArmorGameTest.wear(player, WRIST);
        });
        double bareUpper = loss(context, "left_upper_arm", player -> { });
        context.assertTrue(chestUpper < bareUpper, "没有臂甲时身甲仍护上臂");
        close(context, bothUpper, chestUpper, "护腕不护上臂：身甲加护腕和只穿身甲一样");
        context.succeed();
    }

    @GameTest
    public void shoulderPiecesGuardUpperArmsOnly(GameTestHelper context) {
        double bareUpper = loss(context, "right_upper_arm", player -> { });
        double bareHand = loss(context, "right_hand", player -> { });
        double shoulderUpper = loss(context, "right_upper_arm", player -> GearArmorGameTest.wear(player, SHOULDER));
        double shoulderHand = loss(context, "right_hand", player -> GearArmorGameTest.wear(player, SHOULDER));
        double chestUpper = loss(context, "right_upper_arm", player -> GearArmorGameTest.wear(player, WAR_CHEST));
        double bothUpper = loss(context, "right_upper_arm", player -> {
            GearArmorGameTest.wear(player, WAR_CHEST);
            GearArmorGameTest.wear(player, SHOULDER);
        });
        context.assertTrue(shoulderUpper < bareUpper, "护肩应护住上臂，bare=" + bareUpper + " 护肩=" + shoulderUpper);
        close(context, shoulderHand, bareHand, "护肩不护手");
        context.assertTrue(bothUpper < chestUpper, "身甲加护肩，上臂应比只穿身甲更硬，chest=" + chestUpper
                + " 加护肩=" + bothUpper);
        context.succeed();
    }

    @GameTest
    public void armGuardCoversTheWholeArmAndNeverWeakensUpperArms(GameTestHelper context) {
        for (String part : new String[] {"left_upper_arm", "right_forearm", "left_hand"}) {
            double bare = loss(context, part, player -> { });
            double guarded = loss(context, part, player -> GearArmorGameTest.wear(player, ARM_GUARD));
            context.assertTrue(guarded < bare, "臂甲应护住 " + part + "，bare=" + bare + " 臂甲=" + guarded);
        }
        // 衬甲和臂甲同为 4：上臂两边一样硬；战甲 6 比臂甲硬，上臂照战甲算，前臂和手由臂甲护。
        double linerUpper = loss(context, "left_upper_arm", player -> GearArmorGameTest.wear(player, LINER));
        double guardUpper = loss(context, "left_upper_arm", player -> GearArmorGameTest.wear(player, ARM_GUARD));
        close(context, guardUpper, linerUpper, "同为 4 的臂甲和衬甲在上臂应一样减伤");
        double chestUpper = loss(context, "left_upper_arm", player -> GearArmorGameTest.wear(player, WAR_CHEST));
        double chestAndGuard = loss(context, "left_upper_arm", player -> {
            GearArmorGameTest.wear(player, WAR_CHEST);
            GearArmorGameTest.wear(player, ARM_GUARD);
        });
        close(context, chestAndGuard, chestUpper, "战甲比臂甲硬，戴上臂甲上臂不变弱");
        double chestForearm = loss(context, "left_forearm", player -> GearArmorGameTest.wear(player, WAR_CHEST));
        double chestAndGuardForearm = loss(context, "left_forearm", player -> {
            GearArmorGameTest.wear(player, WAR_CHEST);
            GearArmorGameTest.wear(player, ARM_GUARD);
        });
        context.assertTrue(chestAndGuardForearm < chestForearm, "战甲加臂甲，前臂应由臂甲护住");
        context.succeed();
    }

    @GameTest
    public void clothesNeverPushVanillaArmorPastNetherite(GameTestHelper context) {
        double bare = loss(context, "chest", player -> { });
        double clothed = loss(context, "chest", player -> GearArmorGameTest.wear(player, SHIRT));
        context.assertTrue(clothed < bare, "衣裳单穿也挡一点：bare=" + bare + " 衣裳=" + clothed);
        // 下界合金胸甲已经到顶，里面再穿衣裳不加也不减；铁胸甲加衣裳更硬，但不过钻石胸甲。
        double netherite = loss(context, "chest",
                player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE)));
        double netheriteClothed = loss(context, "chest", player -> {
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.NETHERITE_CHESTPLATE));
            GearArmorGameTest.wear(player, SHIRT);
        });
        close(context, netheriteClothed, netherite, "下界合金里穿衣裳");
        double iron = loss(context, "chest",
                player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE)));
        double ironClothed = loss(context, "chest", player -> {
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            GearArmorGameTest.wear(player, SHIRT);
        });
        double diamond = loss(context, "chest",
                player -> player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE)));
        context.assertTrue(ironClothed < iron, "铁胸甲里穿衣裳应更硬：" + ironClothed + " / " + iron);
        context.assertTrue(ironClothed >= diamond, "铁胸甲加衣裳不应硬过钻石胸甲：" + ironClothed + " / " + diamond);
        context.succeed();
    }

    @GameTest
    public void neckPiecesGuardTheNeckButNotTheHead(GameTestHelper context) {
        double bareNeck = loss(context, "neck", player -> { });
        double guardedNeck = loss(context, "neck", player -> GearArmorGameTest.wear(player, NECK));
        double bareHead = loss(context, "head", player -> { });
        double guardedHead = loss(context, "head", player -> GearArmorGameTest.wear(player, NECK));
        context.assertTrue(guardedNeck < bareNeck, "护颈应护住颈，bare=" + bareNeck + " 护颈=" + guardedNeck);
        close(context, guardedHead, bareHead, "护颈不护头");
        context.succeed();
    }

    private static double loss(GameTestHelper context, String part, java.util.function.Consumer<ServerPlayer> dress) {
        try (var fixture = new GearTestPlayer(context)) {
            // 玩家身体由 Human 在登录时加载，没登录的玩家伤害落不到身体上。
            fixture.login();
            var player = fixture.player;
            // GameTest 世界默认创造模式，创造模式玩家对伤害无敌；照 Human 的夹具切到生存。
            player.setGameMode(GameType.SURVIVAL);
            dress.accept(player);
            // 身体在第一次受击时才由宿主绑定，所以前后血量都取回执里的两份快照。
            var result = VanillaDamageFabric.damageDirect(new VanillaDamageFabric.DirectDamage(player,
                    player.damageSources().mobAttack(null), part, HIT))
                    .orElseThrow(() -> context.assertionException("完整装配里伤害应落到身体上：" + part
                            + " 模式=" + player.gameMode() + " 无敌=" + player.isInvulnerableTo(
                            player.level(),
                            player.damageSources().mobAttack(null))));
            double before = hp(context, result.before(), part);
            context.assertTrue(before > HIT, part + " 的血不够挨一下，比不出减伤：" + before);
            return before - hp(context, result.body(), part);
        }
    }

    private static double hp(GameTestHelper context, BodyMessages.BodySnapshot body, String part) {
        return body.getPartStatesList().stream().filter(state -> state.getId().equals(part)).findFirst()
                .orElseThrow(() -> context.assertionException("身体没有部位 " + part)).getHp();
    }

    private static void close(GameTestHelper context, double actual, double expected, String message) {
        context.assertTrue(Math.abs(actual - expected) < EPSILON, message + "：" + actual + "，预期 " + expected);
    }
}
