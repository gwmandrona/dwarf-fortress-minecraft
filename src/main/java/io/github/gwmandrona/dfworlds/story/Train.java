package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.caravan.Holdup;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.caravan.Wares;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.husbandry.Cages;
import io.github.gwmandrona.dfworlds.husbandry.Species;
import io.github.gwmandrona.dfworlds.husbandry.Stage;
import io.github.gwmandrona.dfworlds.husbandry.Training;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.travel.Foes;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.LookAtTradingPlayerGoal;
import net.minecraft.world.entity.ai.goal.TradeWithPlayerGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.Vec3;

/** The people and animals of one caravan while a player is near. They are made anew each time, and never survive a restart. */
final class Train {
	/** On everyone who belongs to a caravan or attacks one. */
	static final String TAG = "dfworlds.caravan";
	private static final String[] CARPETS = {"red", "blue", "yellow", "green", "cyan", "orange", "purple", "light_blue"};
	private static final int SECOND = 20;
	private static final int LONGEST_FIGHT = 180 * SECOND;
	/** Whoever makes no headway for this long gets a helping hand. */
	private static final int STUCK = 15 * SECOND;
	/** How far off the road robbers come out. */
	private static final int DISTANCE = 18;
	/** Foes this far away have given up. */
	private static final int FLED = 40;
	private static final int TRADER_XP = 3;

	final CaravanData.Caravan caravan;
	private final Caravans caravans;
	private final ServerLevel level;
	private final StoryLevel story;
	private final WanderingTrader trader;
	private final List<Mob> guards = new ArrayList<>(), animals = new ArrayList<>(), foes = new ArrayList<>();
	private final Set<UUID> helpers = new HashSet<>(), met = new HashSet<>();
	/** Where the traders put down their packs. */
	private Vec3 camp;
	/** Where the trader walks to next, or null to stay. */
	private Vec3 aim;
	private boolean fighting;
	private int fought, still;

	/** Null if there is no room for them where they are. */
	static Train appear(Caravans caravans, ServerLevel level, StoryLevel story, CaravanData.Caravan caravan) {
		Road.Point at = caravan.position();
		if (!level.isPositionEntityTicking(new BlockPos(at.x(), 0, at.z()))) return null;
		BlockPos spot = SafeGround.near(level, story.ground(), at.x(), at.z(), 14).orElse(null);
		if (spot == null) return null;
		WanderingTrader trader = NamedCreatures.spawnTrader(level, spot, caravans.traderOf(caravan).orElse(null), caravan.civ, caravans.peopleOf(caravan.home));
		return trader == null ? null : new Train(caravans, level, story, caravan, trader);
	}

	private Train(Caravans caravans, ServerLevel level, StoryLevel story, CaravanData.Caravan caravan, WanderingTrader trader) {
		this.caravans = caravans;
		this.level = level;
		this.story = story;
		this.caravan = caravan;
		this.trader = trader;
		trader.addTag(TAG);
		GoalSelector goals = ((MobAccessor) trader).dfworlds$goals();
		goals.addGoal(0, new FloatGoal(trader));
		goals.addGoal(1, new TradeWithPlayerGoal(trader));
		goals.addGoal(1, new LookAtTradingPlayerGoal(trader));
		goals.addGoal(4, new Walk(trader, () -> aim, 2, 0.4));
		goals.addGoal(9, new LookAtPlayerGoal(trader, Player.class, 6));
		stock();
		String people = caravans.peopleOf(caravan.home);
		for (int i = 0; i < caravan.guards; i++) {
			Mob guard = NamedCreatures.spawnSoldier(level, beside(), null, caravan.civ, people);
			if (guard == null) continue;
			guard.addTag(TAG);
			guard.setCustomName(Component.literal("Caravan Guard"));
			if (guard instanceof PathfinderMob walker) ((MobAccessor) guard).dfworlds$goals().addGoal(4, new Walk(walker, () -> trader.position(), 4 + i, 0.8));
			guards.add(guard);
		}
		for (int i = 0; i < caravan.animals; i++) {
			Llama llama = EntityTypes.LLAMA.create(level, null, beside(), EntitySpawnReason.EVENT, false, false);
			if (llama == null) continue;
			llama.setAge(0);
			GoalSelector habits = ((MobAccessor) llama).dfworlds$goals();
			habits.removeAllGoals(goal -> true);
			habits.addGoal(0, new FloatGoal(llama));
			habits.addGoal(4, new Walk(llama, () -> trader.position(), 3 + i, 1.4));
			habits.addGoal(9, new LookAtPlayerGoal(llama, Player.class, 6));
			if (!level.addFreshEntity(llama)) continue;
			llama.addTag(TAG);
			set(llama.getSlot(AbstractHorse.CHEST_SLOT_OFFSET), new ItemStack(Items.CHEST));
			llama.setItemSlot(EquipmentSlot.BODY, item(CARPETS[Math.floorMod(caravan.civ, CARPETS.length)] + "_carpet", 1));
			animals.add(llama);
			llama.setLeashedTo(trader, true);
		}
		load();
	}

