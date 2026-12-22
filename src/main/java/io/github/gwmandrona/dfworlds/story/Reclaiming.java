package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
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

/** Lets a player bring a ruin back to life: put beds in it, then ring a bell to call its people home. */
final class Reclaiming {
	static final int BEDS_NEEDED = 6;
	private static final int MAX_SETTLERS = 10;

	private Reclaiming() {}

	/** True if the bell stands in a ruin, whether or not anyone answered it. */
	static boolean ring(ServerLevel level, StoryLevel story, ServerPlayer player, BlockPos bell) {
		StoryLevel.PlacedSite place = story.placeAt(bell.getX(), bell.getZ()).orElse(null);
		StoryData data = StoryData.of(level);
		if (place == null || !place.plan().fate().kind().ruined() || data.reclaimed(place.site().id()).isPresent()) return false;
		String name = Names.sentences(story.history().siteName(place.site().id()));
		// Ruins have no beds of their own, so every bed found is one somebody brought.
		int beds = (int) level.getPoiManager().getCountInRange(type -> type.is(PoiTypes.HOME), bell, place.plan().radius(), PoiManager.Occupancy.ANY);
		if (beds < BEDS_NEEDED) {
			player.sendSystemMessage(Component.literal("The bell carries far, but nobody comes. " + name + " has " + beds
				+ " of the " + BEDS_NEEDED + " beds it needs."));
			return true;
		}
		Deed deed = new Deed(Deed.Kind.RECLAIMED, place.site().id(), place.site().id(), story.year(level.getGameTime()),
			player.getGameProfile().name());
		data.add(deed);
		settle(level, story, place, bell, Math.min(beds, MAX_SETTLERS));
		Component news = Component.literal(deed.tell(story.history())).withStyle(ChatFormatting.GOLD);
		level.players().forEach(p -> p.sendSystemMessage(news));
		return true;
	}

	private static void settle(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, BlockPos bell, int count) {
		int civ = place.site().civId();
		String race = story.history().entity(civ).map(Entity::race).orElse("HUMAN");
		for (int i = 0; i < count; i++) {
			Villager settler = EntityTypes.VILLAGER.create(level, null, bell.above(), EntitySpawnReason.EVENT, false, false);
			if (settler == null) continue;
			MobRoles.joinCivilization(settler, civ, race);
			settler.setPersistenceRequired();
			level.addFreshEntity(settler);
		}
	}
}
