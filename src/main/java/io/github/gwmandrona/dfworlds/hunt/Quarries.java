package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.creature.LegendaryBeast;
import io.github.gwmandrona.dfworlds.creature.Foes;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.NightSpawner;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.husbandry.Animals;
import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.villager.AbstractVillager;

/** Tells what a creature is to a hunter, and how the beasts of this world are weak. */
public final class Quarries {
	private static final Map<String, Weaknesses> WORLDS = new HashMap<>();
	/** Those that take a look into history to tell. What a creature is never changes. */
	private static final Map<Mob, Species> MADE = new WeakHashMap<>();

	private Quarries() {}

	/** Says what this body is to a hunter, for one that does not tell by itself. */
	public static void mark(Mob mob, Species species) { MADE.put(mob, species); }

	/** Null for people, for tame animals, and for whatever no hunter would call a beast. */
	public static Species of(LivingEntity entity) {
		if (!(entity instanceof Mob mob) || !(mob.level() instanceof ServerLevel level) || mob instanceof AbstractVillager || mob instanceof TamableAnimal pet && pet.isTame() || Animals.isTrained(mob)) return null;
		if (mob.entityTags().contains(Foes.FOE)) return MADE.get(mob);
		if (mob.entityTags().contains(Curses.WERE_TAG)) return MADE.computeIfAbsent(mob, m -> Species.were(Affliction.kindOf(m).title()));
		if (mob instanceof LegendaryBeast beast) return beast.breed() == null ? null : Species.ofBody("breed " + beast.breed().name());
		if (mob instanceof Behemoth beast) return beast.form() == null ? null : MADE.computeIfAbsent(mob, m -> made(level, beast));
		if (CavernBodies.beastOf(mob) != null && Species.ofBody("cavern " + CavernBodies.beastOf(mob).name()) instanceof Species species) return species;
		Role role = MobRoles.of(mob);
		if (role != null && (role.kind() == Role.Kind.CIVILIZED && role != Role.TROLL && role != Role.WAR_ANIMAL || role.kind() == Role.Kind.THIEF || role.kind() == Role.Kind.TRIBE)) return null;
		return Species.ofBody(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toShortString());
	}

	private static Species made(ServerLevel level, Behemoth beast) {
		if (beast.entityTags().contains(NightSpawner.BOGEYMAN_TAG)) return Species.of("bogeyman");
		StoryLevel story = StoryModule.storyOf(level).or(() -> StoryModule.storyOf(level.getServer().overworld())).orElse(null);
		HistoricalFigure figure = story == null ? null : story.world().figure(NamedCreatures.figureId(beast));
		if (figure != null) return of(story.world(), figure, beast.form());
		String name = beast.hasCustomName() ? beast.getCustomName().getString() : "Nameless beast";
		// Whatever comes out at night is one of a kind of which there are more, and goes by the name of its kind.
		return beast.form().size().isGreat() ? Species.lone(Integer.toHexString(beast.form().write().hashCode()), name, beast.form()) : Species.ofNight(name, name.toLowerCase(java.util.Locale.ROOT), name, beast.form(), false);
	}

	/** What this figure is, if it has a body that only this world knows. */
	static Species of(DfWorld world, HistoricalFigure figure, io.github.gwmandrona.dfworlds.beast.Form form) {
		if (!Nightfolk.isTroll(world, figure)) return Species.lone("" + figure.id(), Names.title(figure.name()), form);
		Creature kind = world.creature(figure.race().toUpperCase(java.util.Locale.ROOT));
		String one = kind != null && kind.singular() != null && !kind.singular().isBlank() ? kind.singular() : "night troll", many = kind != null && kind.plural() != null && !kind.plural().isBlank() ? kind.plural() : one + "s";
		return Species.ofNight(figure.race(), one, many, form, true);
	}

	/** What the beasts of this world cannot stand. The same in all of its dimensions. */
	public static synchronized Weaknesses world(ServerLevel level) {
		return WORLDS.computeIfAbsent(io.github.gwmandrona.dfworlds.alchemy.Alchemy.worldName(level), Weaknesses::new);
	}
}
