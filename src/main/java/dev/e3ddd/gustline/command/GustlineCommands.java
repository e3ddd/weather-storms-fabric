package dev.e3ddd.gustline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import dev.e3ddd.gustline.entity.MeteoriteEntity;
import dev.e3ddd.gustline.entity.TwisterEntity;
import dev.e3ddd.gustline.storm.StormField;
import dev.e3ddd.gustline.storm.StormKind;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.Locale;

public final class GustlineCommands {
	private GustlineCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("gustline")
						.requires(source -> source.hasPermission(2))
						.then(Commands.literal("status").executes(GustlineCommands::status))
						.then(Commands.literal("rain").executes(context -> spawnCell(context.getSource(), StormKind.RAIN)))
						.then(Commands.literal("thunder").executes(context -> spawnCell(context.getSource(), StormKind.THUNDER)))
						.then(Commands.literal("twister")
								.executes(context -> twister(context.getSource(), 0))
								.then(Commands.argument("size", IntegerArgumentType.integer(1, 10))
										.executes(context -> twister(context.getSource(), IntegerArgumentType.getInteger(context, "size")))))
						.then(Commands.literal("meteor")
								.executes(context -> meteor(context.getSource(), 0))
								.then(Commands.argument("size", IntegerArgumentType.integer(1, 20))
										.executes(context -> meteor(context.getSource(), IntegerArgumentType.getInteger(context, "size")))))
						.then(Commands.literal("clear").executes(GustlineCommands::clear))
		));
	}

	private static int status(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
		ServerLevel level = context.getSource().getLevel();
		StormField field = StormField.get(level);
		context.getSource().sendSuccess(() -> Component.translatable(
				"gustline.command.status",
				field.cells().size(),
				String.format(Locale.ROOT, "%.2f", field.windX()),
				String.format(Locale.ROOT, "%.2f", field.windZ())
		), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int spawnCell(CommandSourceStack source, StormKind kind) {
		ServerLevel level = source.getLevel();
		var position = source.getPosition();
		int life = kind == StormKind.THUNDER ? 20 * 180 : 20 * 150;
		StormField.get(level).spawnCell(level, position.x, position.z, kind, life, 48.0f);
		String key = kind == StormKind.THUNDER ? "gustline.command.thunder" : "gustline.command.rain";
		source.sendSuccess(() -> Component.translatable(key), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int twister(CommandSourceStack source, int size) {
		ServerLevel level = source.getLevel();
		var position = source.getPosition();
		TwisterEntity twister = size <= 0
				? StormField.get(level).spawnTwister(level, position.x, position.z)
				: StormField.get(level).spawnTwister(level, position.x, position.z, size);
		if (twister == null) {
			source.sendFailure(Component.translatable("gustline.command.twister_failed"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("gustline.command.twister_sized", twister.getSize()), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int meteor(CommandSourceStack source, int size) {
		ServerLevel level = source.getLevel();
		var position = source.getPosition();
		MeteoriteEntity meteorite = size <= 0
				? StormField.get(level).spawnMeteorite(level, position.x, position.z)
				: StormField.get(level).spawnMeteorite(level, position.x, position.z, size);
		if (meteorite == null) {
			source.sendFailure(Component.translatable("gustline.command.meteor_failed"));
			return 0;
		}
		source.sendSuccess(() -> Component.translatable("gustline.command.meteor_sized", meteorite.getSize()), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int clear(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
		CommandSourceStack source = context.getSource();
		int removed = StormField.get(source.getLevel()).clear(source.getLevel());
		source.sendSuccess(() -> Component.translatable("gustline.command.clear", removed), true);
		return Command.SINGLE_SUCCESS;
	}
}
