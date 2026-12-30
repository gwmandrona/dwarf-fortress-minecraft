package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.caravan.Commerce;
import io.github.gwmandrona.dfworlds.caravan.Holdup;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.caravan.Wares;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.embark.Arrival;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.society.Needs;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.travel.Danger;
import io.github.gwmandrona.dfworlds.travel.Pathfinder;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/**
 * Traders on their way between the towns around the players. Where nobody is near, a caravan is only a number of blocks
 * travelled, and chance decides its fights. Near a player it is a {@link Train} of people and animals.
 */
final class Caravans {
	/** Blocks a tick, as fast as the traders walk when someone sees them. */
	static final double SPEED = 0.16;
	/** Ticks that traders stay in a market, and at home before they are townspeople again. */
	static final int MARKET_DAYS = 8000, AT_HOME = 2400;
	/** Bodies appear within the first distance of a player and go beyond the second. */
	private static final int NEAR = 88, FAR = 128;
	/** Nobody sets out, and no caravan comes into being, this close to a player. */
	private static final int UNSEEN = 144;
	private static final int MINUTE = 1200;
	private static final int MOST = 4;
	/** A player's own place sees a caravan about twice an hour of play, the first one sooner. */
	private static final int BETWEEN_VISITS = 36_000, BEFORE_FIRST_VISIT = 12_000;
	/** How far away a caravan for a player's own place starts. */
	private static final int APPROACH = 500;
	/** A guard this close walks along. */
	static final int ALONGSIDE = 48;
	private static final double LEAST_WALKED = 0.5;
	private static final int THANKS = 4, THANKS_FOR_FIGHTING = 6;
	private static final int ROBBED = -10, ROBBED_ME = -50;

	/** Bodies from before the level was saved. Others stand in for them now. */
	private static final Map<ServerLevel, List<Entity>> STRAYS = new WeakHashMap<>();

	private final LivingWorld living;
	private final ServerLevel level;
	private final CaravanData data;
	private final Map<Integer, Train> trains = new HashMap<>();
	/** Those who are done here, and go once nobody looks. */
	private final List<Mob> leftovers = new ArrayList<>();
	/** What history still has to be told. */
	private final Deque<Runnable> untold = new ArrayDeque<>();
	private final Random dice;
	private int clock = MINUTE - 100;
	private boolean seeded;
	/** For tests: nobody sets out unless told to. */
	boolean quiet;
	private StoryLevel tradedIn;
	private Commerce commerce;

	Caravans(LivingWorld living, ServerLevel level, CaravanData data) {
		this.living = living;
		this.level = level;
		this.data = data;
		dice = new Random(level.getSeed() ^ level.getGameTime());
		seeded = !data.caravans.isEmpty();
	}

	/** Call for everything that is loaded with its chunk. */
	static void loaded(Entity entity, ServerLevel level) {
		if (entity.entityTags().contains(Train.TAG)) STRAYS.computeIfAbsent(level, l -> new ArrayList<>()).add(entity);
	}

	List<CaravanData.Caravan> all() { return List.copyOf(data.caravans); }
	Optional<Train> trainOf(CaravanData.Caravan caravan) { return Optional.ofNullable(trains.get(caravan.id)); }
	List<CaravanData.Loot> loot() { return List.copyOf(data.loot); }

	void tick(int ticks) {
		List<Entity> strays = STRAYS.remove(level);
		if (strays != null) strays.stream().filter(e -> !e.isRemoved() && trains.values().stream().noneMatch(t -> t.has(e)) && !leftovers.contains(e)).forEach(Entity::discard);
		if (!level.getGameRules().get(HistoryRules.CARAVANS)) {
			all().forEach(this::dissolve);
			return;
		}
		if (level.players().isEmpty()) return;
		data.caravans.stream().map(c -> c.trader).filter(id -> id >= 0).forEach(StoryData.of(level).away::add);
		leftovers.removeIf(mob -> {
			if (!mob.isRemoved() && level.getNearestPlayer(mob, 48) != null) return false;
			mob.discard();
			return true;
		});
		for (CaravanData.Caravan caravan : all()) advance(caravan, ticks);
		clock += ticks;
		if (clock % 100 < ticks) {
			all().forEach(this::mark);
			stow();
		}
		if (clock >= MINUTE && !quiet) {
			clock = 0;
			schedule();
		}
		if (!data.caravans.isEmpty()) data.setDirty();
	}

	/** Has history written down one thing, if anything waits for that. Call only while nothing is being written. */
	void write() {
		Runnable next = untold.poll();
		if (next != null) next.run();
	}

	/** Has history told of this when it has time. */
	void tellLater(Runnable news) { untold.add(news); }

