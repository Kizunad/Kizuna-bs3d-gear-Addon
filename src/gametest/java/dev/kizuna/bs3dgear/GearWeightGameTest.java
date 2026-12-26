package dev.kizuna.bs3dgear;

import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.item.ContainerItems;
import dev.kizuna.backpack3d.protocol.StackCodec;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.Mount;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.WornContainer;
import dev.kizuna.backpack3d.server.PlayerStorage;
import dev.kizuna.bs3d.weights.server.Burden;
import dev.kizuna.bs3d.weights.server.WeightRules;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 生产 Weights API 读取 Gear 的真实清单和 BS3D 穿脱结果。 */
public final class GearWeightGameTest {
    // BS3D 自带的容器里只有这十件来自 Bong；后来加的自制背包各自在 BS3D 清单里登记重量，不归这里核。
    private static final Set<String> BONG_CONTAINERS = Set.of("gu_jia_bei_lou", "xiu_kuang_bei_jia", "za_pi_xing_nang",
            "pi_nang_xiong_gua", "herb_pouch", "ore_sack", "water_skin", "moisture_guard", "coin_box", "ku_teng_yao_dai");
    private static final int REFRESH_TICKS = 6;
    private static final int TEST_TIMEOUT = 240;
    // 每件穿一次、脱一次，各等一轮刷新；件数多了要按件数给够。
    private static final int WEARABLES_TIMEOUT = 6000;
    private static final long POUCH_GRAMS = 300;
    private static final long COIN_BOX_GRAMS = 800;
    private static final long MOISTURE_GUARD_GRAMS = 100;
    private static final long WATER_SKIN_GRAMS = 400;
    private static final long LINER_GRAMS = 4000;
    private static final long ARM_GUARD_GRAMS = 3000;

    @GameTest(maxTicks = WEARABLES_TIMEOUT)
    public void everyWearableCountsOnceAndUnequippingKeepsItsRealWeight(GameTestHelper context) {
        var fixture = new GearTestPlayer(context);
        var player = fixture.player;
        var sequence = context.startSequence();
        for (var type : WearableItems.types().values()) {
            if (!type.id().getNamespace().equals("bs3d_gear")) {
                continue;
            }
            long grams = expectedWearableGrams(type.id().getPath());
            sequence.thenExecute(() -> GearArmorGameTest.wear(player, type.id()));
            sequence.thenIdle(REFRESH_TICKS);
            sequence.thenExecute(() -> {
                reading(context, player, grams);
                GearArmorGameTest.takeOff(player);
            });
            sequence.thenIdle(REFRESH_TICKS);
            sequence.thenExecute(() -> {
                reading(context, player, grams);
                player.getInventory().setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
            });
        }
        sequence.thenExecute(fixture::close).thenSucceed();
    }

    @GameTest(maxTicks = TEST_TIMEOUT)
    public void everyBongContainerAndBeltUsesItsRegisteredOrPendingWeight(GameTestHelper context) {
        var fixture = new GearTestPlayer(context);
        var player = fixture.player;
        var sequence = context.startSequence();
        for (var type : ContainerItems.types().values()) {
            if (!type.id().getNamespace().equals("bs3d") || !BONG_CONTAINERS.contains(type.id().getPath())) {
                continue;
            }
            sequence.thenExecute(() -> wearContainer(player, type.id()));
            sequence.thenIdle(REFRESH_TICKS);
            sequence.thenExecute(() -> reading(context, player, expectedContainerGrams(type.id().getPath())));
        }
        sequence.thenExecute(fixture::close).thenSucceed();
    }

    private static void wearContainer(ServerPlayer player, Identifier id) {
        var stack = ContainerItems.create(id);
        var type = ContainerItems.definition(stack);
        Mount mount = type.mounts().iterator().next();
        var worn = WornContainer.newBuilder()
                .setStackNbt(StackCodec.encode(stack, player.registryAccess()))
                .setMount(mount)
                .build();
        var storage = (PlayerStorage) player;
        var next = storage.bs3d$getInventory().toBuilder().clearWorn().addWorn(worn).build();
        storage.bs3d$setInventory(next);
    }

    private static long expectedWearableGrams(String id) {
        // 自制护甲在清单登记克数；导入的 Bong 穿搭还没定重量，走默认回退。
        if (id.equals("feng_tie_ma_bu_chen")) {
            return LINER_GRAMS;
        }
        if (id.equals("tie_bi_jia")) {
            return ARM_GUARD_GRAMS;
        }
        if (GearSets.contains(id)) {
            return GearSets.piece(id).grams();
        }
        if (GearOutfits.contains(id)) {
            return GearOutfits.piece(id).grams();
        }
        if (GearAttire.contains(id)) {
            return GearAttire.piece(id).grams();
        }
        return WeightRules.DEFAULT_UNIT_GRAMS;
    }

    private static long expectedContainerGrams(String id) {
        // 五件来源为固定 Bong 定义；其余明确保留未定重量的默认回退。
        return switch (id) {
            case "herb_pouch", "ore_sack" -> POUCH_GRAMS;
            case "coin_box" -> COIN_BOX_GRAMS;
            case "moisture_guard" -> MOISTURE_GUARD_GRAMS;
            case "water_skin" -> WATER_SKIN_GRAMS;
            default -> WeightRules.DEFAULT_UNIT_GRAMS;
        };
    }

    private static void reading(GameTestHelper context, ServerPlayer player, long expected) {
        long total = Burden.totalGrams(player).orElseThrow();
        long effective = Burden.effectiveGrams(player).orElseThrow();
        context.assertTrue(total == expected, "真实物品重复计重或漏计：" + total + "，预期 " + expected);
        context.assertTrue(effective == expected, "穿戴有效负重不符：" + effective + "，预期 " + expected);
    }
}
