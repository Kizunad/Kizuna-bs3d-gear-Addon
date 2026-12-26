package dev.kizuna.bs3dgear;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.advancements.triggers.Criterion;
import net.minecraft.advancements.triggers.InventoryChangeTrigger;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;

/**
 * 穿搭的生存来源：除鬼市货和还没定来源的成套护具，每件都有一份原版工作台配方，拿到主材料时进配方书。
 *
 * <p>配方和解锁进度都从真服务器加载的数据包里取，主材料读自进度本身，改料只改 JSON。</p>
 */
public final class GearRecipeGameTest {
    private static final String NAMESPACE = "bs3d_gear";
    private static final String ADVANCEMENT_FOLDER = "recipes/combat/";
    private static final int GEAR_COUNT = 20 + GearSets.PIECES.size() + GearOutfits.PIECES.size()
            + GearAttire.PIECES.size();
    private static final int GRID_SIDE = 3;
    // 鬼市来路不明的货只在鬼市卖，没有配方，也不出现在配方书里。
    private static final Set<String> GHOST_MARKET = Set.of("po_mian_tie_kui", "xue_wu_zha_jia", "xing_tu_tie_jing",
            "guo_shi_bu_dou_peng");
    // 三件铁货照同部位的铁战甲附魔：附魔台、铁砧按 enchantable 标签挑物品。
    private static final Map<String, String> GHOST_IRON = Map.of("po_mian_tie_kui", "war_helm",
            "xue_wu_zha_jia", "war_chest", "xing_tu_tie_jing", "war_legs");

    @GameTest
    public void everyWearableCraftsFromVanillaMaterialsAndUnlocksOnItsMainMaterial(GameTestHelper context) {
        // 每件：工作台按配方摆料选中的就是这份配方并产出本物品；新玩家拿到主材料后配方书里出现它。
        List<Identifier> items = items();
        context.assertTrue(items.size() == GEAR_COUNT, "穿搭物品数量不符：" + items);
        var manager = context.getLevel().getServer().getRecipeManager();
        for (Identifier item : items) {
            ResourceKey<Recipe<?>> recipe = ResourceKey.create(Registries.RECIPE, item);
            if (GHOST_MARKET.contains(item.getPath())) {
                context.assertTrue(manager.byKey(recipe).isEmpty(), item + " 是鬼市货，不应有配方");
                continue;
            }
            if (GearSets.contains(item.getPath()) || GearOutfits.contains(item.getPath())
                    || GearAttire.contains(item.getPath())) {
                // 成套护具、江湖行头、人物行头眼下只在创造栏和 give 里有；配方和铺子定下来以后从这里拿掉。
                context.assertTrue(manager.byKey(recipe).isEmpty(), item + " 有了配方，应改走配方检查");
                continue;
            }
            assertCrafts(context, recipe, item);
            assertUnlocks(context, recipe);
        }
        context.succeed();
    }