	/** Time that went by all at once. */
	void skip(int ticks) {
		if (!level.getGameRules().get(HistoryRules.CARAVANS)) return;
		List.copyOf(trains.keySet()).forEach(this::putAway);
		all().forEach(caravan -> goOnPaper(caravan, ticks));
	}

	/** People and places that history should leave alone for now. */
	void shield(Set<Integer> sites, Set<Integer> figures) {
		for (CaravanData.Caravan caravan : data.caravans) {
			if (caravan.trader >= 0) figures.add(caravan.trader);
			if (caravan.hired.isEmpty() && caravan.known.isEmpty()) continue;
			sites.add(caravan.home);
			sites.add(caravan.market);
		}
	}

	private void advance(CaravanData.Caravan caravan, int ticks) {
		Train train = trains.get(caravan.id);
		Road.Point at = caravan.position();
		if (train == null) {
			if (isWithin(at, NEAR)) train = Train.appear(this, level, living.story(), caravan);
			if (train == null) {
				goOnPaper(caravan, ticks);
				return;
			}
			trains.put(caravan.id, train);
		}
		if (!isWithin(at, FAR) || train.isOutOfReach()) {
			putAway(caravan.id);
			return;
		}
		double before = caravan.travelled;
		train.tick(ticks);
		if (!trains.containsKey(caravan.id)) return;
		greet(caravan, train);
		if (train.isFighting()) return;
		if (caravan.isResting()) {
			if (train.isBusy()) return;
			caravan.rest = Math.max(0, caravan.rest - ticks);
			if (caravan.rest == 0) depart(caravan);
			return;
		}
		walkedAlong(caravan, caravan.travelled - before);
		if (caravan.holdup != null && caravan.travelled >= caravan.holdup.at()) {
			if (level.getDifficulty() == Difficulty.PEACEFUL || !train.meet(caravan.holdup)) caravan.holdup = null;
		} else if (caravan.left() < 6) {
			arrive(caravan);
		}
	}

	private void walkedAlong(CaravanData.Caravan caravan, double blocks) {
		if (blocks <= 0) return;
		Road.Point at = caravan.position();
		caravan.hired.replaceAll((id, contract) -> level.getPlayerByUUID(id) instanceof ServerPlayer p && at.distance(p.getX(), p.getZ()) <= ALONGSIDE
			? contract.walking(blocks) : contract);
	}

	/** Lets this much time pass for a caravan that nobody sees. */
	private void goOnPaper(CaravanData.Caravan caravan, int ticks) {
		int left = ticks;
		while (left > 0 && data.caravans.contains(caravan)) {
			if (caravan.isResting()) {
				int used = Math.min(left, caravan.rest);
				left -= used;
				caravan.rest -= used;
				if (caravan.rest == 0) depart(caravan);
				continue;
			}
			double next = caravan.holdup == null ? caravan.way.length() : Math.min(caravan.holdup.at(), caravan.way.length());
			int used = Math.clamp((long) Math.ceil((next - caravan.travelled) / SPEED), 1, left);
			left -= used;
			caravan.travelled = Math.min(caravan.way.length(), caravan.travelled + used * SPEED);
			if (caravan.holdup != null && caravan.travelled >= caravan.holdup.at()) {
				settle(caravan);
			} else if (caravan.left() <= 0) {
				arrive(caravan);
			}
		}
	}

	/** Chance decides a fight that no player sees. */
	private void settle(CaravanData.Caravan caravan) {
		Holdup holdup = caravan.holdup;
		caravan.holdup = null;
		if (level.getDifficulty() == Difficulty.PEACEFUL) return;
		if (dice.nextDouble() < holdup.odds(caravan.guards)) {
			StoryData told = StoryData.of(level);
			if (caravan.trader >= 0 && dice.nextInt(3) == 0 && !told.isGone(caravan.trader)) {
				told.add(new Deed(Deed.Kind.DIED, caravan.trader, -1, living.story().year(), ""));
			}
			lose(caravan, holdup, "");
		} else if (caravan.guards > 0 && dice.nextBoolean()) {
			caravan.guards--;
		}
	}

