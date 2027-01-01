package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Builder;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.Stores;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

/** Finds places for what people do between their errands: a circle on the square, a garden, their own doorstep. */
final class Pastimes {
	private static final Set<TownPlan.Use> PUBLIC = EnumSet.of(TownPlan.Use.TAVERN, TownPlan.Use.TEMPLE, TownPlan.Use.LIBRARY, TownPlan.Use.HALL, TownPlan.Use.MARKET, TownPlan.Use.TRADE);
	private static final int LONGEST_WALK = 1200;
	/** How many stand in one circle, and how far from its middle. */
	private static final int CIRCLE = 4;
	private static final double AROUND = 1.5;
	private static final int OLD = 60;

	/** Where somebody lives or works, which does not change while they are loaded. */
	private record Station(int site, StoryLevel story, StoryLevel.PlacedPlot home, boolean keeper, Nature nature, boolean old) {}

	private static final Map<Villager, Station> STATIONS = new WeakHashMap<>();

	private Pastimes() {}

	private static Station stationOf(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Villager villager) {
		Station known = STATIONS.get(villager);
		if (known != null && known.story == story && known.site == place.site().id()) return known;
		int figure = NamedCreatures.figureId(villager);
		boolean keeper = figure < 0 && villager.entityTags().contains(Stores.STAFF_TAG);
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
		StoryLevel.PlacedPlot home;
		if (keeper) {
			home = plots.stream().filter(p -> p.plot().use() != TownPlan.Use.GUILD && !Builder.barrels(p.plot()).isEmpty())
				.min(Comparator.comparingDouble(p -> p.at(0, 1, 0).distSqr(villager.blockPosition()))).orElse(null);
		} else {
			home = plots.stream().filter(p -> p.plot().ownerId() == figure && figure >= 0 && p.plot().use() != TownPlan.Use.TEMPLE).findFirst().orElse(null);
			List<StoryLevel.PlacedPlot> homes = plots.stream().filter(p -> p.plot().use() == TownPlan.Use.HOME && !story.isDeserted(p) && !story.isOwned(p)).toList();
			if (home == null && !homes.isEmpty()) home = homes.get(Math.floorMod(seed(villager), homes.size()));
		}
		HistoricalFigure person = story.world().figure(figure);
		Station now = new Station(place.site().id(), story, home, keeper, natureOf(story, villager), person != null && person.birthYear() >= 0 && story.year() - person.birthYear() >= OLD && person.race().equalsIgnoreCase("HUMAN"));
		STATIONS.put(villager, now);
		return now;
	}

	/** The same for as long as this body is in the world. */
	private static int seed(Villager villager) {
		int figure = NamedCreatures.figureId(villager);
		return figure >= 0 ? figure : villager.getUUID().hashCode();
	}

	/** Also works for those who live nowhere. */
	static Nature natureOf(StoryLevel story, Villager villager) {
		HistoricalFigure person = story == null ? null : story.world().figure(NamedCreatures.figureId(villager));
		if (person != null) return Nature.of(person.id(), person.race(), Goods.tradeOf(person));
		return Nature.of(seed(villager), raceOf(story, villager), "");
	}

	static String raceOf(StoryLevel story, Villager villager) {
		HistoricalFigure person = story == null ? null : story.world().figure(NamedCreatures.figureId(villager));
		return person != null ? person.race() : story == null ? "HUMAN" : story.history().entity(MobRoles.civilizationOf(villager)).map(e -> e.race()).filter(r -> !r.isEmpty()).orElse("HUMAN");
	}

