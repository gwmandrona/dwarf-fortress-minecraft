package io.github.gwmandrona.dfworlds.machine;

import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** What players do with a mechanism in the hand: click a lever, and then whatever it should work. */
final class Mechanisms {
	/** How near a link has to be for someone with a mechanism to see it. */
	private static final double SIGHT = 32;
	private static final DustParticleOptions OFF = new DustParticleOptions(0xC9A24B, 0.6F), ON = new DustParticleOptions(0xFF3B1F, 0.8F);

	private record Start(ResourceKey<Level> dimension, BlockPos pos) {
	}

	/** The lever that each player clicked last. */
	private static final Map<UUID, Start> STARTS = new HashMap<>();

	private Mechanisms() {
	}

	static void init() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().is(Machines.MECHANISM) || player.isSpectator()) return InteractionResult.PASS;
			BlockState state = level.getBlockState(hit.getBlockPos());
			if (!state.isSignalSource() && !Links.canWork(state)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer builder) click(builder, hit.getBlockPos().immutable());
			// The lever itself stays as it is.
			return InteractionResult.SUCCESS;
		});
	}

	static void click(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		if (!player.mayInteract(level, pos)) return;
		Links links = Links.of(level);
		BlockState state = level.getBlockState(pos);
		if (player.isShiftKeyDown()) {
			int cut = links.cut(level, pos);
			STARTS.remove(player.getUUID());
			give(player, cut);
			say(player, cut == 0 ? "Nothing is linked to it." : "Took off " + (cut == 1 ? "1 link." : cut + " links."));
			return;
		}
		if (state.isSignalSource()) {
			STARTS.put(player.getUUID(), new Start(level.dimension(), pos));
			say(player, "Now click what it should work.");
			level.playSound(null, pos, Machines.RATTLE, SoundSource.BLOCKS, 0.7F, 1.2F);
			return;
		}
		Start start = STARTS.get(player.getUUID());
		if (start == null || start.dimension() != level.dimension() || !level.getBlockState(start.pos()).isSignalSource()) {
			say(player, "First click a lever, a pressure plate, or anything else that gives a signal.");
		} else if (!start.pos().closerThan(pos, Links.REACH)) {
			say(player, "Too far away. A mechanism reaches " + Links.REACH + " blocks.");
		} else if (links.cut(level, start.pos(), pos)) {
			give(player, 1);
			say(player, "Took off the link.");
		} else {
			links.add(start.pos(), pos);
			Progress.did(player, Milestone.LINKED_MACHINE);
			player.getMainHandItem().consume(1, player);
			say(player, "Linked. Click the next thing that it should work, too.");
			level.playSound(null, pos, Machines.RATTLE, SoundSource.BLOCKS, 1, 0.8F);
		}
	}

	private static void give(ServerPlayer player, int count) {
		if (count == 0 || player.hasInfiniteMaterials()) return;
		ItemStack stack = new ItemStack(Machines.MECHANISM, count);
		if (!player.addItem(stack)) player.drop(stack, false, Prediction.SERVER_ONLY);
	}

	private static void say(ServerPlayer player, String words) {
		player.sendOverlayMessage(Component.literal(words));
	}

	/** Shows the links nearby to everyone with a mechanism in the hand. */
	static void show(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (!player.getMainHandItem().is(Machines.MECHANISM)) continue;
			for (Links.Link link : Links.of(level).all()) {
				Vec3 from = Vec3.atCenterOf(link.from), to = Vec3.atCenterOf(link.to);
				if (player.position().distanceTo(from) > SIGHT && player.position().distanceTo(to) > SIGHT) continue;
				int steps = Math.max(1, (int) (from.distanceTo(to) * 2));
				for (int i = 0; i <= steps; i++) {
					Vec3 at = from.lerp(to, i / (double) steps);
					if (at.distanceToSqr(player.position()) < SIGHT * SIGHT) level.sendParticles(player, Links.isOn(level, link.to) ? ON : OFF, false, false, at.x, at.y, at.z, 1, 0, 0, 0, 0);
				}
			}
		}
	}

	static void forget(ServerPlayer player) {
		STARTS.remove(player.getUUID());
	}
}
