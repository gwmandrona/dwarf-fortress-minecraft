package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.creature.Kin;
import io.github.gwmandrona.dfworlds.embark.Arrival;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.ship.Harbormaster;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.ui.AdventurerViews;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TravelView;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;

/**
 * A journey a player could make now. Worked out again when they set out, because a lot can change while they think.
 *
 * @param route  null if {@code view} names a problem
 * @param town   the friendly town whose middle the journey ends in, or null if it ends at {@code aim}
 * @param perils what may happen on the way to each stop of the route
 */
record Plan(TravelView view, Route route, double speed, StoryLevel.PlacedSite town, BlockPos aim, List<List<Peril>> perils) {
	private static final double RIDING = 1.6;
	/** Closer than this, it is quicker to walk. */
	private static final int NEARBY = 64;
	private static final double ENEMIES_WITHIN = 32;
	private static final int HURT_LATELY = 100;
	/** How far outside a dangerous place a journey ends, so that nobody arrives in the middle of a fight. */
	private static final int OUT_OF_SIGHT = 40;
	private static final int OUTSIDE = 14;
	private static final int SHORE = 128;
	/** This much deeper than the land lies is underground. */
	private static final int DEEP = 4;
	/** Perils less likely than this on the whole way are not worth a word. */
	private static final double WORTH_TELLING = 0.03;

	private static Plan refused(TravelView.Goal goal, String name, String problem) {
		return new Plan(TravelView.impossible(goal, name, problem), null, 1, null, null, List.of());
	}

	boolean isPossible() {
		return route != null;
	}