	/** Gives somebody who has nothing else to do a place to be. Null if there is none right now. */
	static Outing choose(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Villager villager) {
		Station station = stationOf(level, story, place, villager);
		RandomSource random = level.getRandom();
		int time = (int) Math.floorMod(level.getDefaultClockTime(), 24_000L);
		if (Pastime.isNight(time)) {
			Outing rest = station.home == null ? null : toBed(level, station);
			// Where there is no house, Minecraft may have found them a bed.
			if (rest != null || villager.getBrain().hasMemoryValue(MemoryModuleType.HOME)) return rest;
		}
		boolean wet = level.isRaining() && !place.plan().underground();
		Set<Pastime> possible = EnumSet.of(Pastime.INDOORS, Pastime.DOORSTEP);
		if (!station.keeper) {
			possible.addAll(EnumSet.of(Pastime.GATHER, Pastime.STROLL, Pastime.SHOP));
			if (villager.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE)) possible.add(Pastime.WORK);
			if (!story.yards(place).isEmpty()) possible.add(Pastime.GARDEN);
		}
		Pastime pastime = Pastime.pick(station.nature, possible, time, wet, random.nextInt(1 << 16));
		Outing outing = find(level, story, place, villager, station, pastime, time);
		// A full house or an overgrown garden is no reason to stand around.
		if (outing == null && !wet && !Pastime.isNight(time)) outing = find(level, story, place, villager, station, Pastime.DOORSTEP, time);
		if (outing != null) outing.speed = station.nature.pace(villager.isBaby(), station.old);
		return outing;
	}

	private static Outing find(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Villager villager, Station station, Pastime pastime, int time) {
		RandomSource random = level.getRandom();
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
		int stay = pastime.stay(station.nature, random.nextInt(1 << 16));
		long giveUp = level.getGameTime() + LONGEST_WALK;
		switch (pastime) {
			case WORK -> {
				GlobalPos bench = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElse(null);
				if (bench == null || bench.dimension() != level.dimension() || !bench.pos().closerThan(villager.blockPosition(), 96)) return null;
				for (int tries = 0; tries < 8; tries++) {
					BlockPos spot = bench.pos().offset(random.nextInt(3) - 1, 0, random.nextInt(3) - 1);
					if (isFree(level, spot)) return new Outing(null, pastime, Vec3.atBottomCenterOf(spot), Vec3.atCenterOf(bench.pos()), null, null, stay, giveUp);
				}
				return null;
			}
			case GATHER -> { return gather(level, story, place, pastime, stay, giveUp); }
			case STROLL -> {
				StoryLevel.PlacedPlot sight = pick(random, plots.stream().filter(p -> PUBLIC.contains(p.plot().use()) || p.plot().use() == TownPlan.Use.GATE || p.plot().use() == TownPlan.Use.TOWER).toList());
				if (sight == null) sight = pick(random, plots);
				return sight == null ? null : before(level, sight, pastime, 3 + random.nextInt(3), stay, giveUp, false);
			}
			case DOORSTEP -> {
				if (station.home != null) return before(level, station.home, pastime, 1, stay, giveUp, true);
				StoryLevel.PlacedPlot house = pick(random, plots);
				return house == null ? null : before(level, house, pastime, 2, stay, giveUp, true);
			}
			case GARDEN -> {
				List<TownPlan.Open> yards = story.yards(place);
				TownPlan.Open yard = yards.get(random.nextInt(yards.size()));
				for (int tries = 0; tries < 10; tries++) {
					int x = place.centerX() + yard.x() + random.nextInt(9) - 4, z = place.centerZ() + yard.z() + random.nextInt(9) - 4;
					BlockPos spot = outside(level, story, x, z);
					if (spot != null) return new Outing(null, pastime, Vec3.atBottomCenterOf(spot), Vec3.atBottomCenterOf(spot).add(random.nextInt(3) - 1, 0, random.nextBoolean() ? 1 : -1), null, null, stay, giveUp);
				}
				return null;
			}
			case SHOP -> {
				StoryLevel.PlacedPlot shop = pick(random, plots.stream().filter(p -> p.plot().use() == TownPlan.Use.MARKET || p.plot().use() == TownPlan.Use.TRADE).toList());
				return shop == null ? null : inside(level, shop, pastime, stay, giveUp);
			}
			default -> {
				StoryLevel.PlacedPlot house = station.home;
				if (!station.keeper && !Pastime.isNight(time) && (house == null || random.nextInt(3) == 0)) {
					StoryLevel.PlacedPlot open = pick(random, plots.stream().filter(p -> PUBLIC.contains(p.plot().use())).toList());
					if (open != null) house = open;
				}
				return house == null ? null : inside(level, house, pastime, stay, giveUp);
			}
		}
	}

	/** A bed in their house that nobody else has taken. */
	private static Outing toBed(ServerLevel level, Station station) {
		StoryLevel.PlacedPlot house = station.home;
		TownPlan.Plot plot = house.plot();
		BlockPos low = new BlockPos(house.x() - plot.reachX(), house.floorY() + 1, house.z() - plot.reachZ()), high = new BlockPos(house.x() + plot.reachX(), house.floorY() + plot.height(), house.z() + plot.reachZ());
		for (BlockPos at : BlockPos.betweenClosed(low, high)) {
			if (!level.isLoaded(at)) return null;
			BlockState state = level.getBlockState(at);
			if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD || state.getValue(BedBlock.OCCUPIED)) continue;
			BlockPos bed = at.immutable();
			if (Routines.outings().stream().anyMatch(o -> bed.equals(o.bed))) continue;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos spot = bed.relative(side);
				if (!isFree(level, spot)) spot = spot.relative(state.getValue(BedBlock.FACING).getOpposite());
				if (!isFree(level, spot)) continue;
				Outing outing = new Outing(null, Pastime.INDOORS, Vec3.atBottomCenterOf(spot), Vec3.atCenterOf(bed), where -> house.contains(where.x, where.y, where.z),
					Vec3.atBottomCenterOf(house.at(0, 1, plot.depth() / 2 + 1)), 400, level.getGameTime() + LONGEST_WALK);
				outing.bed = bed;
				outing.speed = station.nature.pace(false, station.old);
				return outing;
			}
		}
		return null;
	}

	/** They are there. Whoever did not find the way up the stairs gets there unseen. */
	static boolean sleep(ServerLevel level, Villager villager, Outing outing) {
		if (!villager.position().closerThan(Vec3.atCenterOf(outing.bed), 4) && level.getNearestPlayer(villager, 16) != null) return false;
		BlockState state = level.getBlockState(outing.bed);
		return state.getBlock() instanceof BedBlock && !state.getValue(BedBlock.OCCUPIED) && villager.startSleeping(outing.bed);
	}

	private static StoryLevel.PlacedPlot pick(RandomSource random, List<StoryLevel.PlacedPlot> plots) { return plots.isEmpty() ? null : plots.get(random.nextInt(plots.size())); }

	static Outing inside(ServerLevel level, StoryLevel.PlacedPlot house, Pastime pastime, int stay, long giveUp) {
		BlockPos spot = Routines.spotIn(level, house, Need.COMPANY);
		if (spot == null) return null;
		return new Outing(null, pastime, Vec3.atBottomCenterOf(spot), Vec3.atCenterOf(house.at(0, 2, 0)), Routines.insideOf(house, Need.COMPANY), Vec3.atBottomCenterOf(house.at(0, 1, house.plot().depth() / 2 + 1)), stay, giveUp);
	}

	/** In front of a building, and never right in its doorway. */
	private static Outing before(ServerLevel level, StoryLevel.PlacedPlot house, Pastime pastime, int away, int stay, long giveUp, boolean outwards) {
		RandomSource random = level.getRandom();
		int depth = house.plot().depth() / 2;
		for (int tries = 0; tries < 8; tries++) {
			int side = (1 + random.nextInt(2)) * (random.nextBoolean() ? 1 : -1);
			BlockPos spot = settle(level, house.at(side, 1, depth + away + random.nextInt(2)));
			if (spot == null) continue;
			return new Outing(null, pastime, Vec3.atBottomCenterOf(spot), Vec3.atCenterOf(outwards ? house.at(0, 2, depth + away + 6) : house.at(0, 3, depth)), null, null, stay, giveUp);
		}
		return null;
	}

	/** Joins a circle that has room, or begins a new one. */
	private static Outing gather(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Pastime pastime, int stay, long giveUp) {
		RandomSource random = level.getRandom();
		Vec3 middle = new Vec3(place.centerX() + 0.5, 0, place.centerZ() + 0.5);
		List<Outing> standing = Routines.outings().stream().filter(o -> o.pastime == Pastime.GATHER && o.focus.subtract(middle).horizontalDistance() < place.plan().radius()).toList();
		List<Vec3> circles = standing.stream().map(o -> o.focus).distinct().filter(at -> standing.stream().filter(o -> o.focus.equals(at)).count() < CIRCLE).toList();
		if (!circles.isEmpty() && random.nextInt(5) > 0) {
			Outing joined = circle(level, pastime, circles.get(random.nextInt(circles.size())), standing, stay, giveUp);
			if (joined != null) return joined;
		}
		for (int tries = 0; tries < 12; tries++) {
			BlockPos spot;
			if (place.plan().underground()) {
				StoryLevel.PlacedPlot hall = pick(random, story.plotsOf(place.site().id()).stream().filter(p -> PUBLIC.contains(p.plot().use())).toList());
				spot = hall == null ? null : Routines.spotIn(level, hall, Need.COMPANY);
			} else {
				double angle = random.nextDouble() * Math.PI * 2, far = 4 + random.nextDouble() * 9;
				spot = outside(level, story, (int) Math.floor(middle.x + Math.cos(angle) * far), (int) Math.floor(middle.z + Math.sin(angle) * far));
			}
			if (spot == null) continue;
			Vec3 at = Vec3.atBottomCenterOf(spot).add(0, 1.4, 0);
			if (standing.stream().anyMatch(o -> o.focus.distanceToSqr(at) < 16)) continue;
			Outing first = circle(level, pastime, at, standing, stay, giveUp);
			if (first != null) return first;
		}
		return null;
	}

	private static Outing circle(ServerLevel level, Pastime pastime, Vec3 middle, List<Outing> standing, int stay, long giveUp) {
		int first = level.getRandom().nextInt(6);
		for (int i = 0; i < 6; i++) {
			double angle = (first + i) * Math.PI / 3;
			Vec3 at = new Vec3(middle.x + Math.cos(angle) * AROUND, middle.y - 1.4, middle.z + Math.sin(angle) * AROUND);
			BlockPos spot = settle(level, BlockPos.containing(at));
			if (spot == null || Math.abs(spot.getY() - at.y) > 1.1 || standing.stream().anyMatch(o -> o.spot.subtract(at).horizontalDistance() < 1.2)) continue;
			return new Outing(null, pastime, new Vec3(at.x, spot.getY(), at.z), middle, null, null, stay, giveUp);
		}
		return null;
	}

	/** The ground under the open sky, where no building stands. Null if there is no room. */
	private static BlockPos outside(ServerLevel level, StoryLevel story, int x, int z) {
		return story.isOnPlot(x, z) ? null : settle(level, new BlockPos(x, story.dry().at(x, z) + 1, z));
	}

	/** The same spot, or one a few blocks above or below it that someone can stand on. */
	private static BlockPos settle(ServerLevel level, BlockPos at) {
		if (!level.isLoaded(at)) return null;
		for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
			if (isFree(level, at.above(dy))) return at.above(dy);
		}
		return null;
	}

	private static boolean isFree(ServerLevel level, BlockPos spot) {
		if (!level.isLoaded(spot)) return false;
		return level.getBlockState(spot).getCollisionShape(level, spot).isEmpty() && level.getFluidState(spot).isEmpty() && level.getBlockState(spot.above()).getCollisionShape(level, spot.above()).isEmpty()
			&& level.getBlockState(spot.below()).isFaceSturdy(level, spot.below(), Direction.UP);
	}

	/** The nearest house that is not a ruin, to hide in. Their own if it is not much further. */
	static Outing refuge(ServerLevel level, Villager villager, Vec3 danger, long giveUp) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		StoryLevel.PlacedSite place = story == null ? null : story.placeAt(villager.getBlockX(), villager.getBlockZ()).orElse(null);
		if (place == null) return null;
		StoryLevel.PlacedPlot home = stationOf(level, story, place, villager).home;
		List<StoryLevel.PlacedPlot> near = story.plotsOf(place.site().id()).stream().filter(p -> (p.plot().use() == TownPlan.Use.HOME || PUBLIC.contains(p.plot().use())) && !story.isOwned(p))
			.sorted(Comparator.comparingDouble(p -> cost(p, p == home, villager, danger))).limit(4).toList();
		for (StoryLevel.PlacedPlot house : near) {
			Outing outing = inside(level, house, Pastime.INDOORS, Integer.MAX_VALUE, giveUp);
			if (outing != null) return outing;
		}
		return null;
	}

	private static double cost(StoryLevel.PlacedPlot house, boolean own, Villager villager, Vec3 danger) {
		Vec3 door = Vec3.atBottomCenterOf(house.at(0, 1, house.plot().depth() / 2 + 1));
		double far = door.distanceTo(villager.position());
		// Nobody runs past what they run from.
		return far - (own ? 16 : 0) + (danger != null && door.distanceTo(danger) < far ? 24 : 0);
	}
}