	private void arrive(CaravanData.Caravan caravan) {
		caravan.travelled = caravan.way.length();
		caravan.holdup = null;
		caravan.rest = caravan.homeward ? AT_HOME : MARKET_DAYS;
		Road.Point at = caravan.position();
		String goal = nameOf(caravan.goal());
		boolean guarded = false;
		for (Map.Entry<UUID, CaravanData.Contract> hired : caravan.hired.entrySet()) {
			if (level.getPlayerByUUID(hired.getKey()) instanceof ServerPlayer player) guarded |= settleUp(caravan, player, hired.getValue());
		}
		// History learns of a guarded one, and what it brought, in settleUp.
		int market = caravan.goal();
		if (!guarded) untold.add(() -> living.unload(market));
		for (ServerPlayer player : level.players()) {
			if (!caravan.hired.containsKey(player.getUUID()) && at.distance(player.getX(), player.getZ()) < NEAR) {
				boolean own = living.forts().at(caravan.goal()).isPresent();
				tell(player, "The caravan from " + nameOf(caravan.from()) + " has reached " + goal + "." + (own ? " The traders wait by the bell." : ""),
					own ? ChatFormatting.GOLD : ChatFormatting.GRAY);
			}
		}
		caravan.hired.clear();
		if (caravan.homeward && !trains.containsKey(caravan.id)) dissolve(caravan);
	}

	/** Pays a guard who came all the way, or most of it. False if they did not. */
	private boolean settleUp(CaravanData.Caravan caravan, ServerPlayer player, CaravanData.Contract contract) {
		Road.Point at = caravan.position();
		String goal = nameOf(caravan.goal());
		double share = contract.walked() / Math.max(1, caravan.way.length() - contract.from());
		if (share < LEAST_WALKED || at.distance(player.getX(), player.getZ()) > NEAR) {
			tell(player, "The caravan has reached " + goal + " without you. They pay only those who walk along.", ChatFormatting.GRAY);
			return false;
		}
		int pay = Math.max(1, (int) Math.round(contract.pay() * Math.min(1, share * 1.1)));
		Money.give(player, Coins.silver(pay));
		Standing.earn(player, caravan.civ, contract.fought() ? THANKS_FOR_FIGHTING : THANKS);
		if (caravan.trader >= 0) Society.befriend(player, caravan.trader, contract.fought() ? 20 : 10, "You kept my caravan safe.");
		EverydaySkills.keptPromise(player);
		player.giveExperiencePoints(10 + pay);
		tell(player, "The caravan has reached " + goal + ". " + traderName(caravan) + " thanks you and pays you " + Coins.silverWords(pay) + ".", ChatFormatting.GOLD);
		String name = Legends.nameOf(player);
		int from = caravan.from(), to = caravan.goal();
		untold.add(() -> living.guardCaravan(from, to, contract.fought(), name));
		return true;
	}

	/** Leaves the place where it rested, or breaks up if it is home again. */
	private void depart(CaravanData.Caravan caravan) {
		if (caravan.homeward) {
			// People do not turn into thin air.
			if (trains.containsKey(caravan.id)) caravan.rest = 100;
			else dissolve(caravan);
			return;
		}
		living.forts().bargains().departing(caravan);
		caravan.homeward = true;
		caravan.way = caravan.way.reversed();
		caravan.travelled = 0;
		caravan.seed++;
		caravan.sold.clear();
		caravan.holdup = roll(caravan, !caravan.hired.isEmpty());
		trainOf(caravan).ifPresent(Train::packUp);
		for (UUID id : caravan.hired.keySet()) {
			if (level.getPlayerByUUID(id) instanceof ServerPlayer player) tell(player, "The caravan sets out for " + nameOf(caravan.home) + ".", ChatFormatting.GOLD);
		}
	}

	/** Goes back to where it came from, because it is not welcome any more. */
	private void turnBack(CaravanData.Caravan caravan) {
		double done = caravan.travelled;
		for (UUID id : caravan.hired.keySet()) {
			if (level.getPlayerByUUID(id) instanceof ServerPlayer player) {
				tell(player, "The caravan turns back. It is not welcome in " + nameOf(caravan.market) + " any more, and you are free of your promise.", ChatFormatting.GOLD);
			}
		}
		caravan.hired.clear();
		caravan.homeward = true;
		caravan.way = caravan.way.reversed();
		caravan.travelled = Math.max(0, caravan.way.length() - done);
		caravan.rest = 0;
		caravan.holdup = null;
	}

	/** Its people go home, and nobody hears of it again. */
	private void dissolve(CaravanData.Caravan caravan) {
		putAway(caravan.id);
		remove(caravan);
	}

	private void remove(CaravanData.Caravan caravan) {
		caravan.known.forEach((player, marker) -> MapMarkers.of(level).remove(player, marker));
		data.caravans.remove(caravan);
		data.setDirty();
		if (caravan.trader < 0) return;
		StoryData.of(level).away.remove(caravan.trader);
		if (living.embodiedAt(caravan.trader) != caravan.home) living.disembodied(caravan.trader);
		living.upkeep().refresh(caravan.home);
	}

