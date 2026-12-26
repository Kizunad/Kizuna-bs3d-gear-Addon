package dev.kizuna.bs3dgear;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.server.PlayerStorage;
import dev.kizuna.bs3dgear.server.armor.ArmorPart;
import dev.kizuna.bs3dgear.server.armor.GearArmor;
import java.util.Map;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;

/** 江湖行头：整套同穿、衣裳穿在甲里、同层只穿一件、数值和修补。 */
public final class GearOutfitsGameTest {
    private static final double EPSILON = 1.0E-9;
    // 人物行头和玩家行头一把尺：衣袍 3、鞋 1、帽巾 1；胡须、挂件、戏服不挡刀；硬料的单独给。
    private static final Map<String, Double> ATTIRE_ARMOR = Map.ofEntries(
            Map.entry("waiter_jacket", 3.0), Map.entry("keeper_robe", 3.0), Map.entry("escort_chief_coat", 3.0),
            Map.entry("wei_ye_xue", 1.0), Map.entry("farmer_cuffs", 1.0), Map.entry("bearer_hat", 1.0),
            Map.entry("bai_hu_xin_pi", 3.5), Map.entry("bai_tie_tou_xue", 1.0), Map.entry("pei_hu_wan", 2.0),
            Map.entry("hu_wan", 2.0), Map.entry("bang_tui", 1.0), Map.entry("jian_li", 1.0), Map.entry("ruo_li", 1.0),
            Map.entry("ying_jia", 1.0), Map.entry("tie_mian", 1.0), Map.entry("opera_general_armor", 0.0),
            Map.entry("doctor_beard", 0.0), Map.entry("gu_gao_wei", 0.0), Map.entry("ying_luo", 0.0));
    private static final String[][] OUTFITS = {
            {"dou_li", "suo_yi", "cao_xie", "jin_zhuang_shang", "jin_zhuang_ku"},
            {"jin_zhuang_shang", "jin_zhuang_ku", "yao_dai", "pi_feng_xuan", "meng_mian_jin", "hu_e", "pi_xue"},
            {"dao_pao", "dao_guan", "fu_chen", "pi_xue"},
            {"seng_yi", "nian_zhu", "seng_xie", "jin_zhuang_ku"},
            {"chang_shan", "fang_jin", "zhe_shan"},
            {"ru_qun", "pi_bo", "xiu_xie", "fa_zan"},
            {"bai_na_yi", "po_zhan_mao", "cao_sheng_dai", "lou_zhi_xie"},
            {"lie_hu_ao", "lie_hu_mao", "lie_hu_jian_xiu", "shou_pi_xue", "jin_zhuang_ku"},
            {"chou_shan", "gua_pi_mao", "yu_pei", "yun_tou_lv"},
            {"fa_yi", "hun_yuan_jin", "tao_jian_sui", "pi_xue"},
            {"yue_bai_qun", "xiang_nang", "xiu_xie", "fa_zan"},
            {"hui_lang_ao", "hu_xi_pi_ku", "shou_ya_lian", "shou_pi_xue", "lie_hu_mao"},
            {"hei_qi_dou_li", "you_zhi_pi_feng", "yu_lou", "jin_zhuang_shang", "jin_zhuang_ku", "cao_xie"},
            {"hui_bu_zhi_duo", "seng_mao", "bu_da_lian", "nian_zhu", "seng_xie"},
            {"qing_jin", "dong_po_jin", "bi_dai", "yun_tou_lv"},
            {"bai_hu_pi_feng", "mu_mian_ju", "jin_zhuang_shang", "jin_zhuang_ku", "yao_dai", "pi_xue"},
            {"ma_dai_yi", "po_cao_mao", "da_gou_bang", "jin_zhuang_ku", "lou_zhi_xie"},
            {"mo_lv_chou_shan", "yuan_wai_mao", "suan_pan", "yun_tou_lv"}};

    @GameTest
    public void everyOutfitIsWornWholeAndAddsUp(GameTestHelper context) {
        for (String[] outfit : OUTFITS) {
            try (var fixture = new GearTestPlayer(context)) {
                double expected = 0;
                for (String id : outfit) {
                    GearArmorGameTest.wear(fixture.player, GearArmorGameTest.id(id));
                    expected += GearOutfits.piece(id).armor();
                }
                int count = ((PlayerStorage) fixture.player).bs3d$getInventory().getWornWearablesCount();
                context.assertTrue(count == outfit.length, outfit[0] + " 一套没穿全：" + count);
                double actual = GearArmor.parts(fixture.player).values().stream().mapToDouble(part -> part.armor()).sum();
                context.assertTrue(Math.abs(actual - expected) < EPSILON, outfit[0] + " 一套的护甲不符：" + actual);
            }
        }
        context.succeed();
    }

