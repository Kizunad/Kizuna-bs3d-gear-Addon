package dev.kizuna.bs3dgear.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.kizuna.backpack3d.api.NpcEquipment;
import dev.kizuna.bs3dgear.api.GearDress;
import dev.kizuna.bs3dgear.server.DressDummy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.entity.ClientMannequin;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * 行头实拍：世界里放一个穿好一身的假人，镜头绕一圈，再跟着它走一段；末尾拍大合影、玩家自己戴狐面，再翻一遍三页图鉴。
 * 每段的帧存在 attire/<段>/，由外面的脚本拼成 mp4。人物整身自动各拍一段，散件的一套在 SAMPLES 里加一行。
 * -PgearAttireScenes=段名,段名 只拍这几段；大合影照样站全部的人。写 guides 就只翻图鉴。
 */
final class AttireFilm {
    /** 一段：名字、一身（人物 ID 或逐件列出）、脸用谁的皮肤（空就是配套的那张）。 */
    private record Scene(String name, String person, List<String> items, String face) {
        static Scene person(String id) {
            return new Scene(id, id, List.of(), "");
        }

        static Scene pieces(String name, String... items) {
            return new Scene(name, "", List.of(items), "");
        }

        GearDress dress() {
            if (!person.isEmpty()) {
                return GearDress.get(person);
            }
            return new GearDress(name, items.stream().map(id -> Identifier.fromNamespaceAndPath("bs3d_gear", id))
                    .toList(), null);
        }

        Identifier skin() {
            return face.isEmpty() ? dress().skin() : GearDress.get(face).skin();
        }
    }

    private static final List<Scene> SAMPLES = List.of(
            Scene.pieces("hu_mian", "hu_mian"),
            Scene.person("inn_waiter"),
            Scene.person("market_warden"),
            new Scene("inn_waiter_other_face", "inn_waiter", List.of(), "market_warden"),
            Scene.pieces("shan_wen", "shan_wen_kui", "shan_wen_shen", "shan_wen_bi", "shan_wen_qun"),
            Scene.pieces("bu_kuai", "bu_kuai_mao", "bu_kuai_fu", "bu_kuai_yao_pai", "bu_kuai_xue"),
            Scene.pieces("ye_xing", "ye_xing_jin", "ye_xing_yi", "ye_xing_chan_wan", "ye_xing_xie"),
            Scene.pieces("silver_crown", "yin_guan", "yin_ban_mian", "chang_shan", "he_chang"),
            Scene.pieces("pointed_hat", "jian_li", "wei_bo", "jin_zhuang_shang", "jin_zhuang_ku", "jiu_hu_lu"),
            Scene.pieces("rain_gear", "ruo_li", "suo_yi", "bang_tui", "cao_xie"),
            Scene.pieces("hairpin_veil", "bu_yao", "mian_sha", "ru_qun"),
            Scene.pieces("jade_crown", "yu_guan", "dao_pao"),
            Scene.pieces("wood_hairpin", "mu_zan", "chang_shan"),
            Scene.pieces("ghost_mask", "gui_mian"),
            Scene.pieces("nuo_mask", "nuo_mian"),
            Scene.pieces("iron_mask", "tie_mian"),
            Scene.pieces("bracers", "hu_wan", "xuan_duan_gua"),
            Scene.pieces("waist_token", "yao_pai", "jin_zhuang_shang", "jin_zhuang_ku", "pi_xue"),
            Scene.pieces("snow_goggles", "xue_jing", "ying_jia", "jin_zhuang_shang", "jin_zhuang_ku", "pi_xue"),
            Scene.pieces("flower_crown", "ye_hua_guan", "ying_luo", "jin_bu", "ru_qun"),
            Scene.pieces("silver_lock", "chang_ming_suo", "yin_ling_zhuo", "huai_ling", "jin_zhuang_shang",
                    "jin_zhuang_ku", "cao_xie"));
    /** 样板在前，行头表里其余的人跟在后面，新灌进来的人自动有一段。 */
    private static final List<Scene> SCENES = Stream.concat(SAMPLES.stream(), GearDress.ids().stream()
            .filter(id -> SAMPLES.stream().noneMatch(scene -> scene.person().equals(id))).map(Scene::person)).toList();
    private static final Set<String> ONLY = Set.of(System.getProperty("gear.test.attire.scenes", "").split(","));
    private static final List<Scene> FILMED = ONLY.contains("") ? SCENES
            : SCENES.stream().filter(scene -> ONLY.contains(scene.name())).toList();
    /** 放慢到每秒 5 刻，给衣物和皮肤的同步留时间；帧是每刻当场重画的，不靠它保证不跳。 */
    private static final String SLOW = "tick rate 5";
    private static final int SETTLE_TICKS = 15;
    /** 站稳以后衣物、皮肤或地板还没到齐，最多再等这么多刻。 */
    private static final int READY_TICKS = 300;
    private static final int ORBIT_FRAMES = 48;
    private static final int WALK_FRAMES = 40;
    private static final int TURN_TICKS = 8;
    private static final int WEARER_FRAMES = 6;
    private static final List<String> GUIDES = List.of("armor_guide", "outfit_guide", "attire_guide");
    /** 每次往下翻一屏，留这么多像素和上一屏重叠，免得有一条正好卡在两张中间。 */
    private static final int GUIDE_OVERLAP_PIXELS = 40;
    private static final double WALK_STEP = 0.11;
    private static final double DISTANCE = 3.2;
    private static final double EYE = 1.62;
    private static final double CAMERA_HEIGHT = 1.15;
    private static final double SPACING = 1.4;
    private static final int COLUMNS = 7;
    private static final double ROW_SPACING = 1.8;
    private static final int STAGE_HEIGHT = 40;
    private static final int STAGE_HALF = 14;
    private static final float WALK_YAW = -90;
    private static final long TIMEOUT_MILLIS = 3_000_000;
    private final Path output = Minecraft.getInstance().gameDirectory.toPath().resolve("attire");
    private Vec3 stage;
    private volatile Mannequin actor;
    private int waited;
    private long started;
    private int scene = ONLY.equals(Set.of("guides")) ? FILMED.size() + 2 : 0;
    private int frame = -SETTLE_TICKS;
    private boolean finished;

