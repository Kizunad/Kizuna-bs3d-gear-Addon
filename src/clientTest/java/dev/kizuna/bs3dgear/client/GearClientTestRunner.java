package dev.kizuna.bs3dgear.client;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import dev.kizuna.backpack3d.item.WearableItems;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.Mount;
import dev.kizuna.backpack3d.protocol.pb.VolumeProtocol.WornModel;
import dev.kizuna.bs3d.vanilla.client.PlayerInventoryRows;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

public final class GearClientTestRunner implements ClientModInitializer {
    private static final int READY_FRAMES = 5;
    // 背包和快捷栏场景：物品由内置服务端放进背包再同步下来，画面摆对以后再等这些 tick 才截。
    private static final int INVENTORY_READY_TICKS = 40;
    // 等得久就隔这些 tick 打一行还差什么，超时前就能从日志看出卡在哪。
    private static final int WAIT_LOG_TICKS = 100;
    // JUnit 里的 PA 动画探针靠本地动画时钟淡入；重载刚完客户端还停在暂停态时时钟不走，前后两帧会一样。
    private static final int UNPAUSED_TICKS = 5;
    // 掉落物和展示框：在玩家头顶搭一块石台，装备每行 5 件摆开；掉落物会自转，拍几张免得正好都是侧边。
    private static final int STAGE_HEIGHT = 30;
    private static final int STAGE_COLUMNS = 5;
    private static final int STAGE_HALF = 6;
    private static final int STAGE_DEPTH = 8;
    private static final int STAGE_WALL = 7;
    private static final int DROP_SHOTS = 3;
    private static final int VIEWS = 3;
    private static final int EXPECTED_TESTS = 10;
    // 进世界和重载限 180 秒；截图阶段另起计时，按场景数给（每张约 6 秒，留足余量），加件不会再撑爆总时限。
    private static final long LOAD_TIMEOUT_MILLIS = 180_000;
    private static final long SCENE_BASE_MILLIS = 60_000;
    private static final long SCENE_MILLIS = 15_000;
    private long timeoutMillis = LOAD_TIMEOUT_MILLIS;
    private GearPreview preview;
    private int index;
    private int sceneTicks;
    private int settledTicks;
    private int unpausedTicks;
    private boolean capturing;
    private volatile boolean captured;
    private long started;
    private boolean finished;
    private CompletableFuture<Void> reload;
    private WearModels.Loaded beforeReload;
    private List<Scene> scenes;
    /** 石台上站人的那一格（镜头在它的正上方或往墙那边挪几格），第一次用到时定下来。 */
    private BlockPos stage;

