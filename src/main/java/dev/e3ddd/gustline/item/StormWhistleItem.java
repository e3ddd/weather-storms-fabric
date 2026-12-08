package dev.e3ddd.gustline.item;

import dev.e3ddd.gustline.storm.StormField;
import dev.e3ddd.gustline.storm.StormKind;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public class StormWhistleItem extends Item {
	public StormWhistleItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(this)) {
			return InteractionResultHolder.fail(stack);
		}
		if (level instanceof ServerLevel serverLevel) {
			Vec3 look = player.getLookAngle();
			double x = player.getX() + look.x * 28.0;
			double z = player.getZ() + look.z * 28.0;
			StormField.get(serverLevel).spawnCell(serverLevel, x, z, StormKind.RAIN, 20 * 50, 30.0f);
			player.getCooldowns().addCooldown(this, 20 * 15);
		}
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
	}
}