	/** @param holdup who did it, or null if nobody knows */
	private void lose(CaravanData.Caravan caravan, Holdup holdup, String robber) {
		if (holdup != null && holdup.site() >= 0) {
			for (Wares.Lot lot : left(caravan)) data.loot.add(new CaravanData.Loot(holdup.site(), lot.item(), lot.count()));
		}
		for (UUID id : caravan.hired.keySet()) {
			if (level.getPlayerByUUID(id) instanceof ServerPlayer player && !Legends.nameOf(player).equals(robber)) {
				tell(player, "The caravan that you promised to guard is lost.", ChatFormatting.RED);
			}
		}
		String cause = holdup == null ? "" : switch (holdup.kind()) {
			case ANIMALS -> "animals";
			case UNDEAD -> "undead";
			case BANDITS -> "bandits";
			case PATROL -> "patrol";
		};
		int from = caravan.from(), to = caravan.goal(), who = holdup == null ? -1 : holdup.who(), camp = holdup == null ? -1 : holdup.site();
		untold.add(() -> living.loseCaravan(from, to, cause, who, camp, robber));
		remove(caravan);
	}

	/** Takes the goods from a caravan whose traders gave them up. */
	void rob(CaravanData.Caravan caravan, ServerPlayer player) {
		Train train = trains.get(caravan.id);
		for (Wares.Lot lot : left(caravan)) train.trader().spawnAtLocation(level, Train.stack(level, lot));
		Money.stacks(Coins.silver(20 + dice.nextInt(30)), Names.title(living.story().history().entityName(caravan.civ))).forEach(coins -> train.trader().spawnAtLocation(level, coins));
		Crime.robbed(player, caravan.civ);
		Standing.change(player, caravan.civ, ROBBED);
		if (caravan.trader >= 0) Society.befriend(player, caravan.trader, ROBBED_ME, "You robbed me on the road.");
		release(caravan);
		lose(caravan, null, Legends.nameOf(player));
	}

	/** Its bodies stay for as long as someone sees them, but no longer belong to a caravan. */
	private void release(CaravanData.Caravan caravan) {
		Train train = trains.remove(caravan.id);
		if (train != null) leftovers.addAll(train.letGo());
	}

	void leaveBehind(List<Mob> mobs) { leftovers.addAll(mobs); }