    @Override
    public void onInitializeClient() {
        if (Boolean.getBoolean("gear.test.equipment")) {
            new ModelEquipmentClientProbe().register();
            return;
        }
        if (Boolean.getBoolean("gear.test.attire")) {
            new AttireFilm().register();
            return;
        }
        PictureInPictureRendererRegistry.register(context -> new GearPreview.Renderer());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                tick(client);
            } catch (Exception failure) {
                throw new IllegalStateException("穿搭客户端验收失败", failure);
            }
        });
    }

    private void tick(Minecraft client) throws IOException {
        if (finished) {
            return;
        }
        if (started == 0) {
            started = System.currentTimeMillis();
        }
        if (System.currentTimeMillis() - started > timeoutMillis) {
            var scene = preview == null ? null : scenes.get(index);
            throw new IllegalStateException("截图验收超时：" + (scene == null ? "启动或资源重载" : scene.name())
                    + (scene != null && scene.hud() != null ? "（" + hudMismatch(client, scene) + "）" : ""));
        }
        if (preview == null) {
            if (client.level == null || client.player == null || client.gui.overlay() != null) {
                return;
            }
            if (!reloadReady(client) || !unpaused(client)) {
                return;
            }
            runTests(client);
            scenes = scenes();
            started = System.currentTimeMillis();
            timeoutMillis = SCENE_BASE_MILLIS + SCENE_MILLIS * scenes.size();
            showNext(client);
        } else if (captured) {
            captured = false;
            capturing = false;
            index++;
            showNext(client);
        } else if (!capturing && ready(client)) {
            capture(client);
        }
    }

    private boolean ready(Minecraft client) {
        var scene = scenes.get(index);
        if (scene.hud() == null) {
            return preview.frames() >= READY_FRAMES;
        }
        sceneTicks++;
        var mismatch = hudMismatch(client, scene);
        if (mismatch != null) {
            settledTicks = 0;
            if (sceneTicks % WAIT_LOG_TICKS == 0) {
                System.out.println("[GearClientTestRunner] " + scene.name() + " 还没摆好：" + mismatch);
            }
            return false;
        }
        return ++settledTicks >= INVENTORY_READY_TICKS;
    }

    /** 背包或快捷栏画面还差什么；摆好了返回 null。等待日志和超时报错都用它。 */
    private static String hudMismatch(Minecraft client, Scene scene) {
        // 创造模式下原版会把背包页换成创造物品栏，必须等客户端收到生存模式再开页。
        if (client.player.hasInfiniteMaterials()) {
            return "客户端还是创造模式";
        }
        if (scene.hud() == Hud.DROPPED || scene.hud() == Hud.FRAMED) {
            return stageMismatch(client, scene.hud());
        }
        var inventory = client.player.getInventory();
        var types = page(scene.page());
        for (int slot = 0; slot < types.size(); slot++) {
            var stack = inventory.getItem(slot);
            if (WearableItems.definition(stack) != types.get(slot)) {
                return "第 " + slot + " 格应为 " + types.get(slot).id() + "，实为 " + stack;
            }
        }
        var screen = client.gui.screen();
        if (scene.hud() == Hud.INVENTORY && !(screen instanceof InventoryScreen)) {
            client.gui.setScreen(new InventoryScreen(client.player));
            return "背包页没开着，当前是 " + screen;
        }
        if (scene.hud() == Hud.HOTBAR && screen != null) {
            client.gui.setScreen(null);
            return "还开着界面 " + screen;
        }
        return null;
    }

    private static String stageMismatch(Minecraft client, Hud hud) {
        if (!client.player.isSpectator()) {
            return "客户端还不是旁观模式";
        }
        if (client.gui.screen() != null) {
            client.gui.setScreen(null);
            return "还开着界面";
        }
        var missing = new HashSet<>(GearClientTest.types());
        for (var entity : client.level.entitiesForRendering()) {
            if (hud == Hud.DROPPED && entity instanceof ItemEntity item) {
                missing.remove(WearableItems.definition(item.getItem()));
            } else if (hud == Hud.FRAMED && entity instanceof ItemFrame frame) {
                missing.remove(WearableItems.definition(frame.getItem()));
            }
        }
        return missing.isEmpty() ? null : "还差 " + missing.size() + " 件，例如 " + missing.iterator().next().id();
    }

    private boolean unpaused(Minecraft client) {
        // 虚拟显示没有窗口焦点，原版会自动弹暂停页；关掉这个选项，并收起已经弹出来的那张。
        client.options.pauseOnLostFocus = false;
        if (client.gui.screen() != null) {
            client.gui.setScreen(null);
        }
        unpausedTicks = client.isPaused() ? 0 : unpausedTicks + 1;
        return unpausedTicks >= UNPAUSED_TICKS;
    }

    private boolean reloadReady(Minecraft client) {
        var type = GearClientTest.types().getFirst();
        if (reload == null) {
            beforeReload = WearModels.find(type);
            reload = client.reloadResourcePacks();
            return false;
        }
        if (!reload.isDone()) {
            return false;
        }
        reload.join();
        var current = WearModels.find(type);
        if (beforeReload == null || current == null || beforeReload.source() == current.source()) {
            throw new IllegalStateException("资源重载后没有切换到新的穿搭模型实例");
        }
        return true;
    }

    private void showNext(Minecraft client) throws IOException {
        if (index == scenes.size()) {
            finished = true;
            Files.writeString(client.gameDirectory.toPath().resolve("result.txt"),
                    "success=true\nclientTests=" + EXPECTED_TESTS + "\nscreenshots=" + index
                            + "\nviews=" + scenes.stream().filter(s -> s.hud() == null).count() * VIEWS
                            + "\nresourceReloads=1\n");
            client.stop();
            return;
        }
        var scene = scenes.get(index);
        // 超时按每一步计：启动加重载算一步，之后每个场景各算一步；软件渲染下单张约 8 秒，总时限会随场景数被吃光。
        started = System.currentTimeMillis();
        if (scene.hud() == Hud.DROPPED || scene.hud() == Hud.FRAMED) {
            showStage(client, scene.hud());
            return;
        }
        if (scene.hud() != null) {
            showInventory(client, scene);
            return;
        }
        preview = new GearPreview(scene.type(), scene.mode(), scene.companions(), scene.alongside());
        client.gui.setScreen(preview);
    }

    /** 照原版盔甲，物品态一律是 2D 图标：这一页的装备按顺序放进背包（前 9 件在快捷栏，第 1 件拿在手上），看背包和手里画的是什么。 */
    private void showInventory(Minecraft client, Scene scene) {
        sceneTicks = 0;
        settledTicks = 0;
        // 先关掉会暂停游戏的预览页，服务端才会继续同步；背包页等模式和物品都到了再由 hudMismatch 打开。
        client.gui.setScreen(null);
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        var types = page(scene.page());
        server.execute(() -> {
            var player = server.getPlayerList().getPlayer(id);
            player.setGameMode(GameType.SURVIVAL);
            player.setInvulnerable(true /* invulnerable */);
            var inventory = player.getInventory();
            inventory.clearContent();
            for (int slot = 0; slot < types.size(); slot++) {
                inventory.setItem(slot, WearableItems.create(types.get(slot).id()));
            }
            player.inventoryMenu.broadcastChanges();
        });
        client.player.getInventory().setSelectedSlot(0);
    }

    /** 全部装备掉在地上，或挂进展示框：旁观模式看，手、身体和快捷栏都不入画，也不会把东西捡走。 */
    private void showStage(Minecraft client, Hud hud) {
        sceneTicks = 0;
        settledTicks = 0;
        client.gui.setScreen(null);
        if (stage == null) {
            stage = client.player.blockPosition().above(STAGE_HEIGHT);
        }
        var floor = stage;
        var server = client.getSingleplayerServer();
        var id = client.player.getUUID();
        server.execute(() -> {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
            var player = server.getPlayerList().getPlayer(id);
            player.setGameMode(GameType.SPECTATOR);
            var level = player.level();
            buildStage(level, floor);
            var types = GearClientTest.types();
            for (int i = 0; i < types.size(); i++) {
                var stack = WearableItems.create(types.get(i).id());
                // 面朝南看，东在左手边：从左到右、从上到下（地上是从远到近）照清单顺序排。
                int x = STAGE_COLUMNS / 2 - i % STAGE_COLUMNS;
                int row = (types.size() - 1) / STAGE_COLUMNS - i / STAGE_COLUMNS;
                if (hud == Hud.FRAMED) {
                    var frame = new ItemFrame(level, floor.offset(x, row, STAGE_WALL - 1), Direction.NORTH);
                    frame.setItem(stack, false /* updateNeighbours */);
                    level.addFreshEntity(frame);
                } else {
                    var item = new ItemEntity(level, floor.getX() + x + 0.5, floor.getY(),
                            floor.getZ() + row + 2.5, stack, 0, 0, 0);
                    item.setNeverPickUp();
                    level.addFreshEntity(item);
                }
            }
            look(player, floor, hud);
        });
    }

    private static void buildStage(ServerLevel level, BlockPos floor) {
        var area = new AABB(floor).inflate(STAGE_HALF + STAGE_DEPTH);
        level.getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
        level.getEntitiesOfClass(ItemFrame.class, area).forEach(ItemFrame::discard);
        for (int x = -STAGE_HALF; x <= STAGE_HALF; x++) {
            for (int z = -2; z <= STAGE_DEPTH; z++) {
                level.setBlockAndUpdate(floor.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
            }
            for (int y = 0; y < STAGE_COLUMNS; y++) {
                level.setBlockAndUpdate(floor.offset(x, y, STAGE_WALL), Blocks.SMOOTH_STONE.defaultBlockState());
            }
        }
    }

    private static void look(ServerPlayer player, BlockPos floor, Hud hud) {
        boolean framed = hud == Hud.FRAMED;
        double z = floor.getZ() + (framed ? 3.0 : 0.5);
        player.teleportTo(player.level(), floor.getX() + 0.5, floor.getY(), z, Set.of(), 0 /* yaw */,
                framed ? -5 : 28 /* pitch */, true /* resetCamera */);
    }

    /** 一页装得下的格数：Pocket 会收走看不见的槽，往里放的东西会被迁走或掉在地上。 */
    private static int pageSize() {
        int size = 0;
        while (size < Inventory.INVENTORY_SIZE && PlayerInventoryRows.visible(size)) {
            size++;
        }
        return size;
    }

    private static List<WearableItems.Definition> page(int page) {
        var types = GearClientTest.types();
        int size = pageSize();
        return types.subList(page * size, Math.min(types.size(), (page + 1) * size));
    }

    private void capture(Minecraft client) {
        capturing = true;
        String name = scenes.get(index).name() + ".png";
        Screenshot.takeScreenshot(client.gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(client.gameDirectory.toPath().resolve(name));
            } catch (IOException failure) {
                throw new IllegalStateException("保存穿搭截图失败", failure);
            }
            captured = true;
        });
    }

    private static void runTests(Minecraft client) throws IOException {
        // 真客户端中显式执行长期测试，失败或空测试集均不能继续产出成功标记。
        var request = LauncherDiscoveryRequestBuilder.request()
                .selectors(DiscoverySelectors.selectClass(GearClientTest.class),
                        DiscoverySelectors.selectClass(GearRuntimeClientTest.class),
                        DiscoverySelectors.selectClass(ContainerPreviewClientTest.class),
                        DiscoverySelectors.selectClass(CapeLayeringClientTest.class)).build();
        var listener = new SummaryGeneratingListener();
        LauncherFactory.create().execute(request, listener);
        var summary = listener.getSummary();
        try (var writer = new PrintWriter(Files.newBufferedWriter(
                client.gameDirectory.toPath().resolve("junit.txt")))) {
            summary.printTo(writer);
            summary.printFailuresTo(writer);
        }
        if (summary.getTestsSucceededCount() != EXPECTED_TESTS || summary.getTotalFailureCount() != 0) {
            throw new IllegalStateException("客户端 JUnit 未通过，查看 junit.txt");
        }
    }

    private static List<Scene> scenes() {
        var scenes = new ArrayList<Scene>();
        var backpack = ContainerPreviewClientTest.worn("bs3d:gu_jia_bei_lou", Mount.TORSO_BACK);
        for (var type : GearClientTest.types()) {
            String name = type.id().getPath();
            for (var mode : GearPreview.PoseMode.values()) {
                scenes.add(new Scene(type, mode, List.of(), List.of(), name + "-" + mode));
                if (name.equals("war_cloak") || name.equals("war_suit") || name.equals("cu_ma_dou_peng")) {
                    scenes.add(new Scene(type, mode, List.of(backpack), List.of(), name + "-backpack-" + mode));
                }
                if (name.equals("feng_tie_ma_bu_chen")) {
                    // 衬的披膊压在铁臂甲护肩里面：同穿一张看肩部是否打架。
                    var guard = GearClientTest.types().stream()
                            .filter(other -> other.id().getPath().equals("tie_bi_jia")).findFirst().orElseThrow();
                    scenes.add(new Scene(type, mode, List.of(), List.of(guard), name + "-with-tie_bi_jia-" + mode));
                }
            }
        }
        // 一页放不下全部装备就分几页拍，每件都要在背包里露面。
        for (int page = 0; page * pageSize() < GearClientTest.types().size(); page++) {
            scenes.add(Scene.of(Hud.INVENTORY, page, "inventory-icons-" + (page + 1)));
        }
        scenes.add(Scene.of(Hud.HOTBAR, 0, "hotbar-hand-icons"));
        for (int shot = 1; shot <= DROP_SHOTS; shot++) {
            scenes.add(Scene.of(Hud.DROPPED, 0, "dropped-icons-" + shot));
        }
        scenes.add(Scene.of(Hud.FRAMED, 0, "framed-icons"));
        return List.copyOf(scenes);
    }

    private enum Hud { INVENTORY, HOTBAR, DROPPED, FRAMED }

    private record Scene(WearableItems.Definition type, GearPreview.PoseMode mode,
            List<WornModel> companions, List<WearableItems.Definition> alongside, String name, Hud hud, int page) {
        Scene(WearableItems.Definition type, GearPreview.PoseMode mode,
                List<WornModel> companions, List<WearableItems.Definition> alongside, String name) {
            this(type, mode, companions, alongside, name, null, 0);
        }

        static Scene of(Hud hud, int page, String name) {
            return new Scene(null, null, List.of(), List.of(), name, hud, page);
        }
    }
}
