package io.github.gwmandrona.dfworlds.husbandry;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

/** The work of an animal trainer in a player's fortress: whoever needs a lesson most gets one. */
public final class Keepers {
	/** @param done false if {@code words} say why there was no lesson */
	public record Shift(boolean done, String words) {
	}

	/** @param cage null if it stands free */
	private record Pupil(Mob mob, CageBlockEntity cage) {
		/** How soon it forgets something. Those that know nothing yet come last. */
		private int urgency() {
			Training training = Animals.trainingOf(mob);
			return training == null || cage != null ? Integer.MAX_VALUE : training.minutesLeft();
		}
	}

	private Keepers() {
	}

	/**
	 * @param area   the whole fortress
	 * @param owner  whoever founded it. Only their animals are taught, and what sits in a cage there becomes theirs.
	 * @param skill  the trainer's bonus
	 * @param stores takes one thing of a kind out of the stores
	 */
	public static Shift work(ServerLevel level, AABB area, UUID owner, double skill, Function<Predicate<ItemStack>, ItemStack> stores) {
		List<Pupil> pupils = new ArrayList<>();
		boolean any = false;
		for (Mob mob : Animals.trained()) {
			if (mob.level() == level && area.contains(mob.position()) && !Animals.isHound(mob) && owner.equals(Animals.trainingOf(mob).owner())) {
				any = true;
				if (isDue(Animals.trainingOf(mob))) {
					pupils.add(new Pupil(mob, null));
				}
			}
		}
		for (CageBlockEntity cage : cages(level, area)) {
			Mob mob = cage.wake(level);
			Training training = mob == null ? null : Animals.trainingOf(mob);
			if (mob == null || training != null && !owner.equals(training.owner())) {
				continue;
			}
			any = true;
			// Time stands still in a cage, so there is no lesson in it twice.
			if (training == null) {
				pupils.add(new Pupil(mob, cage));
			}
		}
		if (pupils.isEmpty()) {
			return new Shift(any, any ? "The animals are doing well" : "No animals to train");
		}
		pupils.sort((a, b) -> Integer.compare(a.urgency(), b.urgency()));
		for (Pupil pupil : pupils) {
			if (stores.apply(stack -> Animals.isFeed(pupil.mob, stack)).isEmpty()) {
				continue;
			}
			boolean went = Animals.teach(pupil.mob, owner, skill);
			if (pupil.cage != null) {
				pupil.cage.hold(Cages.save(pupil.mob));
			}
			return new Shift(true, (went ? "Taught " : "Had no luck with ") + Animals.withArticle(Animals.nameOf(pupil.mob)));
		}
		return new Shift(false, "No " + Animals.dietOf(pupils.getFirst().mob).title() + " in the stores");
	}

	private static boolean isDue(Training training) {
		// Whoever knows everything only has to be reminded now and then.
		return training.isReady() && training.needsLessons() && (!training.stage().isBest() || training.minutesLeft() < training.stage().days() * 10);
	}

	private static List<CageBlockEntity> cages(ServerLevel level, AABB area) {
		List<CageBlockEntity> cages = new ArrayList<>();
		for (int x = (int) area.minX >> 4; x <= (int) area.maxX >> 4; x++) {
			for (int z = (int) area.minZ >> 4; z <= (int) area.maxZ >> 4; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity entity : chunk.getBlockEntities().values()) {
					if (entity instanceof CageBlockEntity cage && !cage.isEmpty()) {
						cages.add(cage);
					}
				}
			}
		}
		return cages;
	}
}