	/** Empty if there is no such place or marker, or this is not a world with a map. */
	static Optional<Plan> of(ServerPlayer player, TravelView.Goal goal) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		DfTerrain terrain = ExportTerrain.of(player.level()).map(ExportTerrain::terrain).orElse(null);
		if (story == null || terrain == null) {
			return Optional.empty();
		}
		if (goal.marker()) {
			return MapMarkers.of(player.level()).of(player.getUUID()).stream().filter(m -> m.id() == goal.id()).findFirst()
				.map(marker -> toMarker(player, story, terrain, goal, marker));
		}
		boolean visited = StoryData.of(player.level()).journal(player.getUUID()).visitedSites().contains(goal.id());
		if (!visited && AdventurerViews.of(player, story).place(goal.id()) == null) {
			return Optional.empty();
		}
		return story.place(goal.id()).map(place -> toPlace(player, story, terrain, goal, place, visited));
	}

	private static Plan toPlace(ServerPlayer player, StoryLevel story, DfTerrain terrain, TravelView.Goal goal, StoryLevel.PlacedSite place, boolean visited) {
		String name = Names.title(place.site().name());
		if (place.contains(player.getBlockX(), player.getBlockZ())) {
			return refused(goal, name, "You are already there.");
		}
		if (!visited && !mayGoUnseen(player)) {
			return refused(goal, name, "You have only heard of this place. The first time, you have to find your own way there.");
		}
		SiteFate.Kind fate = place.plan().fate().kind();
		Entity holder = new WorldLookup(story.world()).civilizationOf(place.site());
		boolean dangerous = fate == SiteFate.Kind.WILD || Outlaws.isCamp(place.site()) || holder != null && Kin.isHostile(player, holder.id());
		if (!dangerous && fate == SiteFate.Kind.STANDING) {
			BlockPos square = Arrival.meetingPoint(place);
			return make(player, story, terrain, goal, name, place, square);
		}
		// Stop on the near side, still outside.
		double dx = player.getX() - place.centerX(), dz = player.getZ() - place.centerZ();
		double reach = (place.plan().radius() + (dangerous ? OUT_OF_SIGHT : OUTSIDE)) / Math.max(Math.abs(dx), Math.abs(dz));
		if (reach >= 1) {
			return refused(goal, name, "You are almost there. Walk the rest of the way.");
		}
		return make(player, story, terrain, goal, name, null, dry(terrain, place.centerX() + (int) (dx * reach), place.centerZ() + (int) (dz * reach)));
	}

	private static Plan toMarker(ServerPlayer player, StoryLevel story, DfTerrain terrain, TravelView.Goal goal, MapMarker marker) {
		if (Math.hypot(marker.x() - player.getX(), marker.z() - player.getZ()) < NEARBY) {
			return refused(goal, marker.name(), "You are already there.");
		}
		BlockPos aim = dry(terrain, marker.x(), marker.z());
		if (aim != null && !mayGoUnseen(player) && !isSeen(player.level(), ChunkPos.containing(aim))) {
			return refused(goal, marker.name(), "You have never seen this land. The first time, you have to find your own way there.");
		}
		return make(player, story, terrain, goal, marker.name(), null, aim);
	}

	private static BlockPos dry(DfTerrain terrain, int x, int z) {
		return SafeGround.dryLand(terrain, x, z, SHORE).orElse(null);
	}

	private static Plan make(ServerPlayer player, StoryLevel story, DfTerrain terrain, TravelView.Goal goal, String name, StoryLevel.PlacedSite town, BlockPos aim) {
		String problem = aim == null ? "There is only water there." : problemOf(player, terrain);
		if (!problem.isEmpty()) {
			return refused(goal, name, problem);
		}
		boolean hasBoat = player.getInventory().contains(item -> item.is(ItemTags.BOATS) || item.is(ItemTags.CHEST_BOATS));
		Route route = new Pathfinder(story.world()).find(player.getBlockX(), player.getBlockZ(), aim.getX(), aim.getZ(), hasBoat).orElse(null);
		if (route == null) {
			return refused(goal, name, "Only water leads there. Sail, or book a passage in a harbor.");
		}
		Company company = Company.of(player);
		double speed = company.mount() == null ? 1 : RIDING;
		Strength strength = player.level().getGameRules().get(WorldSettings.AMBUSH_STRENGTH);
		List<List<Peril>> perils = Ambush.arePossible(player)
			? new Danger(story.history(), story.territory(), civ -> Kin.isHostile(player, civ)).along(route).stream()
				.map(stretch -> stretch.stream().map(peril -> peril.at(strength)).toList()).toList()
			: route.stops().stream().map(stop -> List.<Peril>of()).toList();
		int ticks = route.ticks(speed);
		String arrival = Hours.partOfDay(Journeys.passesTime(player) ? Journeys.clock(player.level()) + ticks : Journeys.clock(player.level()));
		TravelView view = new TravelView(goal, name, "", (int) Math.round(route.length()), Hours.duration(ticks), arrival,
			Danger.levelOf(Danger.total(perils)), dangers(perils), company.describe(), Company.join(company.behind()),
			route.stops().stream().map(stop -> new TravelView.Point(stop.x(), stop.z())).toList());
		return new Plan(view, route, speed, town, aim, perils);
	}

	/** Why the player cannot leave from here right now, or an empty string. */
	private static String problemOf(ServerPlayer player, DfTerrain terrain) {
		ServerLevel level = player.level();
		if (!level.getGameRules().get(TravelRules.FAST_TRAVEL)) {
			return "Fast travel is turned off in this world.";
		}
		if (Journeys.isUnderway(player)) {
			return "You are on your way already.";
		}
		if (!player.isAlive() || player.isSpectator() || player.isSleeping()) {
			return "You cannot travel now.";
		}
		if (Harbormaster.hasFreight(player)) {
			return "You carry freight for a harbor. Take it there by ship.";
		}
		if (player.isPassenger() && Company.of(player).mount() == null) {
			return "Get out first, and travel from firm ground.";
		}
		if (!player.isPassenger() && !player.onGround() && !player.isInWater() && !player.getAbilities().flying) {
			return "Travel from firm ground.";
		}
		BlockPos head = player.blockPosition().above();
		if (!level.canSeeSky(head) && player.getBlockY() < terrain.at(player.getBlockX(), player.getBlockZ()) - DEEP) {
			return "You are underground. Find the way out first.";
		}
		return isHunted(player) ? "Not while enemies are after you." : "";
	}

	/** Only tells of enemies who have made themselves known, so that asking does not give away an ambush. */
	private static boolean isHunted(ServerPlayer player) {
		if (player.isCreative()) {
			return false;
		}
		return player.getLastHurtByMob() != null && player.getLastHurtByMob().isAlive() && player.tickCount - player.getLastHurtByMobTimestamp() < HURT_LATELY
			|| !player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(ENEMIES_WITHIN),
				mob -> mob.isAlive() && mob.getTarget() == player).isEmpty();
	}

	private static boolean mayGoUnseen(ServerPlayer player) {
		return player.level().getGameRules().get(TravelRules.TRAVEL_UNSEEN);
	}

	/** Land that has been made was in somebody's sight once. */
	private static boolean isSeen(ServerLevel level, ChunkPos chunk) {
		return level.getChunkSource().getChunkNow(chunk.x(), chunk.z()) != null
			|| level.getChunkSource().chunkMap.read(chunk).join().filter(saved -> saved.getStringOr("Status", "").endsWith("full")).isPresent();
	}

	private static List<String> dangers(List<List<Peril>> perils) {
		Map<Peril.Kind, Double> sums = new EnumMap<>(Peril.Kind.class);
		perils.forEach(stretch -> stretch.forEach(peril -> sums.merge(peril.kind(), peril.chance(), Double::sum)));
		return sums.entrySet().stream().filter(entry -> entry.getValue() >= WORTH_TELLING)
			.sorted(Map.Entry.comparingByValue(Comparator.reverseOrder())).map(entry -> switch (entry.getKey()) {
				case ANIMALS -> "wild animals";
				case UNDEAD -> "the walking dead";
				case BANDITS -> "bandits";
				case PATROL -> "hostile patrols";
			}).toList();
	}
}