    void register() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client) {
        if (finished || client.player == null || client.level == null || client.gui.overlay() != null) {
            return;
        }
        if (stage == null) {
            prepare(client);
            return;
        }
        if (System.currentTimeMillis() - started > TIMEOUT_MILLIS) {
            throw new IllegalStateException("行头实拍超时，停在第 " + scene + " 段第 " + frame + " 帧");
        }
        int guide = scene - FILMED.size() - 2;
        if (guide >= 0) {
            guide(client, guide);
            frame++;
            return;
        }
        client.gui.setScreen(null);
        // frame 小于 0 是等新一段站稳；从 0 起每刻摆好镜头当场画一帧存下来。
        if (scene < FILMED.size()) {
            film(client);
        } else if (scene == FILMED.size()) {
            lineUp(client);
        } else {
            wearer(client);
        }
        frame++;
    }

    private void prepare(Minecraft client) {
        started = System.currentTimeMillis();
        client.options.pauseOnLostFocus = false;
        client.options.fov().set(50);
        if (!client.gui.hud.isHidden()) {
            client.gui.hud.toggle();
        }
        var floor = client.player.blockPosition().above(STAGE_HEIGHT);
        stage = Vec3.atBottomCenterOf(floor);
        var id = client.player.getUUID();
        server(client, server -> {
            for (String command : List.of(SLOW, "time set noon", "weather clear", "gamerule advance_time false")) {
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
            }
            var player = server.getPlayerList().getPlayer(id);
            player.setGameMode(GameType.SPECTATOR);
            var level = player.level();
            for (var cell : BlockPos.betweenClosed(floor.offset(-STAGE_HALF, -1, -STAGE_HALF),
                    floor.offset(STAGE_HALF, -1, STAGE_HALF))) {
                level.setBlockAndUpdate(cell, Blocks.SPRUCE_PLANKS.defaultBlockState());
            }
            player.teleportTo(level, stage.x, stage.y, stage.z - DISTANCE, Set.of(), 0, 0, true /* resetCamera */);
            replace(server, 0);
        });
    }

    /** 换下一段的假人；服务端线程调。 */
    private void replace(MinecraftServer server, int next) {
        if (actor != null) {
            actor.discard();
            actor = null;
        }
        if (next < FILMED.size()) {
            var level = server.getPlayerList().getPlayers().getFirst().level();
            actor = DressDummy.spawn(level, stage, 0, FILMED.get(next).dress(), FILMED.get(next).skin());
        }
    }

    private void film(Minecraft client) {
        if (frame < 0) {
            aim(client, stage, 0);
            if (frame == -1) {
                hold(missing(client));
            }
        } else if (frame < ORBIT_FRAMES) {
            aim(client, stage, 360.0 * frame / ORBIT_FRAMES);
            shoot(client);
        } else if (frame < ORBIT_FRAMES + TURN_TICKS) {
            // 走路只在客户端挪：和帧一一对应，服务端卡不卡都是匀速。先退到起点转好身，这几刻不拍。
            walk(client, 0);
            aim(client, stage, 0);
        } else if (frame < ORBIT_FRAMES + TURN_TICKS + WALK_FRAMES) {
            // 镜头跟着人平移，从侧面看迈步；人在哪就对准哪，插值慢几刻也不会偏出画面。
            aim(client, walk(client, frame - ORBIT_FRAMES - TURN_TICKS), 0);
            shoot(client);
        } else {
            advance();
            int next = scene;
            server(client, server -> replace(server, next));
        }
    }

    /** 挪一步，返回人现在画在哪。 */
    private Vec3 walk(Minecraft client, int step) {
        var shown = (LivingEntity) client.level.getEntity(actor.getId());
        shown.moveOrInterpolateTo(stage.add((step - WALK_FRAMES / 2.0) * WALK_STEP, 0, 0), WALK_YAW, 0);
        shown.setYHeadRot(WALK_YAW);
        return shown.position();
    }

    /** 还缺什么就停在这一刻等，等太久算失败，别拍一段光身子或默认脸。 */
    private void hold(String missing) {
        if (missing.isEmpty()) {
            waited = 0;
            return;
        }
        frame--;
        if (++waited > READY_TICKS) {
            throw new IllegalStateException("第 " + scene + " 段等不齐：" + missing);
        }
    }

    private String missing(Minecraft client) {
        if (!client.levelRenderer.hasRenderedAllSections()) {
            return "地板";
        }
        var current = FILMED.get(scene);
        var dummy = actor;
        var shown = dummy == null ? null : client.level.getEntity(dummy.getId());
        return shown instanceof ClientMannequin mannequin ? missing(mannequin, current) : current.name() + " 的假人";
    }

    private static String missing(ClientMannequin mannequin, Scene wanted) {
        var shown = NpcEquipment.appearance(mannequin);
        long pieces = shown == null ? 0 : shown.models().stream().map(model -> model.getItemType()).distinct().count();
        if (pieces != wanted.dress().items().size()) {
            return wanted.name() + " 该看见 " + wanted.dress().items().size() + " 件，实有 " + pieces;
        }
        var skin = mannequin.getSkin().body().texturePath();
        return wanted.skin() == null || wanted.skin().equals(skin) ? "" : wanted.name() + " 的皮肤，现在是 " + skin;
    }

    private void lineUp(Minecraft client) {
        if (frame == -SETTLE_TICKS) {
            server(client, server -> {
                var level = server.getPlayerList().getPlayers().getFirst().level();
                for (int index = 0; index < SCENES.size(); index++) {
                    // 几排站开，前后错半个身位，镜头抬高往下看。
                    int row = index / COLUMNS;
                    double x = (index % COLUMNS - (COLUMNS - 1) / 2.0 + row % 2 * 0.5) * SPACING;
                    DressDummy.spawn(level, stage.add(x, 0, row * ROW_SPACING), 180, SCENES.get(index).dress(),
                            SCENES.get(index).skin());
                }
            });
        }
        place(client, stage.add(0, 5, -8), 0, 22);
        if (frame == -1) {
            var dummies = client.level.getEntitiesOfClass(ClientMannequin.class,
                    client.player.getBoundingBox().inflate(STAGE_HALF * 2));
            hold(dummies.size() < SCENES.size() ? "合影只到了 " + dummies.size() + " 人" : dummies.stream()
                    .filter(dummy -> NpcEquipment.appearance(dummy) == null).map(dummy -> "合影有人没穿上")
                    .findFirst().orElse(""));
        } else if (frame == 0) {
            shoot(client);
        } else if (frame == 1) {
            advance();
            server(client, server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                player.level().getEntitiesOfClass(Mannequin.class, player.getBoundingBox().inflate(STAGE_HALF * 2))
                        .forEach(Mannequin::discard);
                player.setGameMode(GameType.CREATIVE);
                player.teleportTo(player.level(), stage.x, stage.y, stage.z, Set.of(), 0, 0, true /* resetCamera */);
            });
            EquipmentProbeInventory.wear(List.of("bs3d_gear:hu_mian"));
        }
    }

    /** 玩家自己穿：第一帧从正面看，第二帧从背后看。 */
    private void wearer(Minecraft client) {
        client.options.setCameraType(frame < 1 ? CameraType.THIRD_PERSON_FRONT : CameraType.THIRD_PERSON_BACK);
        if (frame >= 0 && frame < WEARER_FRAMES) {
            shoot(client);
        } else if (frame == WEARER_FRAMES) {
            advance();
        }
    }

    /** 逐页打开图鉴，从头到尾一屏一屏往下翻着拍。 */
    private void guide(Minecraft client, int page) {
        if (page == GUIDES.size()) {
            // 截图是异步存的，等站稳那几刻过完再退出。
            if (frame == 0) {
                finish(client);
            }
            return;
        }
        if (frame == -SETTLE_TICKS) {
            var key = ResourceKey.create(Registries.DIALOG, Identifier.parse("bs3d_gear:" + GUIDES.get(page)));
            server(client, server -> server.getPlayerList().getPlayers().getFirst()
                    .openDialog(server.registryAccess().lookupOrThrow(Registries.DIALOG).getOrThrow(key)));
        } else if (frame == -1) {
            hold(client.gui.screen() instanceof DialogScreen<?> ? "" : "图鉴页 " + GUIDES.get(page));
        } else if (frame >= 0) {
            shoot(client);
            var body = client.gui.screen().children().stream().filter(AbstractScrollArea.class::isInstance)
                    .map(AbstractScrollArea.class::cast).findFirst().orElseThrow();
            if (body.scrollAmount() < body.maxScrollAmount()) {
                body.setScrollAmount(body.scrollAmount() + body.getHeight() - GUIDE_OVERLAP_PIXELS);
            } else {
                client.gui.setScreen(null);
                advance();
            }
        }
    }

    private void advance() {
        scene++;
        frame = -SETTLE_TICKS - 1;
    }

    /** 镜头绕人转：0 度在正面；假人面朝 +Z。 */
    private static void aim(Minecraft client, Vec3 target, double degrees) {
        double angle = Math.toRadians(degrees);
        var from = target.add(Math.sin(angle) * DISTANCE, CAMERA_HEIGHT, Math.cos(angle) * DISTANCE);
        place(client, from, (float) (180 - degrees), 3);
    }

    private static void place(Minecraft client, Vec3 eye, float yaw, float pitch) {
        client.player.snapTo(eye.x, eye.y - EYE, eye.z, yaw, pitch);
        client.player.setYHeadRot(yaw);
    }

    /** 当场把画面重画一遍再存，一刻一帧；等游戏自己画的话，卡的时候几刻会挤在同一帧里。 */
    private void shoot(Minecraft client) {
        var folders = new ArrayList<>(FILMED.stream().map(Scene::name).toList());
        folders.addAll(List.of("line_up", "player"));
        folders.addAll(GUIDES);
        int number = frame < ORBIT_FRAMES ? frame : frame - TURN_TICKS;
        var file = output.resolve(folders.get(scene)).resolve(String.format(Locale.ROOT, "%03d.png", number));
        var renderer = client.gameRenderer;
        renderer.update(DeltaTracker.ONE);
        renderer.extract(DeltaTracker.ONE, true /* renderLevel */);
        renderer.render(DeltaTracker.ONE, true /* renderLevel */);
        RenderSystem.getDevice().createCommandEncoder().submit();
        Screenshot.takeScreenshot(renderer.mainRenderTarget(), image -> save(image, file));
    }

    private static void save(NativeImage image, Path file) {
        try (image) {
            Files.createDirectories(file.getParent());
            image.writeToFile(file);
        } catch (IOException failure) {
            throw new UncheckedIOException("保存行头实拍失败", failure);
        }
    }

    private void finish(Minecraft client) {
        finished = true;
        try {
            Files.writeString(client.gameDirectory.toPath().resolve("result.txt"),
                    "success=true\nattireScenes=" + FILMED.size() + "\n");
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
        client.stop();
    }

    private static void server(Minecraft client, Consumer<MinecraftServer> action) {
        var server = client.getSingleplayerServer();
        server.execute(() -> action.accept(server));
    }
}
