package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.society.Routines;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Makes towns look as large as history says they are. Where a player watches, houses and walls go up block by block.
 * What happened while nobody was there is simply there when someone comes back.
 */
final class Growing {
	/** Marks villagers who are building, so they can be sent home after the game was closed. */
	private static final String BUILDER_TAG = "dfworlds.builder";
	private static final int BUILDERS = 2;
	/** Ticks without anybody near after which people did not wait to be watched. */
	private static final int AWAY = 1200;
	/** Steps that change nothing are passed over, but not all at once. */
	private static final int MOST_STEPS = 4000;
	/** Ticks a mob may stand in the way before it is led aside. */
	private static final int PATIENCE = 100;
	private static final int LONGEST_WALK = 600;
	/** Nothing springs up this close to a player. */
	private static final int IN_SIGHT = 16;
	private static final float SPEED = 0.6F;
	/** A wall gets this many rings of plots, so there is room inside. */
	private static final int LARGEST_WALL = 6;
	/** Places for a trading hall are saved among the houses, with numbers from here on. */
	static final int HALLS = 1000;
	/** The same for houses that players had built on their land, with the number of the {@link PropertyData.Commission}. */
	static final int BUILDS = 2000;
	/** Places for the houses of guilds, {@link Expansion#GUILD_LOTS} for each craft, one after the other. */
	static final int GUILDS = 1200;
	/** Ticks until people look again for a place for the house of a guild. */
	private static final int LOOKS = 200;

	/** Where a town can build: houses by their number in {@link Expansion#lots}, halls by {@link #HALLS} and their number in {@link Expansion#halls}, and what players ordered. */
	private record Lots(List<TownPlan.Plot> houses, List<TownPlan.Plot> halls, List<List<TownPlan.Plot>> guilds, Map<Integer, TownPlan.Plot> builds) {
		/** Null if there is no such lot any more. */
		TownPlan.Plot get(int number) {
			if (number >= BUILDS) return builds.get(number - BUILDS);
			int craft = (number - GUILDS) / Expansion.GUILD_LOTS;
			if (number >= GUILDS && craft >= guilds.size()) return null;
			List<TownPlan.Plot> from = number < HALLS ? houses : number < GUILDS ? halls : guilds.get(craft);
			int index = number < HALLS ? number : number < GUILDS ? number - HALLS : (number - GUILDS) % Expansion.GUILD_LOTS;
			return index < from.size() ? from.get(index) : null;
		}

		/** What stands there or will. */
		List<TownPlan.Plot> accepted(GrowthData.Town town) {
			return town.houses.entrySet().stream().filter(e -> e.getValue() != GrowthData.REFUSED).map(e -> get(e.getKey())).filter(Objects::nonNull).toList();
		}
	}

	/** What is being built in one town. */
	private static final class Work {
		private final boolean wall;
		private final int number;
		private final BuildingSite site;
		private int waited, walked;

		private Work(boolean wall, int number, BuildingSite site) {
			this.wall = wall;
			this.number = number;
			this.site = site;
		}
	}

	/** Sites where guilds build. Tests share a world, and change this so that its towns stay as they are. */
	static IntPredicate guildsBuild = site -> true;

	private final LivingWorld living;
	private final ServerLevel level;
	private final GrowthData data;
	private final Map<Integer, Work> works = new HashMap<>();
	private final Map<Integer, List<Villager>> builders = new HashMap<>();
	/** By site and craft. They never change, and take a while to list. */
	private final Map<Integer, List<List<TownPlan.Plot>>> guildLots = new HashMap<>();

