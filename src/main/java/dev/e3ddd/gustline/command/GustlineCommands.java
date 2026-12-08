package dev.e3ddd.gustline.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.e3ddd.gustline.entity.MeteoriteEntity;
import dev.e3ddd.gustline.entity.TwisterEntity;
import dev.e3ddd.gustline.storm.StormField;
import dev.e3ddd.gustline.storm.StormKind;
import dev.e3ddd.gustline.storm.WindDamage;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.Locale;

public final class GustlineCommands {
	private static final SuggestionProvider<CommandSourceStack> STRENGTH_SUGGESTIONS = (context, builder) ->
			SharedSuggestionProvider.suggest(new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "10"}, builder);

	private GustlineCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
				Commands.literal("gustline")
						.requires(source -> source.hasPermission(2))
						.then(Commands.literal("status").executes(GustlineCommands::status))
						.then(Commands.literal("rain").executes(context -> spawnCell(context.getSource(), StormKind.RAIN, 0)))
						.then(Commands.literal("thunder").executes(context -> spawnCell(context.getSource(), StormKind.THUNDER, 0)))
						.then(severe("blizzard", StormKind.BLIZZARD))
						.then(severe("sandstorm", StormKind.SANDSTORM))
						.then(severe("windstorm", StormKind.WINDSTORM))
						.then(Commands.literal("wind")
								.then(Commands.argument("strength", IntegerArgumentType.integer(1, 10))
										.suggests(STRENGTH_SUGGESTIONS)
										.executes(context -> wind(context.getSource(), IntegerArgumentType.getInteger(context, "strength")))))
						.then(Commands.literal("twister")
								.executes(context -> twister(context.getSource(), 0))
								.then(Commands.argument("size", IntegerArgumentType.integer(1, 10))
										.suggests(STRENGTH_SUGGESTIONS)
										.executes(context -> twister(context.getSource(), IntegerArgumentType.getInteger(context, "size")))))
						.then(Commands.literal("meteor")
								.executes(context -> meteor(context.getSource(), 0))
								.then(Commands.argument("size", IntegerArgumentType.integer(1, 20))
										.executes(context -> meteor(context.getSource(), IntegerArgumentType.getInteger(context, "size")))))
						.then(Commands.literal("clear").executes(GustlineCommands::clear))
						.then(Commands.literal("inspect")
								.executes(context -> inspectLook(context.getSource()))
								.then(Commands.argument("pos", BlockPosArgument.blockPos())
										.executes(context -> inspectPos(
												context.getSource(),
												BlockPosArgument.getLoadedBlockPos(context, "pos")
										))))
		));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> severe(String name, StormKind kind) {
		return Commands.literal(name)
				.executes(context -> spawnCell(context.getSource(), kind, 0))
				.then(Commands.argument("strength", IntegerArgumentType.integer(1, 10))
						.suggests(STRENGTH_SUGGESTIONS)
						.executes(context -> spawnCell(
								context.getSource(),
								kind,
								IntegerArgumentType.getInteger(context, "strength")
						)));
	}

	private static int status(com.mojang.brigadier.context.CommandContext<CommandSourceStack> context) {
		ServerLevel level = context.getSource().getLevel();
		StormField field = StormField.get(level);
		context.getSource().sendSuccess(() -> Component.translatable(
				"gustline.command.status",
				field.cells().size(),
				String.format(Locale.ROOT, "%.2f", field.windX()),
				String.format(Locale.ROOT, "%.2f", field.windZ())
		).append(Component.literal(String.format(Locale.ROOT, " | wind %d/10 gust %.2f speed %.1f",
				field.windStrength(), field.gustIntensity(), field.estimatedWindSpeed()))), false);
		return Command.SINGLE_SUCCESS;
	}

	private static int wind(CommandSourceStack source, int strength) {
		StormField field = StormField.get(source.getLevel());
		field.setWindStrength(strength);
		source.sendSuccess(() -> Component.translatable("gustline.command.wind", strength), true);
		return Command.SINGLE_SUCCESS;
	}

	private static int spawnCell(CommandSourceStack source, StormKind kind, int strengthArg) {
		ServerLevel level = source.getLevel();
		var position = source.getPosition();
		int life = kind == StormKind.THUNDER || kind.isSevere() ? 20 * 180 : 20 * 150;
		StormField field = StormField.get(level);
		field.spawnCell(level, position.x, position.z, kind, life, 48.0f);
		if (kind.isSevere()) {
			if (strengthArg > 0) {
				int strength = Mth.clamp(strengthArg, 1, 10);
				field.setWindStrength(strength);
				source.sendSuccess(() -> Component.translatable(kindKey(kind)).append(Component.literal(" (strength " + strength + ")")), true);
				return Command.SINGLE_SUCCESS;
			}
			field.setWindStrength(Math.max(field.windStrength(), 7));
		}
		source.sendSuccess(() -> Component.translatable(kindKey(kind)), true);
		return Command.SINGLE_SUCCESS;
	}

	private static String kindKey(StormKind kind) {
		return switch (kind) {
			case THUNDER -> "gustline.command.thunder";
			case BLIZZARD -> "gustline.command.blizzard";
			case SANDSTORM -> "gustline.command.sandstorm";
			case WINDSTORM -> "gustline.command.windstorm";
			default -> "gustline.command.rain";
		};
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

	private static int inspectLook(CommandSourceStack source) {
		if (!(source.getEntity() instanceof ServerPlayer player)) {
			source.sendFailure(Component.literal("Stand in-world and look at a block, or use /gustline inspect <x> <y> <z>"));
			return 0;
		}
		HitResult hit = player.pick(8.0, 0.0f, false);
		if (!(hit instanceof BlockHitResult blockHit) || hit.getType() == HitResult.Type.MISS) {
			source.sendFailure(Component.literal("Look at a block within reach, or pass coordinates"));
			return 0;
		}
		return inspectPos(source, blockHit.getBlockPos());
	}

	private static int inspectPos(CommandSourceStack source, BlockPos pos) {
		ServerLevel level = source.getLevel();
		StormField field = StormField.get(level);
		String report = WindDamage.diagnoseDetailed(level, field, pos);
		source.sendSuccess(() -> Component.literal("[Gustline] " + report), false);
		return Command.SINGLE_SUCCESS;
	}
}
