package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.fortress.Piece;
import io.github.gwmandrona.dfworlds.fortress.Plan;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.society.Mood;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.society.Society;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Settlers at work on what a player marked. They walk there, and do it one block at a time. */
final class Labors {
	/** Ticks between two looks at all of a plan. */
	private static final int LOOK = 40;
	/** Ticks that a beginner takes for a block. Nobody does more than {@link #QUICKEST} in one second. */
	private static final int DIG = 32, PLACE = 24;
	private static final int QUICKEST = 3;
	private static final double SKILLED = 0.1;
	private static final double ARMS = 4.5;
	private static final int DOWN = 5, UP = 9;
	/** How far from their work someone looks for a place to stand. */
	private static final int BESIDE = 3;
	/** Whoever has found no way in this time is simply there. */
	private static final int LONGEST_WALK = 300;
	/** How long a spot is left alone that nobody can get to. */
	private static final int LATER = 1200;
	/** How long someone waits for the others to finish what comes first. */
	private static final int PATIENCE = 200;
	/** Blocks that teach as much as a shift in a workshop. */
	private static final int LESSON = 12;
	private static final float SPEED = 0.6F;
	/** What a block up or down counts for against the square of the distance. */
	private static final double CLIMB = 24;
	/** Spots that someone tries to find a way to. */
	private static final int PATHS = 6;

	/** How a plan is coming along. */
	private static final class Progress {
		private long looked = Long.MIN_VALUE;
		/** Only what can be begun now. */
		private List<Piece> next = List.of();
		private int left, kept, lacking;
	}

	private static final class Labor {
		private FortData.Order order;
		private Piece piece;
		/** Null if there is nowhere to stand. */
		private BlockPos stand;
		private double effort;
		private long since;
		private int done;
	}

	private final ServerLevel level;
	private final Map<FortData.Order, Progress> progress = new WeakHashMap<>();
	/** By figure. */
	private final Map<Integer, Labor> labors = new HashMap<>();
	/** Until when to stay away from spots that nobody gets to. */
	private final Map<BlockPos, Long> unreachable = new HashMap<>();

	Labors(ServerLevel level) { this.level = level; }

	boolean isAtWork(int figure) { return labors.containsKey(figure); }

	/**
	 * Goes on with everything that was ordered.
	 *
	 * @param skill    how good a settler is at their job
	 * @param finished told what is done, and how many blocks of it had to stay as they were
	 */
	void tick(FortData.Fort fort, Storeroom stores, Map<Integer, Villager> bodies, boolean light, int ticks, ToIntFunction<Integer> skill, BiConsumer<Plan, Integer> finished) {
		unreachable.values().removeIf(until -> until < level.getGameTime());
		for (FortData.Order order : List.copyOf(fort.orders)) {
			Progress at = look(order, stores);
			if (at == null || at.left > 0 || at.lacking > 0) continue;
			fort.orders.remove(order);
			// The same order given again starts afresh.
			progress.remove(order);
			finished.accept(order.plan(), at.kept);
		}
		fort.settlers.forEach((id, settler) -> {
			Villager body = bodies.get(id);
			Labor labor = labors.get(id);
			if (!light || body == null || fort.clock < settler.restsUntil || !isAble(body, labor != null)) {
				if (labor != null) end(id, body);
				return;
			}
			if (Listening.isListening(body)) {
				if (labor != null) labor.since = level.getGameTime();
				return;
			}
			if (labor == null) {
				labor = new Labor();
				if (!choose(fort, labor, settler.job, body, stores)) return;
				labors.put(id, labor);
				body.addTag(Routines.BUSY_TAG);
			}
			work(fort, id, settler, body, labor, stores, ticks, skill.applyAsInt(id));
		});
	}

	private static boolean isAble(Villager body, boolean working) {
		return !Companions.isTravelling(body) && !body.isSleeping() && !body.isTrading() && !body.isBaby() && !Listening.isInDanger(body)
			&& !body.entityTags().contains(Listening.ABSORBED_TAG) && (working || !body.entityTags().contains(Routines.BUSY_TAG));
	}

	/** Null while part of it is not loaded. */
	private Progress look(FortData.Order order, Storeroom stores) {
		Plan plan = order.plan();
		if (!level.hasChunksAt(plan.low().x() - 1, plan.low().z() - 1, plan.high().x() + 1, plan.high().z() + 1)) return null;
		Progress at = progress.computeIfAbsent(order, o -> new Progress());
		if (at.looked != Long.MIN_VALUE && level.getGameTime() - at.looked < LOOK) return at;
		at.looked = level.getGameTime();
		at.left = at.kept = at.lacking = 0;
		Groundwork.Supplies supplies = Groundwork.Supplies.of(plan, stores);
		List<Piece> todo = new ArrayList<>();
		int stage = Integer.MAX_VALUE;
		for (Piece piece : plan.pieces()) {
			Groundwork.State state = Groundwork.judge(level, plan, piece, supplies);
			switch (state) {
				case TODO -> {
					at.left++;
					todo.add(piece);
				}
				case KEPT -> at.kept++;
				case LACKING -> at.lacking++;
				default -> {
				}
			}
			if (state == Groundwork.State.TODO || state == Groundwork.State.LACKING) stage = Math.min(stage, piece.stage());
		}
		int first = stage;
		todo.removeIf(piece -> piece.stage() != first);
		at.next = todo;
		return at;
	}