	Growing(LivingWorld living, ServerLevel level, GrowthData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	/** What {@link StoryLevel#with} needs to know. */
	Map<Integer, StoryLevel.Growth> growth(StoryLevel story) {
		Map<Integer, StoryLevel.Growth> all = new HashMap<>();
		Map<Integer, Set<Integer>> owned = PropertyData.of(level).houses();
		GrowthData.Town untouched = new GrowthData.Town();
		Set<Integer> sites = new HashSet<>(data.towns().keySet());
		sites.addAll(owned.keySet());
		sites.forEach(site -> {
			GrowthData.Town town = data.towns().getOrDefault(site, untouched);
			Set<Integer> players = owned.getOrDefault(site, Set.of());
			StoryLevel.PlacedSite place = story.place(site).orElse(null);
			if (place == null) return;
			if (town.houses.isEmpty() && town.deserted.isEmpty() && town.rings == 0 && players.isEmpty()) return;
			Lots lots = lots(story, place);
			List<TownPlan.Plot> houses = town.houses.entrySet().stream().filter(e -> e.getValue() == GrowthData.DONE).map(e -> lots.get(e.getKey())).filter(Objects::nonNull).toList();
			if (!houses.isEmpty() || !town.deserted.isEmpty() || town.rings > 0 || !players.isEmpty()) all.put(site, new StoryLevel.Growth(houses, Set.copyOf(town.deserted.keySet()), town.fallen ? 0 : town.rings, players));
		});
		return all;
	}

	private Lots lots(StoryLevel story, StoryLevel.PlacedSite place) {
		TownPlan built = story.built().place(place.site().id()).orElse(place).plan();
		boolean village = story.isVillage(place.site());
		Map<Integer, TownPlan.Plot> builds = new HashMap<>();
		PropertyData.of(level).commissions().stream().filter(c -> c.site() == place.site().id()).forEach(c -> builds.put(c.id(), Parcels.house(built, c.x(), c.z())));
		Look look = TownPlan.lookOf(story.built().history(), place.site());
		List<List<TownPlan.Plot>> guilds = village ? List.of()
			: guildLots.computeIfAbsent(place.site().id(), id -> Arrays.stream(Craft.values()).map(craft -> Expansion.guildHouses(built, look, craft)).toList());
		return new Lots(Expansion.lots(built, village), village ? List.of() : Expansion.halls(built, place.site(), look), guilds, builds);
	}

	// --- What players own --------------------------------------------------------------------------------------------

	/** Where something stands or is being built that was not there at the export. */
	List<TownPlan.Plot> accepted(StoryLevel story, StoryLevel.PlacedSite place) {
		GrowthData.Town town = data.towns().get(place.site().id());
		return town == null ? List.of() : lots(story, place).accepted(town);
	}

	/** Rings of plots inside its wall, or 0 if it has none or it fell. */
	int wallOf(int site) {
		GrowthData.Town town = data.towns().get(site);
		return town == null || town.fallen ? 0 : town.rings;
	}

	private List<Holding> holdings(int site) { return PropertyData.of(level).at(site); }

	/** True for land that a player owns, wherever its middle is from the centre of the site. */
	private static boolean isTaken(List<Holding> holdings, StoryLevel.PlacedSite place, TownPlan.Plot lot) {
		return holdings.stream().anyMatch(h -> h.touches(place.centerX() + lot.x(), place.centerZ() + lot.z(), lot.reachX(), lot.reachZ()));
	}

	/** An empty house is made fit to live in again, because somebody bought it. */
	void open(StoryLevel.PlacedPlot house) {
		int key = StoryLevel.key(house);
		GrowthData.Town town = data.towns().get(house.place().site().id());
		SiteFate.Kind was = town == null ? null : town.deserted.remove(key);
		if (was == null) return;
		data.setDirty();
		StoryLevel story = living.story();
		Function<StoryLevel.PlacedPlot, SiteFate.Kind> others = p -> town.deserted.getOrDefault(StoryLevel.key(p), SiteFate.Kind.STANDING);
		Aftermath.show(level, story, house.place(), SiteFate.Kind.STANDING, SiteFate.Kind.STANDING, p -> StoryLevel.key(p) == key ? was : others.apply(p), others);
	}

	/** Why they would not build this house, such as because somebody dug there, or an empty string. */
	String refusal(StoryLevel.PlacedSite place, TownPlan.Plot house) {
		if (!isAlive(place)) return "Nobody builds here any more.";
		StoryLevel story = living.story();
		BuildingSite site = BuildingSite.order(story, story.onSurface(place, house));
		return switch (site.judge(level, place)) {
			case FREE -> "";
			case UNKNOWN -> "Come back when you have just been there, so that they know the ground.";
			case TAKEN -> site.obstacle().map(at -> "Something of yours is in the way at " + at.getX() + " " + at.getY() + " " + at.getZ() + ".").orElse("The ground is too steep for them.");
		};
	}

	/** Townspeople begin with this before anything of their own. */
	void order(PropertyData.Commission commission) {
		GrowthData.Town town = data.town(commission.site());
		town.houses.put(BUILDS + commission.id(), 0);
		data.setDirty();
		works.remove(commission.site());
		release(commission.site());
	}

	/** True while they are still at it. */
	boolean isOpen(PropertyData.Commission commission) {
		GrowthData.Town town = data.towns().get(commission.site());
		return town != null && town.houses.getOrDefault(BUILDS + commission.id(), GrowthData.DONE) >= 0;
	}

	/** True if this town grows and shrinks by itself. */
	private boolean isAlive(StoryLevel.PlacedSite place) {
		return living.canGoOn() && StoryData.of(level).founding(place.site().id()).isEmpty() && !Outlaws.isCamp(place.site());
	}

	// --- Once a season -----------------------------------------------------------------------------------------------

	/**
	 * Decides what to build and which houses stand empty, and shows it. Call it when a player comes near for the first
	 * time in a season.
	 *
	 * @param first true if nobody has ever been there
	 * @param shown how its buildings look until now, except for deserted ones
	 * @param halls the same for what is in the rock
	 */
	void update(int site, boolean first, SiteFate.Kind shown, SiteFate.Kind halls, SiteFate.Kind now) {
		StoryLevel story = living.story();
		StoryLevel.PlacedSite place = story.place(site).orElseThrow();
		GrowthData.Town town = data.town(site);
		Map<Integer, SiteFate.Kind> was = Map.copyOf(town.deserted);
		boolean away = first || level.getGameTime() - town.time > AWAY;
		int houses = accepted(town.houses), wall = town.rings;
		boolean fallen = town.fallen;
		if (!town.camp && story.isVillage(place.site()) && !now.ruined()) town.camp = pitchCamp(story, place);
		if (isAlive(place) && living.population().containsKey(site) && !now.ruined()) {
			// They finished without being watched what they had begun.
			if (away) finishAll(site, place, town, 0);
			plan(story, place, town);
			boolean fresh = story.isVillage(place.site()) && isNew(story, place);
			if (away && !fresh) finishAll(site, place, town, isNew(story, place) ? 1 : 0);
			living.townsChanged();
			story = living.story();
			place = story.place(site).orElseThrow();
			// Houses that nobody needs stay as they are, also when a ruin is settled again.
			desert(story, place, town, shown.ruined() ? shown : SiteFate.Kind.ABANDONED);
		} else if (now.ruined()) {
			town.deserted.clear();
			release(site);
			works.remove(site);
		}
		fell(story, place, town, now);
		if (now != shown || now != halls || !was.equals(town.deserted)) {
			Function<StoryLevel.PlacedPlot, SiteFate.Kind> before = p -> was.getOrDefault(StoryLevel.key(p), StoryLevel.isCarved(p) ? halls : shown);
			StoryLevel today = story;
			// What a player owns stays as they left it.
			Aftermath.show(level, story, place, halls, now, p -> today.isOwned(p) ? SiteFate.Kind.STANDING : before.apply(p),
				p -> today.isOwned(p) ? SiteFate.Kind.STANDING : town.deserted.getOrDefault(StoryLevel.key(p), now));
		}
		living.townsChanged();
		town.time = level.getGameTime();
		data.setDirty();
		if (!first && isAlive(place)) {
			tell(living.story(), place, away, accepted(town.houses) - houses, town.deserted.size() - was.size(), wall == 0 && town.rings > 0 || fallen && !town.fallen);
		}
	}

	/** Houses that stand or will. */
	private static int accepted(Map<Integer, Integer> houses) { return (int) houses.entrySet().stream().filter(h -> h.getKey() < HALLS && h.getValue() != GrowthData.REFUSED).count(); }

	/** True if what happened there last is less than a year old. */
	private static boolean isNew(StoryLevel story, StoryLevel.PlacedSite place) {
		return story.history().eventsAt(place.site().id()).stream().anyMatch(e -> e.year() >= story.year() - 1
			&& (e.isType("created site") || e.isType("site grew") || e.isType("site walled")));
	}

	/** Chooses lots for the houses that are missing, and the line of a wall. */
	private void plan(StoryLevel story, StoryLevel.PlacedSite place, GrowthData.Town town) {
		int site = place.site().id();
		boolean village = story.isVillage(place.site());
		Lots all = lots(story, place);
		List<TownPlan.Plot> lots = all.houses();
		if (living.walled().contains(site) && !place.plan().underground()) {
			if (town.rings == 0) {
				int built = story.plotsOf(site).stream().mapToInt(p -> Expansion.ringOf(p.plot())).max().orElse(0);
				int begun = town.houses.entrySet().stream().filter(e -> e.getValue() >= 0 && all.get(e.getKey()) != null).mapToInt(e -> Expansion.ringOf(all.get(e.getKey()))).max().orElse(0);
				// Land that players bought is inside too.
				int sold = holdings(site).stream().mapToInt(h -> (Math.max(Math.abs(h.x() - place.centerX()), Math.abs(h.z() - place.centerZ())) + TownPlan.CELL / 2) / TownPlan.CELL).max().orElse(0);
				town.rings = Math.clamp(Math.max(Math.max(built, begun) + 1, sold), 2, LARGEST_WALL);
			}
			for (int i = 0; i < TownWall.stretches(town.rings); i++) town.wall.putIfAbsent(i, 0);
		}
		planHall(story, place, town, all);
		planGuilds(story, place, town, all);
		List<Holding> sold = holdings(site);
		long homes = story.built().plotsOf(site).stream().filter(p -> p.plot().use() == TownPlan.Use.HOME).count();
		int wanted = Expansion.homesFor(place.site(), village ? Expansion.VILLAGE_HOMES : (int) homes, living.population().get(site)) - (village ? 0 : (int) homes);
		if (homes == 0 && !village) return;
		for (int i = 0; i < lots.size() && i < Expansion.MOST * 3; i++) {
			if (accepted(town.houses) >= wanted) return;
			TownPlan.Plot lot = lots.get(i);
			if (all.accepted(town).stream().anyMatch(p -> (p.use() == TownPlan.Use.TRADE || p.use() == TownPlan.Use.GUILD) && Expansion.overlap(p, lot)) || isTaken(sold, place, lot)
				|| all.builds().values().stream().anyMatch(p -> Expansion.overlap(p, lot))) continue;
			if (town.houses.containsKey(i) || town.rings > 0 && !town.fallen && Expansion.ringOf(lot) > town.rings) continue;
			switch (BuildingSite.house(story, story.onSurface(place, lot)).judge(level, place)) {
				case FREE -> town.houses.put(i, 0);
				case TAKEN -> town.houses.put(i, GrowthData.REFUSED);
				// Another time, when they can look at it.
				case UNKNOWN -> { }
			}
		}
	}

	/** A large town from before there were trading halls builds one, where there is room for it. */
	private void planHall(StoryLevel story, StoryLevel.PlacedSite place, GrowthData.Town town, Lots lots) {
		List<TownPlan.Plot> there = lots.accepted(town);
		if (there.stream().anyMatch(p -> p.use() == TownPlan.Use.TRADE)) return;
		for (int i = 0; i < lots.halls().size(); i++) {
			TownPlan.Plot hall = lots.halls().get(i);
			if (town.houses.containsKey(HALLS + i) || town.rings > 0 && !town.fallen && Expansion.ringOf(hall) > town.rings || there.stream().anyMatch(p -> Expansion.overlap(p, hall))
				|| isTaken(holdings(place.site().id()), place, hall)) continue;
			switch (BuildingSite.house(story, story.onSurface(place, hall)).judge(level, place)) {
				case FREE -> {
					town.houses.put(HALLS + i, 0);
					return;
				}
				case TAKEN -> town.houses.put(HALLS + i, GrowthData.REFUSED);
				case UNKNOWN -> { }
			}
		}
	}

	/** Every guild that has people here builds a house for them, where there is room for it. An old house of the same craft will do. */
	private void planGuilds(StoryLevel story, StoryLevel.PlacedSite place, GrowthData.Town town, Lots lots) {
		int site = place.site().id();
		if (lots.guilds().isEmpty() || !guildsBuild.test(site)) return;
		for (Craft craft : Craft.values()) {
			List<TownPlan.Plot> there = lots.accepted(town), free = lots.guilds().get(craft.ordinal());
			if (free.isEmpty() || living.guildAt(site, craft).isEmpty() || there.stream().anyMatch(p -> p.look() != null && p.look().kind() == craft.house())) continue;
			for (int i = 0; i < free.size(); i++) {
				TownPlan.Plot house = free.get(i);
				int number = GUILDS + craft.ordinal() * Expansion.GUILD_LOTS + i;
				if (town.houses.containsKey(number) || town.rings > 0 && !town.fallen && Expansion.ringOf(house) > town.rings || there.stream().anyMatch(p -> Expansion.overlap(p, house))
					|| lots.builds().values().stream().anyMatch(p -> Expansion.overlap(p, house)) || isTaken(holdings(site), place, house)) continue;
				BuildingSite.Ground ground = BuildingSite.house(story, story.onSurface(place, house)).judge(level, place);
				if (ground == BuildingSite.Ground.UNKNOWN) continue;
				town.houses.put(number, ground == BuildingSite.Ground.FREE ? 0 : GrowthData.REFUSED);
				data.setDirty();
				if (ground == BuildingSite.Ground.FREE) break;
			}
		}
	}

	/** Builds everything that was begun, except for the last few houses. */
	private void finishAll(int site, StoryLevel.PlacedSite place, GrowthData.Town town, int except) {
		works.remove(site);
		release(site);
		long open = town.houses.values().stream().filter(p -> p >= 0).count();
		for (Work work = next(living.story(), place, town); work != null; work = next(living.story(), place, town)) {
			if (!work.wall && open-- <= except) {
				// Someone is still at it, so there is something to see.
				if (work.site.isLoaded(level) && !isWatched(work.site)) run(place, town, work, work.site.halfway(level), true);
				return;
			}
			if (!work.site.isLoaded(level) || isWatched(work.site)) return;
			run(place, town, work, Integer.MAX_VALUE, true);
			if ((work.wall ? town.wall : town.houses).get(work.number) >= 0) return;
		}
	}

	private boolean isWatched(BuildingSite site) {
		BlockPos at = site.middle();
		return level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), IN_SIGHT, false) != null;
	}

	/** Moves people out of houses that nobody needs, or back in. */
	private void desert(StoryLevel story, StoryLevel.PlacedSite place, GrowthData.Town town, SiteFate.Kind look) {
		int site = place.site().id();
		List<StoryLevel.PlacedPlot> plots = story.plotsOf(site).stream().filter(p -> !story.isOwned(p)).toList();
		int homes = story.isVillage(place.site()) ? Expansion.VILLAGE_HOMES
			: (int) story.built().plotsOf(site).stream().filter(p -> p.plot().use() == TownPlan.Use.HOME).count();
		Set<Integer> residents = story.residents().of(site).stream().map(f -> f.id()).collect(Collectors.toSet());
		Set<Integer> empty = Expansion.empty(plots.stream().map(StoryLevel.PlacedPlot::plot).toList(), residents,
			Expansion.homesFor(place.site(), homes, living.population().get(site))).stream().map(i -> StoryLevel.key(plots.get(i))).collect(Collectors.toSet());
		town.deserted.keySet().retainAll(empty);
		empty.forEach(key -> town.deserted.putIfAbsent(key, look));
	}

	/** Damages the wall of a town that fell, or mends it. */
	private void fell(StoryLevel story, StoryLevel.PlacedSite place, GrowthData.Town town, SiteFate.Kind now) {
		boolean falls = town.rings > 0 && (now.ruined() || town.fallen && !living.walled().contains(place.site().id()));
		if (town.fallen == falls) return;
		boolean before = town.fallen;
		town.fallen = falls;
		town.wall.forEach((stretch, progress) -> {
			if (progress != GrowthData.DONE) return;
			Map<BlockPos, BlockState> old = BuildingSite.wallBlocks(story, place, town.rings, stretch, before), next = BuildingSite.wallBlocks(story, place, town.rings, stretch, falls);
			next.forEach((pos, state) -> {
				if (!level.isLoaded(pos)) return;
				BlockState actual = level.getBlockState(pos), expected = old.get(pos);
				if (!actual.equals(state) && (expected == null || expected.isAir() ? actual.canBeReplaced() : actual.is(expected.getBlock()))) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
			});
			old.forEach((pos, state) -> {
				if (!next.containsKey(pos) && level.isLoaded(pos) && level.getBlockState(pos).equals(state)) level.removeBlock(pos, false);
			});
		});
	}

	/** Settlers sleep in tents until their first house stands. False if the place is not loaded yet. */
	private boolean pitchCamp(StoryLevel story, StoryLevel.PlacedSite place) {
		List<BuildingSite> tents = story.plotsOf(place.site().id()).stream().filter(p -> p.plot().use() == TownPlan.Use.TENT || p.plot().use() == TownPlan.Use.FIRE)
			.map(p -> BuildingSite.house(story, p)).toList();
		if (!tents.stream().allMatch(tent -> tent.isLoaded(level))) return false;
		// They stand close together, so look at the ground before the first goes up.
		for (BuildingSite tent : tents.stream().filter(tent -> tent.judge(level, place, false) == BuildingSite.Ground.FREE).toList()) {
			for (int i = 0; i < tent.length(); i++) tent.perform(level, i);
		}
		return true;
	}

	private void tell(StoryLevel story, StoryLevel.PlacedSite place, boolean away, int houses, int left, boolean wall) {
		if (houses <= 0 && left == 0 && !wall) return;
		String name = Names.title(place.site().name());
		List<String> built = new ArrayList<>();
		if (houses > 0) built.add(houses == 1 ? "a new house" : houses + " new houses");
		if (wall) built.add("a wall");
		if (left < 0) built.add("people in " + (left == -1 ? "a house" : -left + " houses") + " that stood empty");
		String what = String.join(" and ", built), line;
		if (!built.isEmpty()) {
			line = (away ? name + " has changed since you were last here. There " + (houses > 1 || houses <= 0 && !wall ? "are " : "is ") + what + "."
				: houses > 0 || wall ? "The people of " + name + " begin to build " + String.join(" and ", built.subList(0, left < 0 ? built.size() - 1 : built.size())) + "." : "In " + name + " there are " + what + ".")
				+ " " + Fortunes.whyMore(story.history(), place.site());
		} else {
			String empty = left == 1 ? "a house stands" : left + " houses stand";
			line = (away ? name + " has changed since you were last here. " + empty.substring(0, 1).toUpperCase() + empty.substring(1) + " empty."
				: "People are leaving " + name + ", and " + empty + " empty now.") + " " + Fortunes.whyFewer(story.history(), place.site());
		}
		StoryData told = StoryData.of(level);
		level.players().stream().filter(p -> LivingWorld.isIn(p, place) && told.journal(p.getUUID()).visitedSites().contains(place.site().id()))
			.forEach(p -> p.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GOLD)));
	}

	// --- Every second ------------------------------------------------------------------------------------------------

	void tick(int ticks) {
		StoryLevel story = living.story();
		builders.keySet().stream().filter(site -> !works.containsKey(site)).toList().forEach(this::release);
		for (Map.Entry<Integer, GrowthData.Town> entry : List.copyOf(data.towns().entrySet())) {
			int site = entry.getKey();
			GrowthData.Town town = entry.getValue();
			StoryLevel.PlacedSite place = story.place(site).orElse(null);
			if (place == null || level.players().stream().noneMatch(p -> LivingWorld.isIn(p, place))) {
				if (works.remove(site) != null) release(site);
				continue;
			}
			// First of all the town is brought up to date, and that depends on how long nobody was there.
			if (!living.upkeep().isUpToDate(site)) continue;
			long gone = level.getGameTime() - town.time;
			town.time = level.getGameTime();
			data.setDirty();
			if (place.plan().fate().kind() != SiteFate.Kind.STANDING || !isAlive(place)) continue;
			Work work = works.get(site);
			// Not all of the town may have been in sight when they looked for the first time.
			if (work == null && level.getGameTime() % LOOKS < ticks && !story.isVillage(place.site())) planGuilds(story, place, town, lots(story, place));
			if (work == null) work = next(story, place, town);
			if (work == null) continue;
			works.put(site, work);
			if (!work.site.isLoaded(level)) continue;
			if (gone > AWAY) {
				run(place, town, work, (int) Math.min(gone / 20, MOST_STEPS), true);
			} else if (level.isDarkOutside() || living.raids().isUnderWay()) {
				release(site);
			} else {
				int there = crew(place, work).size();
				// They wait for those who are on their way, but not all day.
				if (there == 0 && !builders.get(site).isEmpty() && (work.walked += ticks) < LONGEST_WALK) continue;
				if (there > 0) work.walked = 0;
				run(place, town, work, Math.max(1, ticks / 20) * Math.max(1, there) * work.site.pace(), false);
			}
		}
	}

	/** The first thing that is not done yet, or null. Houses go before walls. */
	private Work next(StoryLevel story, StoryLevel.PlacedSite place, GrowthData.Town town) {
		Lots lots = lots(story, place);
		// Whoever paid comes first, and what everybody needs before one more home.
		List<Map.Entry<Integer, Integer>> houses = new ArrayList<>(town.houses.entrySet());
		houses.sort(Comparator.comparingInt(h -> h.getKey() >= BUILDS ? 0 : h.getKey() >= HALLS ? 1 : 2));
		for (Map.Entry<Integer, Integer> house : houses) {
			if (house.getValue() >= 0 && lots.get(house.getKey()) != null) {
				StoryLevel.PlacedPlot placed = story.onSurface(place, lots.get(house.getKey()));
				return new Work(false, house.getKey(), house.getKey() >= BUILDS ? BuildingSite.order(story, placed) : BuildingSite.house(story, placed));
			}
		}
		if (town.fallen) return null;
		for (Map.Entry<Integer, Integer> stretch : List.copyOf(town.wall.entrySet())) {
			if (stretch.getValue() < 0) continue;
			BuildingSite site = BuildingSite.wall(story, place, town.rings, stretch.getKey());
			BuildingSite.Ground ground = stretch.getValue() > 0 ? BuildingSite.Ground.FREE : site.judge(level, place);
			if (ground == BuildingSite.Ground.FREE) return new Work(true, stretch.getKey(), site);
			if (ground == BuildingSite.Ground.TAKEN) town.wall.put(stretch.getKey(), GrowthData.REFUSED);
		}
		return null;
	}

	/** Does this many steps, and more if there was nothing to do in some. */
	private void run(StoryLevel.PlacedSite place, GrowthData.Town town, Work work, int count, boolean unseen) {
		Map<Integer, Integer> progress = work.wall ? town.wall : town.houses;
		int step = progress.get(work.number), looked = 0;
		// Nobody lays their doorstep on land that a player owns.
		List<Holding> others = holdings(place.site().id()).stream().filter(h -> !h.contains(work.site.middle().getX(), work.site.middle().getZ())).toList();
		while (step < work.site.length() && count > 0 && (unseen || looked++ < MOST_STEPS)) {
			BlockPos at = work.site.at(step);
			if (!work.site.isOpen(level, step) || others.stream().anyMatch(h -> h.contains(at.getX(), at.getY(), at.getZ()))) {
				step++;
				continue;
			}
			if (!makeWay(work, step, unseen)) break;
			BlockState before = level.getBlockState(work.site.at(step)), after = work.site.result(step);
			work.site.perform(level, step);
			if (!unseen) sound(work.site.at(step), before, after);
			step++;
			count--;
		}
		data.setDirty();
		progress.put(work.number, step < work.site.length() ? step : GrowthData.DONE);
		if (step < work.site.length()) return;
		works.remove(place.site().id());
		if (!work.wall) moveIn(place, work.number);
	}

	/** Taking something away also shows a little of it flying off. */
	private void sound(BlockPos pos, BlockState before, BlockState after) {
		if (after.isAir()) level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(before));
		else after.getSounds(level).placeSound().ifPresent(sound -> level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, 0.8F, 0.9F));
	}

	/** False while someone stands where a block is to go. Players are never moved. */
	private boolean makeWay(Work work, int step, boolean unseen) {
		List<LivingEntity> there = work.site.inTheWay(level, step);
		if (there.isEmpty()) {
			work.waited = 0;
			return true;
		}
		if (there.stream().anyMatch(e -> e instanceof Player)) return false;
		work.waited += 20;
		if (!unseen && work.waited < PATIENCE) return false;
		Vec3 out = Vec3.atBottomCenterOf(work.site.door());
		there.forEach(e -> e.teleportTo(out.x, out.y, out.z));
		return true;
	}

	/** A house is finished, and counts as part of the town from now on. */
	private void moveIn(StoryLevel.PlacedSite place, int lot) {
		living.townsChanged();
		StoryLevel story = living.story();
		TownPlan.Plot plot = lots(story, place).get(lot);
		if (lot >= BUILDS) {
			Property.finished(level, story, story.onSurface(place, plot));
			living.townsChanged();
			return;
		}
		if (plot.use() != TownPlan.Use.TAVERN && plot.use() != TownPlan.Use.GUILD) return;
		story.plotsOf(place.site().id()).stream().filter(p -> p.plot().equals(plot)).findFirst()
			.ifPresent(p -> Stores.shop(level, p, Goods.peopleOf(story.history(), place.site()), Goods.civilizationOf(story.history(), place.site())));
	}

	// --- Those who build ---------------------------------------------------------------------------------------------

	/** Sends people to the building site, and gives those who are there already. */
	private List<Villager> crew(StoryLevel.PlacedSite place, Work work) {
		List<Villager> crew = builders.computeIfAbsent(place.site().id(), id -> new ArrayList<>());
		for (Villager lost : crew.stream().filter(v -> !isAble(v, true)).toList()) {
			crew.remove(lost);
			dismiss(lost);
		}
		if (crew.size() < BUILDERS) {
			BlockPos site = work.site.middle();
			level.getEntitiesOfClass(Villager.class, new AABB(site).inflate(64, 32, 64), v -> Inhabitants.homeId(v) == place.site().id() && isAble(v, false))
				.stream().sorted(Comparator.comparingDouble(v -> v.distanceToSqr(Vec3.atCenterOf(site)))).limit(BUILDERS - crew.size()).forEach(v -> {
					v.addTag(Routines.BUSY_TAG);
					v.addTag(BUILDER_TAG);
					crew.add(v);
				});
		}
		int step = Math.min(data.town(place.site().id()).houses.getOrDefault(work.number, 0), work.site.length() - 1);
		if (work.wall) step = Math.min(data.town(place.site().id()).wall.getOrDefault(work.number, 0), work.site.length() - 1);
		BlockPos target = work.site.at(Math.max(0, step));
		List<Villager> there = new ArrayList<>();
		for (Villager builder : crew) {
			if (!builder.getMainHandItem().is(Items.IRON_AXE) && !Companions.isLent(builder, EquipmentSlot.MAINHAND)) {
				builder.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_AXE));
				builder.setDropChance(EquipmentSlot.MAINHAND, 0);
			}
			BlockPos stand = work.site.door().offset(crew.indexOf(builder) * 2 - 1, 0, 0);
			if (builder.distanceToSqr(Vec3.atBottomCenterOf(stand)) > 9) {
				builder.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(stand, SPEED, 1));
				continue;
			}
			builder.getLookControl().setLookAt(Vec3.atCenterOf(target));
			builder.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
			there.add(builder);
		}
		return there;
	}

	private static boolean isAble(Villager villager, boolean working) {
		return villager.isAlive() && !villager.isRemoved() && !villager.isBaby() && !villager.isSleeping() && !villager.isTrading() && !Companions.isTravelling(villager)
			&& !Listening.isInDanger(villager) && !Listening.isListening(villager) && !villager.entityTags().contains(Listening.ABSORBED_TAG)
			&& !villager.entityTags().contains(Routines.MOOD_TAG) && (working || !villager.entityTags().contains(Routines.BUSY_TAG));
	}

	private void release(int site) {
		List<Villager> crew = builders.remove(site);
		if (crew != null) crew.forEach(Growing::dismiss);
	}

	private static void dismiss(Villager builder) {
		builder.removeTag(BUILDER_TAG);
		builder.removeTag(Routines.BUSY_TAG);
		Labors.putAway(builder);
	}

	/** Sends home those who were building when the game was closed. */
	void relieve(List<? extends LivingEntity> here) {
		Set<Villager> working = new HashSet<>();
		builders.values().forEach(working::addAll);
		here.forEach(e -> {
			if (e instanceof Villager v && v.entityTags().contains(BUILDER_TAG) && !working.contains(v)) dismiss(v);
		});
	}

	/** For tests, and for pictures: goes on as if this much time had passed, with people around. */
	void hurry(int site, int steps) {
		StoryLevel.PlacedSite place = living.story().place(site).orElseThrow();
		GrowthData.Town town = data.town(site);
		for (int left = steps; left > 0; left -= 100) {
			Work work = works.containsKey(site) ? works.get(site) : next(living.story(), place, town);
			if (work == null) return;
			works.put(site, work);
			run(place, town, work, Math.min(100, left), true);
		}
	}
}
