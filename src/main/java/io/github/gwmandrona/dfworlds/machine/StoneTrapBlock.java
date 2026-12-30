package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Drops a stone on the head of an enemy. Each stone falls once. */
final class StoneTrapBlock extends TrapBlock {
	private static final float DAMAGE = 14;
	private static final int REST = 30, DAZED = 60;

	StoneTrapBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	boolean accepts(ItemStack stack) {
		return stack.is(ItemTags.STONE_CRAFTING_MATERIALS);
	}

	@Override
	void spring(ServerLevel level, BlockPos pos, TrapBlockEntity trap, LivingEntity victim) {
		ItemStack stone = trap.unload();
		trap.rest(level, REST);
		BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, stone.getItem() instanceof BlockItem item ? item.getBlock().defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
		level.sendParticles(dust, victim.getX(), victim.getY() + victim.getBbHeight(), victim.getZ(), 40, 0.35, 0.2, 0.35, 0.1);
		level.playSound(null, pos, SoundEvents.MACE_SMASH_GROUND, SoundSource.BLOCKS, 1, 0.7F);
		Foes.trap(level, pos, victim, DAMAGE, trap.owner());
		if (victim.isAlive()) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, DAZED, 2));
	}

	@Override
	ItemStack takeOut(TrapBlockEntity trap) {
		return trap.unload();
	}

	@Override
	String describe(TrapBlockEntity trap) {
		int stones = trap.loaded().size();
		return stones == 0 ? "Empty. It needs cobblestone." : stones + " of " + TrapBlockEntity.ROOM + " stones ready.";
	}
}
