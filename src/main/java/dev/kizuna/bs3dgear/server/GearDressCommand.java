package dev.kizuna.bs3dgear.server;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.kizuna.bs3dgear.api.GearDress;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 整身行头的指令（管理员）：{@code /bs3d_gear dress give <玩家> <人>} 把一身放进背包，
 * {@code wear <生物> <人>} 给生物穿上，{@code spawn <人>} 在脚下放一个穿好的假人。
 */
final class GearDressCommand {
    private static final String PERSON = "person";
    private static final String TARGET = "target";

    private GearDressCommand() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
            var give = Commands.literal("give").then(Commands.argument(TARGET, EntityArgument.player())
                    .then(person().executes(GearDressCommand::give)));
            var wear = Commands.literal("wear").then(Commands.argument(TARGET, EntityArgument.entity())
                    .then(person().executes(GearDressCommand::wear)));
            var spawn = Commands.literal("spawn").then(person().executes(GearDressCommand::spawn));
            dispatcher.register(Commands.literal("bs3d_gear")
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("dress").then(give).then(wear).then(spawn)));
        });
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> person() {
        return Commands.argument(PERSON, StringArgumentType.word())
                .suggests((context, builder) -> SharedSuggestionProvider.suggest(GearDress.ids(), builder));
    }

    private static int give(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var player = EntityArgument.getPlayer(context, TARGET);
        return run(context, dress -> dress.stacks().forEach(player.getInventory()::placeItemBackInInventory));
    }

    private static int wear(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var target = EntityArgument.getEntity(context, TARGET);
        return run(context, dress -> {
            if (!(target instanceof LivingEntity living) || target instanceof Player) {
                throw new IllegalArgumentException("只能给生物穿；玩家用 give");
            }
            dress.wear(living);
        });
    }

    private static int spawn(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        return run(context, dress -> DressDummy.spawn(source.getLevel(), source.getPosition(),
                source.getRotation().y, dress));
    }

    private static int run(CommandContext<CommandSourceStack> context, Consumer<GearDress> action) {
        var source = context.getSource();
        try {
            var dress = GearDress.get(StringArgumentType.getString(context, PERSON));
            action.accept(dress);
            source.sendSuccess(() -> Component.translatable("commands.bs3d_gear.dress", dress.title(),
                    dress.items().size()), false /* allowLogging */);
            return dress.items().size();
        } catch (IllegalArgumentException refused) {
            source.sendFailure(Component.literal(refused.getMessage()));
            return 0;
        }
    }
}
