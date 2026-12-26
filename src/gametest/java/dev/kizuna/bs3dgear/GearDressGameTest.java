package dev.kizuna.bs3dgear;

import dev.kizuna.backpack3d.api.NpcEquipment;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.bs3dgear.api.GearDress;
import dev.kizuna.bs3dgear.server.DressDummy;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** 「人 → 一身」：每个人都能一次穿齐，穿不上时身上不变，假人带着配套皮肤进世界。 */
public final class GearDressGameTest {
    @GameTest
    public void everyPersonWearsTheWholeDress(GameTestHelper context) {
        context.assertTrue(!GearDress.ids().isEmpty(), "行头表是空的");
        for (String id : GearDress.ids()) {
            var dress = GearDress.get(id);
            var dummy = DressDummy.spawn(context.getLevel(), context.absoluteVec(Vec3.atBottomCenterOf(BlockPos.ZERO)), 0, dress);
            context.assertTrue(worn(dummy).equals(dress.items().stream().sorted().toList()), id + " 没穿齐：" + worn(dummy));
            context.assertTrue(NpcEquipment.appearance(dummy) != null, id + " 穿了却没有外观");
            if (dress.skin() != null) {
                String file = "assets/" + dress.skin().getNamespace() + "/" + dress.skin().getPath();
                context.assertTrue(FabricLoader.getInstance().getModContainer("bs3d_gear").orElseThrow()
                        .findPath(file).isPresent(), id + " 缺皮肤 " + file);
                String shown = dummy.getProfile().skinPatch().body().orElseThrow().texturePath().toString();
                context.assertTrue(shown.equals(dress.skin().toString()), id + " 的假人用错皮肤：" + shown);
            }
            dummy.discard();
        }
        context.succeed();
    }

    @GameTest
    public void refusedDressLeavesTheOldClothes(GameTestHelper context) {
        // 身上已有同层的长衫：整身穿到一半被拒，先穿上的帽子也要退掉。
        var npc = context.spawnWithNoFreeWill(EntityTypes.VILLAGER, BlockPos.ZERO.above());
        var gown = Identifier.fromNamespaceAndPath("bs3d_gear", "chang_shan");
        NpcEquipment.wear(npc, WearableItems.create(gown));
        try {
            GearDress.get("inn_waiter").wear(npc);
        } catch (IllegalArgumentException expected) {
            context.assertTrue(worn(npc).equals(List.of(gown)), "被拒绝后身上的东西变了：" + worn(npc));
            context.succeed();
            return;
        }
        throw context.assertionException("上衣层已有长衫，跑堂短衫还是穿上了");
    }

    private static List<Identifier> worn(LivingEntity npc) {
        return NpcEquipment.worn(npc).stream().map(piece -> WearableItems.definition(piece.stack()).id())
                .sorted().toList();
    }
}
