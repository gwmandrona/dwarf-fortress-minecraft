package io.github.gwmandrona.dfworlds.machine;

import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Swings up to five weapons at an enemy, all at once. They wear out like any other, and a body can jam them. */
final class WeaponTrapBlock extends TrapBlock {
	private static final int REST = 30;
	/** One in so many kills jams the trap. */
	private static final int JAMS = 6;
	private static final double FIST = 1;

	WeaponTrapBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	/** How hard it hits, with its metal and its quality. */
	private static double damage(ItemStack weapon) {
		return weapon.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).compute(Attributes.ATTACK_DAMAGE, FIST, EquipmentSlot.MAINHAND);
	}

	@Override
	boolean accepts(ItemStack stack) {
		return stack.isDamageableItem() && damage(stack) > FIST;
	}

	@Override
	void spring(ServerLevel level, BlockPos pos, TrapBlockEntity trap, LivingEntity victim) {
		trap.rest(level, REST);
		double sum = 0;
		for (int slot = 0; slot < TrapBlockEntity.ROOM; slot++) {
			ItemStack weapon = trap.getItem(slot);
			if (weapon.isEmpty()) continue;
			sum += damage(weapon);
			weapon.hurtAndBreak(1, level, null, broken -> level.playSound(null, pos, SoundEvents.ITEM_BREAK.value(), SoundSource.BLOCKS, 0.8F, 0.9F));
			if (weapon.isEmpty()) trap.removeItemNoUpdate(slot);
		}
		level.playSound(null, pos, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.BLOCKS, 1, 0.8F);
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, victim.getX(), victim.getY() + victim.getBbHeight() / 2, victim.getZ(), 3, 0.3, 0.2, 0.3, 0);
		Foes.trap(level, pos, victim, (float) sum, trap.owner());
		if (!victim.isAlive() && level.getRandom().nextInt(JAMS) == 0) {
			trap.setJammed(true);
			level.playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.4F, 1.5F);
		}
	}

	@Override
	ItemStack takeOut(TrapBlockEntity trap) {
		return trap.unload();
	}

	@Override
	String describe(TrapBlockEntity trap) {
		if (trap.isJammed()) return "Something is stuck in it.";
		List<ItemStack> weapons = trap.loaded();
		return weapons.isEmpty() ? "Empty. Put up to " + TrapBlockEntity.ROOM + " weapons in it."
			: "Holds " + weapons.stream().map(w -> w.getHoverName().getString()).collect(Collectors.joining(", ")) + ".";
	}
}