	/** Finds something for this settler to do. The first order that needs their job comes first. */
	private boolean choose(FortData.Fort fort, Labor labor, Job job, Villager body, Storeroom stores) {
		Set<BlockPos> taken = labors.values().stream().filter(l -> l != labor && l.piece != null).map(l -> Groundwork.posOf(l.piece.at())).collect(Collectors.toSet());
		labor.piece = null;
		for (FortData.Order order : fort.orders) {
			Progress at = progress.get(order);
			if (order.plan().job() != job || at == null) continue;
			Piece best = nearest(order, at, taken, body, stores);
			if (best == null && at.looked < level.getGameTime()) {
				// This stage may be done, and the next can begin.
				at.looked = Long.MIN_VALUE;
				at = look(order, stores);
				if (at != null) best = nearest(order, at, taken, body, stores);
			}
			if (best == null) continue;
			labor.order = order;
			labor.piece = best;
			labor.effort = 0;
			labor.since = level.getGameTime();
			labor.stand = null;
			return true;
		}
		return false;
	}

	private Piece nearest(FortData.Order order, Progress at, Set<BlockPos> taken, Villager body, Storeroom stores) {
		Groundwork.Supplies supplies = Groundwork.Supplies.of(order.plan(), stores);
		return at.next.stream().filter(p -> !taken.contains(Groundwork.posOf(p.at())) && !unreachable.containsKey(Groundwork.posOf(p.at()))
				&& Groundwork.judge(level, order.plan(), p, supplies) == Groundwork.State.TODO)
			.min(Comparator.comparingDouble(p -> Groundwork.posOf(p.at()).distToCenterSqr(body.position()))).orElse(null);
	}

	/** True while others are at the same kind of work, and there may be more of it in a moment. */
	private boolean waits(FortData.Fort fort, Labor labor, Job job) {
		return level.getGameTime() - labor.since < PATIENCE && fort.orders.stream().anyMatch(o -> o.plan().job() == job && progress.containsKey(o) && progress.get(o).left > 0);
	}

	private void work(FortData.Fort fort, int id, FortData.Settler settler, Villager body, Labor labor, Storeroom stores, int ticks, int skill) {
		boolean gloomy = Society.moodOf(level, id).compareTo(Mood.UNHAPPY) <= 0;
		double effort = Math.min(ticks, 20) * (1 + skill * SKILLED) * (gloomy ? 0.5 : 1);
		int blocks = 0;
		while (true) {
			if (labor.piece == null || !fort.orders.contains(labor.order) || labor.order.plan().job() != settler.job
				|| Groundwork.judge(level, labor.order.plan(), labor.piece, Groundwork.Supplies.of(labor.order.plan(), stores)) != Groundwork.State.TODO) {
				forget(body, labor);
				if (!choose(fort, labor, settler.job, body, stores)) {
					if (!waits(fort, labor, settler.job)) end(id, body);
					return;
				}
			}
			if (!settler.note.equals(labor.order.plan().title())) settler.did(labor.order.plan().title());
			BlockPos target = Groundwork.posOf(labor.piece.at());
			boolean digging = Groundwork.isDigging(level, labor.piece), blocked = Groundwork.isObstructed(level, labor.piece);
			hold(body, new ItemStack(digging ? settler.job == Job.WOODCUTTER ? Items.IRON_AXE : Items.IRON_PICKAXE : settler.job == Job.CARPENTER ? Items.OAK_PLANKS : Items.STONE_BRICKS));
			if (!isWithinReach(body, labor.piece) || blocked) {
				approach(body, labor, target, blocked);
				return;
			}
			body.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			body.getLookControl().setLookAt(Vec3.atCenterOf(target));
			double cost = digging ? DIG : PLACE;
			labor.effort += effort;
			effort = 0;
			if (labor.effort < cost || blocks == QUICKEST) {
				if (digging) level.destroyBlockProgress(body.getId(), target, (int) Math.clamp(labor.effort / cost * 10, 0, 9));
				return;
			}
			double spare = labor.effort - cost;
			level.destroyBlockProgress(body.getId(), target, -1);
			Groundwork.perform(level, labor.order.plan(), labor.piece, stores, body);
			blocks++;
			if (++labor.done % LESSON == 0) settler.practice.merge(settler.job, 1, Integer::sum);
			if (!choose(fort, labor, settler.job, body, stores)) {
				if (!waits(fort, labor, settler.job)) end(id, body);
				return;
			}
			labor.effort = spare;
		}
	}

	private static boolean isWithinReach(Villager body, Piece piece) {
		double dx = piece.at().x() + 0.5 - body.getX(), dz = piece.at().z() + 0.5 - body.getZ(), dy = piece.at().y() - body.getY();
		return dx * dx + dz * dz <= ARMS * ARMS && dy >= -DOWN && (dy <= UP || piece.part() == Piece.Part.TREE);
	}