	/** Call when anything dies. */
	void died(LivingEntity entity, DamageSource source) {
		Train train = trains.values().stream().filter(t -> t.has(entity)).findFirst().orElse(null);
		if (train == null) return;
		CaravanData.Caravan caravan = train.caravan;
		ServerPlayer killer = source.getEntity() instanceof ServerPlayer p ? p : null;
		if (killer != null && train.isPackAnimal(entity)) {
			Crime.robbed(killer, caravan.civ);
			train.fightBack(killer);
		}
		if (entity != train.trader()) return;
		Holdup holdup = train.isFighting() && killer == null ? caravan.holdup : null;
		boolean seen = killer != null && !train.guards().isEmpty();
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(entity) < NEAR && player != killer) tell(player, traderName(caravan) + " is dead, and the caravan from " + nameOf(caravan.from()) + " is lost.", ChatFormatting.RED);
		}
		// Robbers take the animals along. Otherwise, whoever finds them can keep them.
		if (holdup == null || !holdup.isRobbery()) train.loosenAnimals();
		release(caravan);
		lose(caravan, holdup, seen ? Legends.nameOf(killer) : "");
	}

	/** A fight on the road is over, and the traders are alive. */
	void held(CaravanData.Caravan caravan, Set<UUID> helpers) {
		caravan.holdup = null;
		for (UUID id : helpers) {
			if (!(level.getPlayerByUUID(id) instanceof ServerPlayer player)) continue;
			caravan.hired.computeIfPresent(id, (k, contract) -> contract.fighting());
			if (!caravan.hired.containsKey(id)) {
				Standing.earn(player, caravan.civ, THANKS_FOR_FIGHTING);
				if (caravan.trader >= 0) Society.befriend(player, caravan.trader, 15, "You helped me on the road.");
			}
			tell(player, traderName(caravan) + ": We owe you our lives. Let us get away from here.", ChatFormatting.GOLD);
		}
	}

	/** Someone used a body that belongs to a caravan. Null if it does not. */
	InteractionResult use(ServerPlayer player, Entity entity, InteractionHand hand) {
		Train train = trains.values().stream().filter(t -> t.has(entity)).findFirst().orElse(null);
		if (train == null) return null;
		if (train.isPackAnimal(entity)) {
			player.sendOverlayMessage(Component.literal("It belongs to the traders."));
			return InteractionResult.SUCCESS;
		}
		if (entity != train.trader()) return null;
		if (hand != InteractionHand.MAIN_HAND) return InteractionResult.SUCCESS;
		new CaravanTalk(this, level, living.story(), player, train).talk(player.isShiftKeyDown());
		return InteractionResult.SUCCESS;
	}

	/** Returns false if the speaker is no trader on the road. */
	boolean replied(ServerPlayer player, Entity speaker, String reply) {
		Train train = trains.values().stream().filter(t -> t.trader() == speaker).findFirst().orElse(null);
		if (train == null) return false;
		new CaravanTalk(this, level, living.story(), player, train).reply(reply);
		return true;
	}

	/** Has a player walk along from now on. */
	void hire(CaravanData.Caravan caravan, ServerPlayer player) {
		caravan.hired.put(player.getUUID(), new CaravanData.Contract(payFor(caravan), caravan.isResting() ? 0 : caravan.travelled, 0, false));
		// While it rests, this is decided when it leaves.
		if (!caravan.isResting() && caravan.holdup == null) caravan.holdup = roll(caravan, true);
		note(caravan, player);
		data.setDirty();
	}

	/** Emeralds for guarding it on the rest of its way, or on the way home if it is in a market. */
	static int payFor(CaravanData.Caravan caravan) { return Holdup.pay(caravan.isResting() ? caravan.way.length() : caravan.left()); }

	/** What someone in this town says about a caravan that the player has not heard of. It goes on their map. */
	Optional<String> hearsay(ServerPlayer player, int town) {
		CaravanData.Caravan caravan = data.caravans.stream().filter(c -> !c.known.containsKey(player.getUUID()) && !c.hired.containsKey(player.getUUID()))
			.filter(c -> c.market == town && !c.homeward || c.home == town && !(c.homeward && c.isResting()))
			.min(Comparator.comparingDouble(c -> c.position().distance(player.getX(), player.getZ()))).orElse(null);
		if (caravan == null) return Optional.empty();
		Road.Point at = caravan.position();
		boolean marked = note(caravan, player);
		String where = " It is " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ()) + " now." + (marked ? " I will mark it on your map." : "");
		if (caravan.market == town) {
			return Optional.of(caravan.isResting() ? "Traders from " + nameOf(caravan.home) + " are in town. They will not stay long."
				: "We expect a caravan from " + nameOf(caravan.home) + "." + where);
		}
		String leader = caravan.trader < 0 ? "Our caravan" : traderName(caravan) + " leads our caravan, which";
		return Optional.of(leader + (caravan.homeward ? " is on the way back from " : caravan.isResting() ? " trades in " : " is on the way to ") + nameOf(caravan.market) + "." + where);
	}

	/** Puts it on the player's map. False if there is no room. */
	private boolean note(CaravanData.Caravan caravan, ServerPlayer player) {
		if (caravan.known.getOrDefault(player.getUUID(), MapMarker.NEW) != MapMarker.NEW) return true;
		MapMarkers markers = MapMarkers.of(level);
		Road.Point at = caravan.position();
		boolean saved = markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, "Caravan from " + nameOf(caravan.home), at.x(), heightAt(at), at.z(), MapMarker.Color.LIGHT_BLUE, true));
		caravan.known.put(player.getUUID(), saved ? markers.of(player.getUUID()).getLast().id() : MapMarker.NEW);
		data.setDirty();
		return saved;
	}

	/** Nobody waits for this player any more, or marks a caravan on their map. */
	void forget(ServerPlayer player) {
		for (CaravanData.Caravan caravan : data.caravans) {
			caravan.hired.remove(player.getUUID());
			Integer marker = caravan.known.remove(player.getUUID());
			if (marker != null) MapMarkers.of(level).remove(player.getUUID(), marker);
		}
		data.setDirty();
	}

	/** Moves its markers along. */
	private void mark(CaravanData.Caravan caravan) {
		MapMarkers markers = MapMarkers.of(level);
		Road.Point at = caravan.position();
		caravan.known.replaceAll((player, id) -> {
			if (id == MapMarker.NEW) return id;
			// Players can take a marker away.
			MapMarker marker = markers.of(player).stream().filter(m -> m.id() == id).findFirst().orElse(null);
			if (marker == null) return MapMarker.NEW;
			if (marker.x() != at.x() || marker.z() != at.z()) markers.save(player, marker.at(at.x(), heightAt(at), at.z()));
			return id;
		});
	}

	/** For the journal. */
	List<AdventurerView.Promise> promises(ServerPlayer player) {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		for (CaravanData.Caravan caravan : data.caravans) {
			CaravanData.Contract contract = caravan.hired.get(player.getUUID());
			if (contract == null) continue;
			boolean waits = caravan.isResting();
			int goal = waits ? caravan.home : caravan.goal();
			Road.Point at = caravan.position();
			promises.add(new AdventurerView.Promise("Guard a caravan to " + nameOf(goal), traderName(caravan), nameOf(caravan.home),
				(waits ? "Stay near. We leave soon, and I will pay you " : "Walk with us all the way, and I will pay you ") + Coins.silverWords(contract.pay()) + ".",
				AdventurerView.State.OPEN, goal, "The caravan is " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ())));
		}
		return promises;
	}

	/** The first time a player sees a caravan, they learn whose it is. */
	private void greet(CaravanData.Caravan caravan, Train train) {
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(train.trader()) > 40 || !train.meets(player) || caravan.hired.containsKey(player.getUUID())) continue;
			tell(player, caravan.isResting() ? "Traders from " + nameOf(caravan.homeward ? caravan.home : caravan.from()) + " are here with their goods."
				: "A caravan from " + nameOf(caravan.from()) + " is on its way to " + nameOf(caravan.goal()) + ".", ChatFormatting.GRAY);
		}
	}

	/** What robbers took is in their camp the next time someone comes there. */
	private void stow() {
		for (CaravanData.Loot loot : List.copyOf(data.loot)) {
			StoryLevel.PlacedSite camp = living.story().place(loot.camp()).orElse(null);
			if (camp == null || living.story().plotsOf(loot.camp()).isEmpty()) {
				data.loot.remove(loot);
				continue;
			}
			BlockPos hoard = Stores.hoardAt(living.story(), camp);
			if (!StoryData.of(level).isPopulated(loot.camp()) || !level.isPositionEntityTicking(hoard)) continue;
			Container chest = Stores.chest(level, hoard);
			Stores.put(chest, Train.item(loot.item(), loot.count()));
			data.loot.remove(loot);
		}
	}

	/** Once a minute: new caravans set out, and those that lost their welcome turn back. */
	private void schedule() {
		Commerce trade = commerce();
		for (CaravanData.Caravan caravan : all()) {
			if (trade.holderOf(caravan.home).isEmpty()) dissolve(caravan);
			else if (!caravan.homeward && !trade.mayTrade(caravan.home, caravan.market)) turnBack(caravan);
		}
		for (ServerPlayer player : level.players()) {
			visitFort(player, trade);
			Coord tile = WorldScale.of(living.story().world()).tileAt(player.getBlockX(), player.getBlockZ());
			List<Site> towns = trade.around(tile.x(), tile.y(), Commerce.REACH);
			Set<Integer> ids = new HashSet<>();
			towns.forEach(t -> ids.add(t.id()));
			int wanted = towns.size() < 2 ? 0 : Math.clamp(towns.size() / 2, 1, MOST);
			long there = data.caravans.stream().filter(c -> ids.contains(c.home) || ids.contains(c.market)).count();
			// When a world begins, some have long been on the road.
			for (long i = there; i < (seeded ? Math.min(wanted, there + 1) : wanted); i++) setOut(towns, trade);
		}
		if (!level.players().isEmpty()) seeded = true;
	}

	private void setOut(List<Site> towns, Commerce trade) {
		for (int attempt = 0; attempt < 6; attempt++) {
			Commerce.Trip trip = trade.from(towns.get(dice.nextInt(towns.size())).id(), dice).orElse(null);
			// Where something is dear, traders make the best deals.
			List<Site> needy = dice.nextBoolean() ? List.of() : towns.stream().filter(t -> living.shortageAt(t.id()).isPresent()).toList();
			if (!needy.isEmpty()) trip = trade.to(needy.get(dice.nextInt(needy.size())).id(), dice).orElse(trip);
			if (trip == null) continue;
			if (!maySend(trip.from().id()) || isNearPlayer(trip.from().id()) && !seeded) trip = new Commerce.Trip(trip.to(), trip.from());
			int home = trip.from().id(), market = trip.to().id();
			if (!maySend(home) || data.caravans.stream().anyMatch(c -> c.home == home && c.market == market)) continue;
			Road way = wayBetween(home, market).orElse(null);
			if (way == null) continue;
			double travelled = seeded ? 0 : dice.nextDouble() * 0.8 * way.length();
			if (isWithin(way.at(travelled), UNSEEN)) continue;
			send(home, market, way, travelled);
			return;
		}
	}

	private boolean isNearPlayer(int site) { return isWithin(center(site), UNSEEN); }

	/** People in a player's own place have other work. */
	private boolean maySend(int home) { return StoryData.of(level).founding(home).isEmpty(); }

	private void visitFort(ServerPlayer player, Commerce trade) {
		StoryLevel.PlacedSite place = living.story().placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		if (place == null || living.forts().at(place.site().id()).isEmpty()) return;
		int fort = place.site().id();
		long now = level.getGameTime(), last = data.visits.computeIfAbsent(fort, id -> now - BETWEEN_VISITS + BEFORE_FIRST_VISIT);
		FortData.Fort own = living.forts().at(fort).orElseThrow();
		double share = own.noble == null ? 1 : own.noble.rank.waiting();
		if (now - last < BETWEEN_VISITS * share || data.caravans.stream().anyMatch(c -> c.market == fort)) return;
		visit(fort, trade);
	}

	/** Sends traders to a place, already near it. Empty if nobody can come. */
	Optional<CaravanData.Caravan> visit(int market, Commerce trade) {
		FortData.Fort fort = living.forts().at(market).filter(f -> !f.deals.isEmpty()).orElse(null);
		for (int attempt = 0; attempt < 12; attempt++) {
			Commerce.Trip trip = trade.to(market, dice).orElse(null);
			if (trip == null || !maySend(trip.from().id())) continue;
			// Those who have a deal come first.
			if (fort != null && attempt < 8 && !Bargains.isPartner(fort, trade.holderOf(trip.from().id()).orElseThrow().id())) continue;
			Road way = wayBetween(trip.from().id(), market).orElse(null);
			if (way == null) continue;
			data.visits.put(market, level.getGameTime());
			return Optional.of(send(trip.from().id(), market, way, Math.max(0, way.length() - APPROACH)));
		}
		return Optional.empty();
	}

	/** For the command: a caravan that soon comes by. In a town, it comes to trade. */
	boolean summon(ServerPlayer player) {
		Commerce trade = commerce();
		StoryLevel.PlacedSite here = living.story().placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		if (here != null && trade.holderOf(here.site().id()).isPresent()) {
			return visit(here.site().id(), trade).map(c -> {
				c.travelled = Math.max(c.travelled, c.way.length() - 160);
				return c;
			}).isPresent();
		}
		Coord tile = WorldScale.of(living.story().world()).tileAt(player.getBlockX(), player.getBlockZ());
		List<Site> towns = new ArrayList<>(trade.around(tile.x(), tile.y(), Commerce.REACH));
		Collections.shuffle(towns, dice);
		for (Site home : towns) {
			Commerce.Trip trip = trade.from(home.id(), dice).orElse(null);
			if (trip == null || !maySend(home.id())) continue;
			Road before = wayBetween(center(home.id()), new Road.Point(player.getBlockX(), player.getBlockZ())).orElse(null);
			Road after = wayBetween(new Road.Point(player.getBlockX(), player.getBlockZ()), center(trip.to().id())).orElse(null);
			if (before == null || after == null) continue;
			List<Road.Point> points = new ArrayList<>(before.points());
			points.addAll(after.points().subList(1, after.points().size()));
			send(home.id(), trip.to().id(), new Road(points), Math.max(0, before.length() - 70));
			return true;
		}
		return false;
	}

	/** Adds a caravan that has come this far. */
	CaravanData.Caravan send(int home, int market, Road way, double travelled) {
		Commerce trade = commerce();
		CaravanData.Caravan caravan = new CaravanData.Caravan(data.nextId(), home, market, trade.holderOf(home).orElseThrow().id(),
			traderFrom(home), way, dice.nextLong() >>> 1);
		caravan.guards = 2 + dice.nextInt(2);
		caravan.animals = 2 + dice.nextInt(2);
		caravan.travelled = travelled;
		caravan.holdup = roll(caravan, false);
		data.caravans.add(caravan);
		data.setDirty();
		if (caravan.trader >= 0) {
			StoryData.of(level).away.add(caravan.trader);
			// Their body at home goes, as if they had moved.
			living.embodied(caravan.trader, market);
		}
		return caravan;
	}

	/** Someone grown up whom nobody needs at home, a craftsman if there is one. Or -1. */
	private int traderFrom(int home) {
		StoryLevel story = living.story();
		StoryData told = StoryData.of(level);
		Set<Integer> needed = new HashSet<>();
		story.questMaker().open(told.deeds()).forEach(q -> needed.add(q.giverId()));
		data.caravans.forEach(c -> needed.add(c.trader));
		List<HistoricalFigure> people = new ArrayList<>(story.residents().of(home).stream().limit(Inhabitants.MAX_PEOPLE)
			.filter(f -> f.isAlive() && !f.name().isBlank() && !Needs.isChild(f, story.year()) && !Beasts.isBeast(f) && !Outlaws.isBandit(story.history(), f))
			.filter(f -> !told.isGone(f.id()) && !needed.contains(f.id()) && !story.residents().isLeader(f) && !Curses.isMask(f) && !Companions.isCompanion(level, f.id()))
			.filter(f -> living.madnessOf(f.id()).isEmpty() && (living.embodiedAt(f.id()) < 0 || living.embodiedAt(f.id()) == home)).toList());
		// A town with few people keeps them.
		if (people.size() < 3) return -1;
		Collections.shuffle(people, dice);
		return people.stream().filter(f -> !Goods.tradeOf(f).isEmpty()).findFirst().orElse(people.getFirst()).id();
	}

	private Holdup roll(CaravanData.Caravan caravan, boolean guarded) {
		StoryLevel story = living.story();
		var route = caravan.way.toRoute();
		List<List<Peril>> perils = new Danger(story.history(), story.territory(), civ -> commerce().isHostile(caravan.civ, civ)).along(route);
		return Holdup.roll(story.history(), route, perils, caravan.travelled, guarded, dice).orElse(null);
	}

	Optional<Road> wayBetween(int from, int to) { return wayBetween(center(from), center(to)); }

	Optional<Road> wayBetween(int from, Road.Point to) { return wayBetween(center(from), to); }

	private Optional<Road> wayBetween(Road.Point from, Road.Point to) {
		if (from.equals(to)) return Optional.empty();
		return new Pathfinder(living.story().world()).find(from.x(), from.z(), to.x(), to.z(), false).map(route -> Road.along(route, this::landAt));
	}

	/** Where caravans set out and trade: on the square, before the gate, or by the bell of a player's own place. */
	private Road.Point center(int site) {
		BlockPos square = Arrival.meetingPoint(living.story().place(site).orElseThrow());
		return new Road.Point(square.getX(), square.getZ());
	}

	private Road.Land landAt(int x, int z) {
		DfTerrain terrain = ExportTerrain.of(level).map(ExportTerrain::terrain).orElse(null);
		if (terrain == null) return living.story().dry().at(x, z) > living.story().ground().at(x, z) ? Road.Land.WET : Road.Land.DRY;
		Column column = terrain.column(x, z);
		if (column.feature() == Column.Feature.ROAD || column.feature() == Column.Feature.BRIDGE) return Road.Land.ROAD;
		return column.isWater() || column.feature() == Column.Feature.CRATER ? Road.Land.WET : Road.Land.DRY;
	}

	Commerce commerce() {
		StoryLevel story = living.story();
		if (tradedIn != story) {
			tradedIn = story;
			commerce = new Commerce(story.history());
		}
		return commerce;
	}

	/** What it sells: goods from where it set out last. */
	List<Wares.Lot> sold(CaravanData.Caravan caravan) { return Wares.sold(peopleOf(caravan.from()), caravan.seed); }

	List<Wares.Lot> wanted(CaravanData.Caravan caravan) { return Wares.wanted(peopleOf(caravan.from()), caravan.seed); }

	/** One of each thing it still has. */
	List<Wares.Lot> left(CaravanData.Caravan caravan) {
		List<Wares.Lot> lots = sold(caravan), left = new ArrayList<>();
		for (int i = 0; i < lots.size(); i++) {
			if (caravan.sold.getOrDefault(i, 0) < lots.get(i).stock()) left.add(lots.get(i));
		}
		return left;
	}

	String peopleOf(int site) { return living.story().history().site(site).map(s -> Goods.peopleOf(living.story().history(), s)).orElse("HUMAN"); }

	String nameOf(int site) { return Names.title(living.story().history().siteName(site)); }

	Optional<HistoricalFigure> traderOf(CaravanData.Caravan caravan) { return Optional.ofNullable(living.story().world().figure(caravan.trader)); }

	String traderName(CaravanData.Caravan caravan) { return traderOf(caravan).map(f -> Names.title(f.name())).orElse("The trader"); }

	static void tell(ServerPlayer player, String words, ChatFormatting color) {
		player.sendSystemMessage(Component.literal(words).withStyle(color));
	}

	private void give(ServerPlayer player, ItemStack stack) {
		if (!player.addItem(stack)) player.spawnAtLocation(level, stack);
	}

	private void putAway(int id) {
		Train train = trains.remove(id);
		if (train != null) train.putAway();
	}

	private int heightAt(Road.Point at) { return living.story().dry().at(at.x(), at.z()) + 1; }

	private boolean isWithin(Road.Point at, int blocks) {
		return level.players().stream().anyMatch(p -> at.distance(p.getX(), p.getZ()) < blocks);
	}
}
