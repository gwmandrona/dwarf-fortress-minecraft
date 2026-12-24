package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.fortress.Growth;
import io.github.gwmandrona.dfworlds.model.Entity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/** Lets a player bring a ruin back to life: put beds in it, then ring a bell to call its people home. */
final class Reclaiming {
	static final int BEDS_NEEDED = Settlement.HAMLET.people();
	private static final int MAX_SETTLERS = 10;
	private static final int RECLAIM_STANDING = 25;

	private Reclaiming() {}

	/** True if the bell stands in a ruin, whether or not anyone answered it. */
	static boolean ring(ServerLevel level, StoryLevel story, ServerPlayer player, BlockPos bell) {
		StoryLevel.PlacedSite place = story.placeAt(bell.getX(), bell.getZ()).orElse(null);
		StoryData data = StoryData.of(level);
		if (place == null || !place.plan().fate().kind().ruined() || data.reclaimed(place.site().id()).isPresent()) return false;
		String name = Names.sentences(story.history().siteName(place.site().id()));
		int beds = beds(level, place, bell);
		if (beds < BEDS_NEEDED) {
			player.sendSystemMessage(Component.literal("The bell carries far, but nobody comes. " + name + " has " + beds
				+ " of the " + BEDS_NEEDED + " beds it needs."));
			return true;
		}
		Deed deed = new Deed(Deed.Kind.RECLAIMED, place.site().id(), place.site().id(), story.year(),
			player.getGameProfile().name());
		data.add(deed);
		data.markGrown(place.site().id(), level.getGameTime() / 24_000);
		Standing.earn(player, place.site().civId(), RECLAIM_STANDING);
		EverydaySkills.reclaimedTown(player);
		announce(level, story, deed);
		LivingWorld living = StoryModule.livingOf(level).filter(l -> Forts.canReclaim(l, place)).orElse(null);
		if (living != null) {
			living.forts().reclaimed(player, place.site().id(), bell, Math.min(beds, Growth.FIRST_WAVE));
		} else {
			// Nobody can write their names into history.
			settle(level, story, place, bell, Math.min(beds, MAX_SETTLERS));
		}
		return true;
	}

	/** For places where {@link Forts} cannot run things. Once a day, while a player is there: new settlers for free beds, and a new title when there are enough people. */
	static void grow(ServerLevel level, StoryLevel story, ServerPlayer player) {
		StoryLevel.PlacedSite place = story.placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		if (place == null) return;
		int site = place.site().id();
		StoryData data = StoryData.of(level);
		Deed founding = data.reclaimed(site).orElse(null);
		if (founding == null || StoryModule.livingOf(level).filter(l -> Forts.canReclaim(l, place)).isPresent() || !data.markGrown(site, level.getGameTime() / 24_000)) return;
		int people = people(level, place), arrivals = Settlement.arrivals(people, beds(level, place, player.blockPosition()));
		settle(level, story, place, player.blockPosition(), arrivals);
		if (arrivals > 0) player.sendSystemMessage(Component.literal(arrivals == 1 ? "A settler has arrived." : arrivals + " settlers have arrived."));
		promote(level, story, site, people + arrivals);
	}

	/** Gives a player's own place its new title once it has enough people. */
	static void promote(ServerLevel level, StoryLevel story, int site, int people) {
		Deed founding = StoryData.of(level).founding(site).orElse(null);
		if (founding == null) return;
		Settlement size = Settlement.of(people);
		if (size != Settlement.HAMLET) promote(level, story, founding, Deed.Kind.BECAME_VILLAGE);
		if (size == Settlement.TOWN) promote(level, story, founding, Deed.Kind.BECAME_TOWN);
	}

	private static void promote(ServerLevel level, StoryLevel story, Deed founding, Deed.Kind kind) {
		StoryData data = StoryData.of(level);
		if (data.has(kind, founding.subjectId())) return;
		Deed deed = new Deed(kind, founding.subjectId(), founding.siteId(), story.year(), founding.player());
		data.add(deed);
		announce(level, story, deed);
	}

	static void announce(ServerLevel level, StoryLevel story, Deed deed) {
		Component news = Component.literal(deed.tell(story.history())).withStyle(ChatFormatting.GOLD);
		level.players().forEach(p -> p.sendSystemMessage(news));
	}

	/** Ruins have no beds of their own, so every bed found is one somebody brought. */
	private static int beds(ServerLevel level, StoryLevel.PlacedSite place, BlockPos near) {
		BlockPos centre = new BlockPos(place.centerX(), near.getY(), place.centerZ());
		return (int) level.getPoiManager().getInSquare(type -> type.is(PoiTypes.HOME), centre, place.plan().radius(), PoiManager.Occupancy.ANY).count();
	}

	private static int people(ServerLevel level, StoryLevel.PlacedSite place) {
		int r = place.plan().radius();
		AABB area = new AABB(place.centerX() - r, level.getMinY(), place.centerZ() - r, place.centerX() + r, level.getMaxY(), place.centerZ() + r);
		return level.getEntitiesOfClass(Villager.class, area).size();
	}

	private static void settle(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, BlockPos near, int count) {
		int civ = place.site().civId();
		String race = story.history().entity(civ).map(Entity::race).orElse("HUMAN");
		for (int i = 0; i < count; i++) {
			Villager settler = EntityTypes.VILLAGER.create(level, null, near.above(), EntitySpawnReason.EVENT, false, false);
			if (settler == null) continue;
			MobRoles.joinCivilization(settler, civ, race);
			settler.setPersistenceRequired();
			level.addFreshEntity(settler);
		}
	}
}