    @GameTest
    public void ghostMarketGoodsAreTaggedForTheTempleFair(GameTestHelper context) {
        // 鬼市货不合成，只经 Story 庙会鬼市的独有货标签上摊；标签由 Gear 自己的数据包补进去。
        TagKey<Item> wares = TagKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath("meridian_story", "ghost_market/temple_wares"));
        for (String id : GHOST_MARKET) {
            var item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(NAMESPACE, id));
            var stack = new ItemStack(item);
            context.assertTrue(!stack.isEmpty() && stack.is(wares), id + " 没进庙会鬼市的货单标签");
        }
        context.succeed();
    }

    @GameTest
    public void postSmithyArmourTagsHoldOnePieceEach(GameTestHelper context) {
        // 驿站铁匠铺的货单按标签定价，一个标签一件；标签名和价钱在 Merchants 的 weaponsmith.json。
        Map<String, String> shelf = Map.ofEntries(
                Map.entry("escort/head", "biao_mao"),
                Map.entry("escort/body", "biao_hao_kan"),
                Map.entry("escort/arms", "biao_hu_wan"),
                Map.entry("escort/legs", "biao_bang_tui"),
                Map.entry("hide/head", "pi_jia_kui"),
                Map.entry("hide/body", "pi_jia_shen"),
                Map.entry("hide/arms", "pi_jia_bi"),
                Map.entry("hide/legs", "pi_jia_tui"),
                Map.entry("iron/arms", "tie_bi_jia"),
                Map.entry("iron/legs", "feng_tie_ma_bu_chen"));
        shelf.forEach((path, id) -> {
            TagKey<Item> tag = TagKey.create(Registries.ITEM,
                    Identifier.fromNamespaceAndPath("meridian_merchants", "wares/armour/" + path));
            Set<Identifier> goods = BuiltInRegistries.ITEM.stream()
                    .filter(item -> item.builtInRegistryHolder().is(tag))
                    .map(BuiltInRegistries.ITEM::getKey)
                    .collect(Collectors.toSet());
            context.assertTrue(goods.equals(Set.of(Identifier.fromNamespaceAndPath(NAMESPACE, id))),
                    path + " 应只有 " + id + "，实际 " + goods);
        });
        context.succeed();
    }

    @GameTest
    public void ghostMarketGoodsJoinOnlyEnchantableVanillaTags(GameTestHelper context) {
        // 原版标签里只许进 enchantable/*：能附魔是本来就要的；别的原版标签会被按标签发货的系统（类人出生兵器、
        // 随机穿戴）当成寻常货抽出去，鬼市独有货就从鬼市以外出来了（orch 12-09 21:59）。
        for (String id : GHOST_MARKET) {
            Set<String> vanilla = vanillaTags(id);
            context.assertTrue(vanilla.stream().allMatch(tag -> tag.startsWith("enchantable/")),
                    id + " 进了能被当货源抽的原版标签：" + vanilla);
            String iron = GHOST_IRON.get(id);
            Set<String> expected = iron == null ? Set.of() : vanillaTags(iron);
            context.assertTrue(iron == null || !expected.isEmpty(), iron + " 不能附魔，对照失效");
            context.assertTrue(vanilla.equals(expected), id + " 的附魔标签 " + vanilla + " 应与 " + iron + " 相同：" + expected);
        }
        context.succeed();
    }

    private static Set<String> vanillaTags(String id) {
        // 物品所在的 minecraft 命名空间标签，只留路径。
        var item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(NAMESPACE, id));
        return item.builtInRegistryHolder().tags()
                .map(TagKey::location)
                .filter(tag -> tag.getNamespace().equals(Identifier.DEFAULT_NAMESPACE))
                .map(Identifier::getPath)
                .collect(Collectors.toSet());
    }

    private static List<Identifier> items() {
        // 本附属登记的全部穿搭。
        List<Identifier> items = new ArrayList<>();
        for (Identifier id : BuiltInRegistries.ITEM.keySet()) {
            if (id.getNamespace().equals(NAMESPACE)) {
                items.add(id);
            }
        }
        return items;
    }

    private static void assertCrafts(GameTestHelper context, ResourceKey<Recipe<?>> recipe, Identifier item) {
        // 用配方自己每格的第一种材料摆满工作台：原版选中的必须是这份配方，不能被原版配方抢走。
        var level = context.getLevel();
        var manager = level.getServer().getRecipeManager();
        RecipeHolder<?> declared = manager.byKey(recipe).orElseThrow(() -> new IllegalStateException("没有配方：" + item));
        CraftingInput grid = grid(declared.value());
        RecipeHolder<CraftingRecipe> chosen = manager.getRecipeFor(RecipeType.CRAFTING, grid, level)
                .orElseThrow(() -> new IllegalStateException("工作台摆好料也合不出：" + item));
        context.assertTrue(chosen.id().equals(recipe), item + " 的料被别的配方选中：" + chosen.id());
        ItemStack result = chosen.value().assemble(grid);
        context.assertTrue(BuiltInRegistries.ITEM.getKey(result.getItem()).equals(item), item + " 合出了 " + result);
    }

    private static CraftingInput grid(Recipe<?> recipe) {
        // 有序配方照原形状摆；无序配方把各样材料依次排进三乘三格子。
        if (recipe instanceof ShapedRecipe shaped) {
            List<ItemStack> slots = shaped.getIngredients().stream()
                    .map(ingredient -> ingredient.map(GearRecipeGameTest::firstItem).orElse(ItemStack.EMPTY))
                    .toList();
            return CraftingInput.of(shaped.getWidth(), shaped.getHeight(), slots);
        }
        List<ItemStack> slots = new ArrayList<>(recipe.placementInfo().ingredients().stream()
                .map(GearRecipeGameTest::firstItem).toList());
        while (slots.size() < GRID_SIDE * GRID_SIDE) {
            slots.add(ItemStack.EMPTY);
        }
        return CraftingInput.of(GRID_SIDE, GRID_SIDE, slots);
    }

    private static ItemStack firstItem(Ingredient ingredient) {
        // 标签材料取标签里的第一种，比如任意羊毛取白色羊毛。
        Holder<Item> item = ingredient.items().findFirst().orElseThrow(() -> new IllegalStateException("空材料"));
        return new ItemStack(item);
    }

    private static void assertUnlocks(GameTestHelper context, ResourceKey<Recipe<?>> recipe) {
        // 照原版 recipes/ 进度：一个从没见过这份配方的新玩家，背包里进了主材料就解锁。
        MinecraftServer server = context.getLevel().getServer();
        Identifier id = recipe.identifier();
        AdvancementHolder advancement = server.getAdvancements().get(id.withPrefix(ADVANCEMENT_FOLDER));
        context.assertTrue(advancement != null, "没有解锁进度：" + id);
        context.assertTrue(advancement.value().rewards().recipes().contains(recipe), id + " 的进度不发这份配方");
        ServerPlayer player = context.makeMockServerPlayerInLevel();
        try {
            context.assertTrue(!player.getRecipeBook().contains(recipe), "新玩家一开始就有配方：" + id);
            player.getInventory().add(new ItemStack(mainMaterial(advancement)));
            player.inventoryMenu.broadcastChanges();
            context.assertTrue(player.getRecipeBook().contains(recipe), "拿到主材料后配方书里没有：" + id);
        } finally {
            server.getPlayerList().remove(player);
        }
    }

    private static Holder<Item> mainMaterial(AdvancementHolder advancement) {
        // 解锁进度里「背包进了某物」那一条写的材料。
        for (Criterion<?> criterion : advancement.value().criteria().values()) {
            if (criterion.trigger() == CriteriaTriggers.INVENTORY_CHANGED) {
                var instance = (InventoryChangeTrigger.TriggerInstance) criterion.triggerInstance();
                return instance.items().getFirst().items().orElseThrow().get(0);
            }
        }
        throw new IllegalStateException("解锁进度没有写主材料：" + advancement.id());
    }
}