    @GameTest
    public void clothesGoUnderArmorButOneLayerHoldsOnePiece(GameTestHelper context) {
        try (var fixture = new GearTestPlayer(context)) {
            var player = fixture.player;
            GearArmorGameTest.wear(player, GearArmorGameTest.id("chang_shan"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id("tie_bi_jia"));
            GearArmorGameTest.wear(player, GearArmorGameTest.id("feng_tie_ma_bu_chen"));
            var body = GearArmor.parts(player).get(ArmorPart.BODY);
            context.assertTrue(body.layerArmor() > 0 && Math.abs(body.pieceArmorCapped() - 3) < EPSILON,
                    "长衫没有按零件穿在身甲里：" + body);
            rejected(context, player, "dao_pao");
        }
        context.succeed();
    }

    @GameTest
    public void falconPerchAndBodyArmorKeepEachOtherOff(GameTestHelper context) {
        keepEachOtherOff(context, "ying_jia", "feng_tie_ma_bu_chen");
        context.succeed();
    }

    @GameTest
    public void falconPerchAndArmGuardsKeepEachOtherOff(GameTestHelper context) {
        keepEachOtherOff(context, "ying_jia", "tie_bi_jia");
        context.succeed();
    }

    /** 谁先穿都一样，后一件穿不上；两件单独都穿得上，所以挡住的是互斥，不是别的毛病。 */
    private static void keepEachOtherOff(GameTestHelper context, String one, String other) {
        for (String[] order : new String[][] {{one, other}, {other, one}}) {
            try (var fixture = new GearTestPlayer(context)) {
                GearArmorGameTest.wear(fixture.player, GearArmorGameTest.id(order[0]));
                int worn = ((PlayerStorage) fixture.player).bs3d$getInventory().getWornWearablesCount();
                context.assertTrue(worn == 1, order[0] + " 单独穿不上");
                rejected(context, fixture.player, order[1]);
            }
        }
    }

    @GameTest
    public void valuesAndRepairMatchTheTable(GameTestHelper context) {
        for (var piece : GearOutfits.PIECES) {
            var stack = WearableItems.create(GearArmorGameTest.id(piece.id()));
            context.assertTrue(stack.getMaxDamage() == piece.durability(),
                    piece.id() + " 的耐久不符：" + stack.getMaxDamage());
            wearsOutOnlyWithArmor(context, stack, piece.id(), piece.armor());
            context.assertTrue(stack.get(DataComponents.ENCHANTABLE) == null, piece.id() + " 是零件，不该进附魔台");
        }
        context.succeed();
    }

    @GameTest
    public void attireGivesTheSameArmorAsOrdinaryClothes(GameTestHelper context) {
        // 每类抽一件，数值另写在这里；全部行头包再过一遍「有甲才有耐久」。
        ATTIRE_ARMOR.forEach((id, armor) -> context.assertTrue(GearAttire.piece(id).armor() == armor,
                id + " 的护甲不符：" + GearAttire.piece(id).armor()));
        for (var piece : GearAttire.PIECES) {
            var stack = WearableItems.create(GearArmorGameTest.id(piece.id()));
            wearsOutOnlyWithArmor(context, stack, piece.id(), piece.armor());
            // 只有护心锻皮占甲位，照身甲附魔；别的是零件，不进附魔台。
            boolean plate = piece.id().equals("bai_hu_xin_pi");
            context.assertTrue((stack.get(DataComponents.ENCHANTABLE) != null) == plate
                    && stack.is(ItemTags.CHEST_ARMOR_ENCHANTABLE) == plate, piece.id() + " 的附魔不符");
        }
        context.succeed();
    }

    /** 有护甲的能磨、能修；没护甲的是装饰，不带耐久，挨打不会碎。 */
    private static void wearsOutOnlyWithArmor(GameTestHelper context, ItemStack stack, String id, double armor) {
        context.assertTrue(stack.isDamageableItem() == armor > 0, id + " 护甲 " + armor + "，耐久 " + stack.getMaxDamage());
        context.assertTrue(stack.is(ItemTags.DURABILITY_ENCHANTABLE) == armor > 0, id + " 的耐久附魔和护甲对不上");
        context.assertTrue((stack.get(DataComponents.REPAIRABLE) != null) == armor > 0, id + " 的修补材料和护甲对不上");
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
        throw context.assertionException(id + " 和不许同穿的穿戴叠穿了");
    }
}