	private void approach(Villager body, Labor labor, BlockPos target, boolean blocked) {
		if (labor.stand == null) labor.stand = standNear(target, body, labor.piece.part() == Piece.Part.TREE);
		if (labor.stand == null) {
			unreachable.put(target, level.getGameTime() + LATER);
			labor.piece = null;
			return;
		}
		if (level.getGameTime() - labor.since < LONGEST_WALK) {
			body.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(labor.stand, SPEED, 0));
			return;
		}
		if (blocked && !body.getBoundingBox().intersects(Vec3.atLowerCornerOf(target), Vec3.atLowerCornerOf(target.offset(1, 1, 1)))) {
			// Someone else stands there, and does not mean to leave.
			unreachable.put(target, level.getGameTime() + LATER / 4);
			labor.piece = null;
			return;
		}
		Vec3 there = Vec3.atBottomCenterOf(labor.stand);
		body.teleportTo(there.x, there.y, there.z);
		labor.since = level.getGameTime();
		labor.stand = null;
	}

	/** The nearest spot from where someone can get at this, and that they can walk to if there is any. */
	private BlockPos standNear(BlockPos target, Villager body, boolean tree) {
		List<BlockPos> spots = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(target.offset(-BESIDE, tree ? -Plan.LONGEST : 1 - UP, -BESIDE), target.offset(BESIDE, DOWN - 1, BESIDE))) {
			if (!pos.equals(target) && !pos.above().equals(target) && canStand(pos)) spots.add(pos.immutable());
		}
		// The top of a hill is close to its foot, but a long way round.
		spots.sort(Comparator.comparingDouble(pos -> pos.distToCenterSqr(body.position()) + CLIMB * Math.abs(pos.getY() - body.getY())));
		for (BlockPos pos : spots.subList(0, Math.min(PATHS, spots.size()))) {
			Path path = body.getNavigation().createPath(pos, 0);
			if (path != null && path.canReach()) return pos;
		}
		return spots.isEmpty() ? null : spots.getFirst();
	}

	private boolean canStand(BlockPos pos) {
		return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) && isClear(pos) && isClear(pos.above());
	}

	private boolean isClear(BlockPos pos) {
		return level.getFluidState(pos).isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	// --- Ending it ---------------------------------------------------------------------------------------------------

	private void forget(Villager body, Labor labor) {
		if (labor.piece != null) level.destroyBlockProgress(body.getId(), Groundwork.posOf(labor.piece.at()), -1);
		labor.piece = null;
	}

	/** They put their tools away. Forts shows them the way back, because their tag stays on. */
	private void end(int id, Villager body) {
		Labor labor = labors.remove(id);
		if (labor == null || body == null) return;
		forget(body, labor);
		putAway(body);
	}

	/** Everyone drops what they are doing, and is free to run. */
	void stop(Map<Integer, Villager> bodies) {
		bodies.forEach((id, body) -> {
			if (!isAtWork(id)) return;
			end(id, body);
			body.removeTag(Routines.BUSY_TAG);
		});
	}

	private static void hold(Villager body, ItemStack tool) {
		if (body.getMainHandItem().is(tool.getItem())) return;
		body.setItemSlot(EquipmentSlot.MAINHAND, tool);
		body.setDropChance(EquipmentSlot.MAINHAND, 0);
	}

	/** Takes a tool or block out of their hand that is only there to be seen. */
	static void putAway(Villager body) {
		ItemStack held = body.getMainHandItem();
		if (Companions.isLent(body, EquipmentSlot.MAINHAND)) return;
		if (held.is(Items.IRON_PICKAXE) || held.is(Items.IRON_AXE) || held.is(Items.OAK_PLANKS) || held.is(Items.STONE_BRICKS)) body.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
	}

	// --- For the player ----------------------------------------------------------------------------------------------

	/** What an order is waiting for, or an empty string if it is getting done. */
	String problem(FortData.Fort fort, FortData.Order order, Storeroom stores) {
		Plan plan = order.plan();
		Progress at = look(order, stores);
		if (fort.settlers.values().stream().noneMatch(s -> s.job == plan.job())) return "Nobody is a " + plan.job().title().toLowerCase();
		if (at == null) return "";
		if (!at.next.isEmpty()) return at.next.stream().allMatch(p -> unreachable.containsKey(Groundwork.posOf(p.at()))) ? "Nobody can get to it" : "";
		if (at.lacking == 0) return "";
		if (plan.kind() == PlanKind.STAIRS) return "Needs cobblestone";
		// Only the door is missing.
		if (stores.count(plan.material()) > 0) return "Needs a wooden door, or 2 planks";
		return "Needs " + at.lacking + " more " + plan.material().replace('_', ' ');
	}

	/** Blocks still to be done, as far as anyone knows. */
	int left(FortData.Order order) {
		Progress at = progress.get(order);
		return at == null ? 0 : at.left + at.lacking;
	}
}