	/** Packs what is left of the goods on the animals. */
	private void load() {
		List<Wares.Lot> lots = caravans.left(caravan);
		for (int i = 0; i < lots.size() && !animals.isEmpty(); i++) {
			set(animals.get(i % animals.size()).getSlot(AbstractHorse.INVENTORY_SLOT_OFFSET + i / animals.size()), stack(level, lots.get(i)));
		}
	}

	private static void set(SlotAccess slot, ItemStack stack) {
		if (slot != null) slot.set(stack);
	}

	/** Fills the trader's offers, as they were when a player last saw them. */
	private void stock() {
		MerchantOffers offers = trader.getOffers();
		offers.clear();
		for (Wares.Lot lot : caravans.sold(caravan)) offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, lot.emeralds()), stack(level, lot), lot.stock(), TRADER_XP, 0));
		for (Wares.Lot lot : caravans.wanted(caravan)) {
			offers.add(new MerchantOffer(new ItemCost(item(lot.item(), 1).getItem(), lot.count()), new ItemStack(Items.EMERALD, lot.emeralds()), lot.stock(), TRADER_XP, 0));
		}
		for (int i = 0; i < offers.size(); i++) {
			for (int use = caravan.sold.getOrDefault(i, 0); use > 0; use--) offers.get(i).increaseUses();
		}
	}

	static ItemStack stack(ServerLevel level, Wares.Lot lot) {
		if (lot.item().equals(Wares.CAGE)) return caged(level, lot.name());
		ItemStack stack = item(lot.item(), lot.count());
		if (!lot.name().isEmpty()) stack.set(DataComponents.CUSTOM_NAME, Component.literal(lot.name()));
		return stack;
	}

	/** An animal that its sellers have trained well. Whoever lets it out is its owner. */
	private static ItemStack caged(ServerLevel level, String name) {
		return Arrays.stream(Species.values()).filter(species -> name.startsWith(species.title())).findFirst()
			.map(species -> Cages.with(level, species, Training.of(null, Stage.WELL_TRAINED, false))).orElse(ItemStack.EMPTY);
	}

	static ItemStack item(String id, int count) {
		return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count);
	}

	WanderingTrader trader() { return trader; }
	/** Those who can still fight. */
	List<Mob> guards() { return guards.stream().filter(Mob::isAlive).toList(); }
	List<Mob> animals() { return animals; }
	List<Mob> foes() { return foes; }
	boolean isFighting() { return fighting; }
	boolean has(Entity entity) { return entity == trader || guards.contains(entity) || animals.contains(entity) || foes.contains(entity); }
	boolean isPackAnimal(Entity entity) { return animals.contains(entity); }
	/** True the first time only. */
	boolean meets(ServerPlayer player) { return met.add(player.getUUID()); }
	/** True while a player talks or trades with the trader. */
	boolean isBusy() { return trader.isTrading() || Listening.isListening(trader); }

	/** True if the land around them went to sleep. */
	boolean isOutOfReach() { return trader.isRemoved() || !level.isPositionEntityTicking(trader.blockPosition()); }

	void tick(int ticks) {
		remember();
		guards.removeIf(guard -> !guard.isAlive());
		animals.removeIf(animal -> !animal.isAlive());
		caravan.guards = guards.size();
		caravan.animals = animals.size();
		aim = ahead();
		if (fighting) {
			fight(ticks);
			return;
		}
		for (Mob animal : animals) {
			if (animal.distanceTo(trader) > 9) bring(animal);
			else if (!animal.isLeashed()) animal.setLeashedTo(trader, true);
		}
		guards.stream().filter(guard -> guard.getTarget() == null && guard.distanceTo(trader) > 24).forEach(this::bring);
		if (caravan.isResting() || isBusy()) {
			still = 0;
			return;
		}
		double now = caravan.way.progress(caravan.travelled, trader.getX(), trader.getZ());
		still = now > caravan.travelled + 0.5 ? 0 : still + ticks;
		caravan.travelled = now;
		if (still >= STUCK) skipAhead();
	}

	/** Notes down what was bought. */
	private void remember() {
		MerchantOffers offers = trader.getOffers();
		for (int i = 0; i < offers.size(); i++) {
			if (offers.get(i).getUses() > 0) caravan.sold.put(i, offers.get(i).getUses());
		}
	}

	/** Something is in the way that the traders cannot get past. */
	private void skipAhead() {
		still = 0;
		caravan.travelled = Math.min(caravan.way.length(), caravan.travelled + 12);
		Road.Point at = caravan.position();
		if (!level.isPositionEntityTicking(new BlockPos(at.x(), 0, at.z()))) return;
		SafeGround.near(level, story.ground(), at.x(), at.z(), 14).ifPresent(spot -> {
			trader.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
			animals.forEach(this::bring);
			guards.forEach(this::bring);
		});
	}

	private void bring(Mob mob) {
		BlockPos spot = beside();
		if (mob.isLeashed()) mob.removeLeash();
		mob.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
		mob.getNavigation().stop();
		if (animals.contains(mob)) mob.setLeashedTo(trader, true);
	}

	private BlockPos beside() {
		int dx = level.getRandom().nextIntBetweenInclusive(-3, 3), dz = level.getRandom().nextIntBetweenInclusive(-3, 3);
		return SafeGround.near(level, story.ground(), trader.getBlockX() + dx, trader.getBlockZ() + dz, 3)
			.filter(pos -> Math.abs(pos.getY() - trader.getBlockY()) <= 4).orElse(trader.blockPosition());
	}

	private Vec3 ahead() {
		if (fighting) return null;
		if (caravan.isResting()) {
			if (camp == null) {
				Road.Point at = caravan.position();
				camp = SafeGround.near(level, story.ground(), at.x() + 3, at.z() + 3, 14).map(Vec3::atBottomCenterOf).orElse(trader.position());
			}
			return camp;
		}
		Road.Point at = caravan.way.at(caravan.travelled + 12);
		if (!level.isPositionEntityTicking(new BlockPos(at.x(), 0, at.z()))) return null;
		// Not the top of a tree trunk or a roof, if there is ground beside it.
		return SafeGround.near(level, story.ground(), at.x(), at.z(), 6).map(Vec3::atBottomCenterOf).orElse(null);
	}

	/** New goods, for the way home. */
	void packUp() {
		camp = null;
		stock();
		animals.forEach(animal -> {
			for (int slot = 0; slot < 15; slot++) set(animal.getSlot(AbstractHorse.INVENTORY_SLOT_OFFSET + slot), ItemStack.EMPTY);
		});
		load();
	}

	/** An attack begins. Returns false if nobody found a place to come out. */
	boolean meet(Holdup holdup) {
		int size = Math.max(2, guards.size() + caravan.hired.size() + switch (level.getDifficulty()) {
			case PEACEFUL, EASY -> 0;
			case NORMAL -> 1;
			case HARD -> 2;
		});
		boolean bears = ExportTerrain.of(level).filter(e -> Foes.areBears(e.terrain(), trader.getBlockX(), trader.getBlockZ())).isPresent();
		foes.addAll(Foes.surround(level, story, story.ground(), new Peril(holdup.kind(), holdup.who(), holdup.site(), 1), bears, trader, DISTANCE, size));
		if (foes.isEmpty()) return false;
		foes.forEach(foe -> foe.addTag(TAG));
		fighting = true;
		fought = 0;
		if (trader.getTradingPlayer() instanceof ServerPlayer buyer) buyer.closeContainer();
		String gang = Names.within(story.history().entity(holdup.who()).map(e -> e.name()).orElse(""));
		String who = switch (holdup.kind()) {
			case ANIMALS -> bears ? "A hungry bear attacks" : "Wolves attack";
			case UNDEAD -> "The dead attack";
			case BANDITS -> gang.isBlank() ? "Bandits attack" : "Bandits of " + gang + " attack";
			case PATROL -> gang.isBlank() ? "Soldiers attack" : "Soldiers of " + gang + " attack";
		};
		level.players().stream().filter(p -> p.distanceTo(trader) < 64).forEach(p -> Caravans.tell(p, who + " the caravan!", ChatFormatting.RED));
		return true;
	}

	private void fight(int ticks) {
		fought += ticks;
		for (Mob foe : foes) {
			if (foe.getLastHurtByPlayer() instanceof ServerPlayer player) helpers.add(player.getUUID());
		}
		List<Mob> left = foes.stream().filter(foe -> foe.isAlive() && !Surrender.hasSurrendered(foe) && foe.distanceTo(trader) < FLED).toList();
		if (left.isEmpty() || fought >= LONGEST_FIGHT) {
			fighting = false;
			caravans.leaveBehind(foes.stream().filter(Mob::isAlive).toList());
			foes.clear();
			caravans.held(caravan, Set.copyOf(helpers));
			helpers.clear();
			return;
		}
		left.stream().filter(foe -> foe.getTarget() == null).forEach(foe -> foe.setTarget(trader));
		for (Mob guard : guards) {
			if (guard.getTarget() == null) left.stream().min((a, b) -> Double.compare(a.distanceTo(guard), b.distanceTo(guard))).ifPresent(guard::setTarget);
		}
	}

	/** Turns the guards on a player. */
	void fightBack(LivingEntity attacker) {
		for (Mob guard : guards()) {
			// Soldiers leave players alone who did nothing to them.
			guard.setLastHurtByMob(attacker);
			guard.setTarget(attacker);
		}
	}

	/** The pack animals belong to nobody now, and stay in the world. */
	void loosenAnimals() {
		for (Mob animal : animals) {
			animal.removeLeash();
			animal.removeTag(TAG);
		}
		animals.clear();
	}

	/** Everyone who is still there. The caller sends them away. */
	List<Mob> letGo() {
		List<Mob> all = new ArrayList<>(guards);
		all.addAll(animals);
		all.addAll(foes);
		all.add(trader);
		return all.stream().filter(Mob::isAlive).toList();
	}

	/** Takes the bodies out of the world. The caravan goes on without them. */
	void putAway() {
		remember();
		animals.forEach(Mob::removeLeash);
		letGo().forEach(Mob::discard);
	}

	/** Walks to a place that moves, in short stretches. */
	private static final class Walk extends Goal {
		private final PathfinderMob mob;
		private final Supplier<Vec3> where;
		private final double near, speed;
		private int next;

		Walk(PathfinderMob mob, Supplier<Vec3> where, double near, double speed) {
			this.mob = mob;
			this.where = where;
			this.near = near;
			this.speed = speed;
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (mob.getTarget() != null) return false;
			Vec3 goal = where.get();
			return goal != null && goal.distanceTo(mob.position()) > near;
		}

		@Override
		public void start() { next = 0; }

		@Override
		public void tick() {
			if (--next > 0 && !mob.getNavigation().isDone()) return;
			next = 10;
			Vec3 goal = where.get();
			if (goal == null) return;
			if (mob.level() instanceof ServerLevel level) goal = StoryModule.wayTo(level, mob.position(), goal);
			Vec3 step = goal.distanceTo(mob.position()) < 16 ? goal : DefaultRandomPos.getPosTowards(mob, 14, 7, goal, Math.PI / 3);
			if (step != null) mob.getNavigation().moveTo(step.x, step.y, step.z, speed);
		}

		@Override
		public void stop() { mob.getNavigation().stop(); }
	}
}
