package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;

/** Soldiers who hold a town that their people conquered. Its old inhabitants live on under the new rulers. */
final class Garrison {
	/** Followed by the id of the civilization they serve. */
	private static final String TAG = "dfworlds.garrison.";
	private static final int BUILDINGS_PER_SOLDIER = 4;
	/** Soldiers do not appear out of thin air in front of a player. */
	private static final double IN_SIGHT = 32;

	private Garrison() {}

	/** Call once a season for a town that a player is near. {@code here} is everyone in it. */
	static void update(ServerLevel level, StoryLevel story, LivingWorld living, StoryLevel.PlacedSite place, List<Mob> here) {
		int site = place.site().id();
		if (place.plan().fate().kind() != SiteFate.Kind.STANDING || !changedHands(living, site)) return;
		int holder = Goods.civilizationOf(story.history(), place.site());
		// Otherwise the townspeople and their guard would go on fighting the war that is over for them.
		for (Mob mob : here) {
			if (Companions.isTravelling(mob) || Inhabitants.homeId(mob) != site && !mob.entityTags().contains(Stores.STAFF_TAG)) continue;
			if (MobRoles.civilizationOf(mob) != holder) MobRoles.serve(mob, holder);
		}
		Stores.handOver(level, story, place, holder);
		if (!isConquered(story, living, site, holder)) return;
		long soldiers = here.stream().filter(m -> m.isAlive() && m.entityTags().contains(TAG + holder)).count();
		String race = story.history().entity(holder).map(Entity::race).orElse("HUMAN");
		BlockPos middle = Raids.middleOf(level, place);
		for (long i = soldiers; i < Math.clamp(story.plotsOf(site).size() / BUILDINGS_PER_SOLDIER, 2, 5); i++) {
			boolean seen = level.getNearestPlayer(middle.getX(), middle.getY(), middle.getZ(), IN_SIGHT, false) != null;
			BlockPos post = seen ? Raids.edgeOf(level, place) : Raids.around(level, middle, 6);
			Mob soldier = post == null ? null : NamedCreatures.spawnSoldier(level, post, null, holder, race);
			if (soldier == null) continue;
			soldier.addTag(TAG + holder);
			March.sendTo(soldier, middle);
		}
	}

	/** True for soldiers of someone who does not hold this town any more. */
	static boolean isRelieved(StoryLevel story, LivingWorld living, StoryLevel.PlacedSite place, Mob mob) {
		String tag = mob.entityTags().stream().filter(t -> t.startsWith(TAG)).findFirst().orElse(null);
		if (tag == null) return false;
		int holder = Goods.civilizationOf(story.history(), place.site());
		return !tag.equals(TAG + holder) || !isConquered(story, living, place.site().id(), holder);
	}

	/** Brings soldiers back who wandered off. */
	static void recall(ServerLevel level, StoryLevel.PlacedSite place, List<Mob> here) {
		for (Mob mob : here) {
			boolean ours = mob.entityTags().stream().anyMatch(t -> t.startsWith(TAG));
			if (ours && mob.getTarget() == null && !March.isMarching(mob) && place.distance(mob.getBlockX(), mob.getBlockZ()) > place.plan().radius()) {
				March.sendTo(mob, Raids.middleOf(level, place));
			}
		}
	}

	private static boolean changedHands(LivingWorld living, int site) {
		return living.since().stream().anyMatch(e -> (e.isType(Events.SEIZED) || e.isType(Events.RECLAIMED)) && History.id(e, History.SITE) == site);
	}

	/** True if the holder took the town by force since the export, and did not just win back its own. */
	private static boolean isConquered(StoryLevel story, LivingWorld living, int site, int holder) {
		return isStanding(story, site) && story.built().world().site(site) != null && Goods.civilizationOf(story.built().history(), story.built().world().site(site)) != holder
			&& living.since().stream().filter(e -> (e.isType(Events.SEIZED) || e.isType(Events.RECLAIMED)) && History.id(e, History.SITE) == site)
				.reduce((before, last) -> last).filter(e -> e.isType(Events.SEIZED)).isPresent();
	}

	private static boolean isStanding(StoryLevel story, int site) {
		return story.place(site).filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING).isPresent();
	}
}
