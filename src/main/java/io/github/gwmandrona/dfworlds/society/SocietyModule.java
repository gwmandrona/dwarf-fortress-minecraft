package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** What townspeople feel, and how the deeds of players change it. Called once when the mod starts. */
public final class SocietyModule {
	private static final int STRUCK = -20;
	private static final int KILLED_FAMILY = -100;
	private static final int KILLED_FRIEND = -60;
	private static final int AVENGED = 35;
	/** Until the season turns, and history itself knows of the death. */
	private static final int MOURNING_DAYS = 8;

	private SocietyModule() {
	}

	public static void init() {
		Routines.init();
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (taken > 0 && entity.isAlive() && source.getEntity() instanceof ServerPlayer player) {
				struck(entity, player);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) ->
			died(entity, source.getEntity() instanceof ServerPlayer player ? player : null));
	}

	/** The person behind a body, or null for beasts, strangers and everything else. */
	private static HistoricalFigure personIn(LivingEntity entity) {
		int id = entity instanceof Mob mob && mob.level() instanceof ServerLevel ? NamedCreatures.figureId(mob) : -1;
		return id < 0 ? null : StoryModule.storyOf((ServerLevel) entity.level()).map(s -> s.world().figure(id)).orElse(null);
	}

	/** True for those who have turned into something else. */
	private static boolean isMonster(LivingEntity entity) {
		return entity.entityTags().contains(Curses.VAMPIRE_TAG) || entity.entityTags().contains(Curses.WERE_TAG);
	}

	private static void struck(LivingEntity entity, ServerPlayer player) {
		HistoricalFigure person = personIn(entity);
		if (person != null && !Beasts.isBeast(person) && !isMonster(entity)) {
			Society.befriend(player, person.id(), STRUCK, "You struck me.");
		}
	}

	private static void died(LivingEntity entity, ServerPlayer killer) {
		HistoricalFigure dead = personIn(entity);
		if (dead == null) {
			return;
		}
		ServerLevel level = (ServerLevel) entity.level();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		String name = Names.within(dead.name());
		for (Tie tie : Beasts.isBeast(dead) ? List.<Tie>of() : Society.tiesOf(level, dead.id())) {
			// How the other one sees it.
			Tie theirs = Society.tiesOf(level, tie.other()).stream().filter(t -> t.other() == dead.id()).findFirst().orElse(null);
			HistoricalFigure mourner = story.world().figure(tie.other());
			if (theirs == null || !mourner.isAlive() || theirs.kind() == Tie.Kind.GRUDGE) {
				continue;
			}
			String how = killer == null ? " is dead." : " was killed by " + Legends.nameOf(killer) + ".";
			Society.feel(level, mourner.id(), "death:" + dead.id(), "My " + theirs.word() + ", " + name + "," + how, -Math.max(20, theirs.bond() / 2), MOURNING_DAYS);
			// Nobody blames whoever had to do it.
			if (killer != null && !isMonster(entity)) {
				Society.befriend(killer, mourner.id(), theirs.kind().isFamily() ? KILLED_FAMILY : KILLED_FRIEND, "You killed my " + theirs.word() + ", " + name + ".");
			}
		}
		if (killer == null) {
			return;
		}
		for (HistoricalEvent kill : story.history().killsBy(dead.id())) {
			int victim = History.id(kill, "hfid", "victim_hf");
			for (Tie tie : Society.tiesOf(level, victim)) {
				HistoricalFigure left = story.world().figure(tie.other());
				if (!tie.kind().isFamily() || left == null || !left.isAlive() || left.id() == dead.id()) {
					continue;
				}
				Society.befriend(killer, left.id(), AVENGED, "You killed " + name + ", who took " + Names.within(story.world().figure(victim).name()) + " from me.");
				Society.feel(level, left.id(), "avenged:" + dead.id(), Names.sentences(name + " is dead at last. " + Legends.nameOf(killer) + " saw to it."), 30, MOURNING_DAYS);
			}
		}
	}
}
