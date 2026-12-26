package dev.kizuna.bs3dgear;

import dev.kizuna.backpack3d.api.NpcEquipment;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.bs3dgear.server.armor.ArmorPart;
import dev.kizuna.bs3dgear.server.armor.GearArmor;
import dev.kizuna.bs3dgear.server.armor.GearDamageArmor;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** 生物穿 BS3D 层上的甲：防护按命中部位给，挨打会磨，磨光就碎，附魔有效，读档不变，脱了就没有。 */
public final class GearNpcArmorGameTest {
    private static final Identifier LAMELLAR = GearArmorGameTest.id("xue_wu_zha_jia");
    private static final double LAMELLAR_ARMOR = 6;
    private static final double EPSILON = 1.0E-6;
    private static final float HIT = 4;
    private static final BlockPos SPOT = new BlockPos(2, 1, 2);

    @GameTest
    public void wornArmorProtectsThePartItCovers(GameTestHelper context) {
        Mob npc = npc(context);
        double bare = npc.getAttributeValue(Attributes.ARMOR);
        context.assertTrue(chest(npc).isEmpty(), "没穿时不该认领胸口");
        NpcEquipment.wear(npc, WearableItems.create(LAMELLAR));
        close(context, chest(npc).orElseThrow(), LAMELLAR_ARMOR, "胸口护甲");
        context.assertTrue(new GearDamageArmor().armor(npc, "head", Optional.of(EquipmentSlot.HEAD)).isEmpty(),
                "身甲不该护头");
        close(context, npc.getAttributeValue(Attributes.ARMOR) - bare, LAMELLAR_ARMOR, "护甲属性");
        NpcEquipment.clear(npc);
        context.assertTrue(chest(npc).isEmpty(), "脱了还护着胸口");
        close(context, npc.getAttributeValue(Attributes.ARMOR), bare, "脱了以后的护甲属性");
        context.succeed();
    }

    @GameTest
    public void hitsWearTheArmorDown(GameTestHelper context) {
        Mob npc = npc(context);
        NpcEquipment.wear(npc, WearableItems.create(LAMELLAR));
        hit(context, npc);
        context.assertValueEqual(only(context, npc).getDamageValue(), 1, "挨一下磨掉的耐久");
        context.succeed();
    }

    @GameTest
    public void wornOutArmorBreaksAndStopsProtecting(GameTestHelper context) {
        Mob npc = npc(context);
        double bare = npc.getAttributeValue(Attributes.ARMOR);
        ItemStack stack = WearableItems.create(LAMELLAR);
        stack.setDamageValue(stack.getMaxDamage() - 1);
        NpcEquipment.wear(npc, stack);
        hit(context, npc);
        context.assertTrue(NpcEquipment.worn(npc).isEmpty(), "磨光了还穿在身上：" + NpcEquipment.worn(npc));
        context.assertTrue(NpcEquipment.appearance(npc) == null || NpcEquipment.appearance(npc).models().isEmpty(),
                "碎了别人还看得见");
        close(context, npc.getAttributeValue(Attributes.ARMOR), bare, "碎了以后的护甲属性");
        context.succeed();
    }

    @GameTest
    public void protectionEnchantmentOnWornArmorCounts(GameTestHelper context) {
        Mob npc = npc(context);
        var source = npc.damageSources().mobAttack(npc);
        float bare = EnchantmentHelper.getDamageProtection(context.getLevel(), npc, source);
        ItemStack stack = WearableItems.create(LAMELLAR);
        stack.enchant(npc.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.PROTECTION), 4);
        NpcEquipment.wear(npc, stack);
        float worn = EnchantmentHelper.getDamageProtection(context.getLevel(), npc, source);
        // 原版保护每级 1 点。
        close(context, worn - bare, 4, "保护 IV 的减伤点数");
        context.succeed();
    }

    @GameTest
    public void protectionAndWearSurviveReload(GameTestHelper context) {
        Mob npc = npc(context);
        NpcEquipment.wear(npc, WearableItems.create(LAMELLAR));
        hit(context, npc);
        double armor = npc.getAttributeValue(Attributes.ARMOR);
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, npc.registryAccess());
        npc.saveWithoutId(output);
        npc.discard();
        var input = TagValueInput.create(ProblemReporter.DISCARDING, context.getLevel().registryAccess(),
                output.buildResult());
        var loaded = (Mob) EntityType.create(EntityTypes.VILLAGER, input, context.getLevel(), EntitySpawnReason.LOAD)
                .orElseThrow();
        context.getLevel().addFreshEntity(loaded);
        close(context, loaded.getAttributeValue(Attributes.ARMOR), armor, "读档后的护甲属性");
        context.assertValueEqual(only(context, loaded).getDamageValue(), 1, "读档后的耐久损耗");
        close(context, GearArmor.parts(loaded).get(ArmorPart.BODY).armor(), LAMELLAR_ARMOR, "读档后的身甲读数");
        loaded.discard();
        context.succeed();
    }

    private static Mob npc(GameTestHelper context) {
        // 关 AI：挨打后不逃出场地。
        Mob npc = context.spawn(EntityTypes.VILLAGER, SPOT);
        npc.setNoAi(true /* noAi */);
        return npc;
    }

    private static void hit(GameTestHelper context, LivingEntity npc) {
        var zombie = context.spawn(EntityTypes.ZOMBIE, SPOT.east());
        zombie.setNoAi(true /* noAi */);
        context.assertTrue(npc.hurtServer(context.getLevel(), npc.damageSources().mobAttack(zombie), HIT),
                "这一下没打中");
        zombie.discard();
    }

    private static ItemStack only(GameTestHelper context, LivingEntity npc) {
        List<NpcEquipment.Piece> worn = NpcEquipment.worn(npc);
        context.assertValueEqual(worn.size(), 1, "身上的件数");
        return worn.getFirst().stack();
    }

    private static Optional<Double> chest(LivingEntity npc) {
        return new GearDamageArmor().armor(npc, "chest", Optional.of(EquipmentSlot.CHEST)).map(armor -> armor.armor());
    }

    private static void close(GameTestHelper context, double actual, double expected, String message) {
        context.assertTrue(Math.abs(actual - expected) < EPSILON, message + "：" + actual + "，预期 " + expected);
    }
}
