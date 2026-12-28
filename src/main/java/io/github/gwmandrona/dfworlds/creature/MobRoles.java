package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.husbandry.Animals;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.Locale;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Which vanilla mob plays which Dwarf Fortress role, and which civilization it belongs to. */
public final class MobRoles {
	private static final Map<EntityType<?>, Role> ROLES = Map.ofEntries(
		Map.entry(EntityTypes.VILLAGER, Role.CITIZEN),
		Map.entry(EntityTypes.IRON_GOLEM, Role.GUARD),
		Map.entry(EntityTypes.PILLAGER, Role.GOBLIN),
		Map.entry(EntityTypes.VINDICATOR, Role.GOBLIN),
		Map.entry(EntityTypes.RAVAGER, Role.TROLL),
		Map.entry(Behemoth.TYPE, Role.BEAST),
		Map.entry(LegendaryBeast.TYPE, Role.BEAST),
		Map.entry(EntityTypes.ZOMBIE, Role.UNDEAD),
		Map.entry(EntityTypes.ZOMBIE_VILLAGER, Role.UNDEAD),
		Map.entry(EntityTypes.HUSK, Role.UNDEAD),
		Map.entry(EntityTypes.DROWNED, Role.UNDEAD),
		Map.entry(EntityTypes.SKELETON, Role.UNDEAD),
		Map.entry(EntityTypes.STRAY, Role.UNDEAD),
		Map.entry(EntityTypes.BOGGED, Role.UNDEAD),
		Map.entry(EntityTypes.WITHER_SKELETON, Role.UNDEAD),
		Map.entry(EntityTypes.EVOKER, Role.UNDEAD),
		Map.entry(EntityTypes.WOLF, Role.PREDATOR),
		Map.entry(EntityTypes.POLAR_BEAR, Role.PREDATOR),
		Map.entry(EntityTypes.COW, Role.GRAZER),
		Map.entry(EntityTypes.SHEEP, Role.GRAZER),
		Map.entry(EntityTypes.PIG, Role.GRAZER),
		Map.entry(EntityTypes.GOAT, Role.GRAZER));

	/** On someone who is carried off or held in a lair, and on the troll that is about it. No creature strikes at them. */
	public static final String HELD_TAG = "dfworlds.held";

	private MobRoles() {
	}

	/** The mob's role, or null if it keeps its vanilla behavior. A tamed animal follows its owner instead. */
	public static Role of(LivingEntity entity) {
		if (entity instanceof TamableAnimal animal && animal.isTame()) {
			return null;
		}
		if (Animals.isTrained(entity)) {
			return null;
		}
		return wildRoleOf(entity);
	}

	/** The role it has, or would have if nobody had trained it. */
	static Role wildRoleOf(LivingEntity entity) {
		Role assigned = entity.getAttached(CreatureData.ROLE);
		return assigned != null ? assigned : ROLES.get(entity.getType());
	}

	/** True if it plays another part than others with the same body. */
	public static boolean isAssigned(LivingEntity entity) {
		return entity.hasAttached(CreatureData.ROLE);
	}

	/** Makes a mob one of the animals that goblins bring. Call it before the mob enters the world. */
	public static void serveGoblins(Mob mob) {
		mob.setAttached(CreatureData.ROLE, Role.TROLL);
	}

	/** Makes a mob a people's war animal. Call it before the mob enters the world. */
	public static void trainForWar(Mob mob) {
		mob.setAttached(CreatureData.ROLE, Role.WAR_ANIMAL);
	}

	/**
	 * Makes a mob a member of a civilization and gives it the height of its people. Call this when placing a town's
	 * inhabitants or guards.
	 *
	 * @param civId the civilization's entity id in the export
	 * @param race  creature id, such as DWARF
	 */
	public static void joinCivilization(Mob mob, int civId, String race) {
		mob.setAttached(CreatureData.CIVILIZATION, civId);
		setHeight(mob, heightOf(race));
	}

	/** Puts someone under another civilization, for example because it conquered their town. They stay who they are. */
	public static void serve(Mob mob, int civId) {
		mob.setAttached(CreatureData.CIVILIZATION, civId);
	}

	static void setHeight(Mob mob, double height) {
		AttributeInstance scale = mob.getAttribute(Attributes.SCALE);
		if (scale != null) {
			scale.setBaseValue(height);
		}
	}

	/** Townspeople and guards who belong to nobody yet join the civilization whose site they are in. */
	static void joinLocalCivilization(Mob mob) {
		if (mob.hasAttached(CreatureData.CIVILIZATION)) {
			return;
		}
		WorldLookup lookup = ExportedWorld.of((ServerLevel) mob.level()).lookup();
		Site site = lookup.nearestSite(mob.getBlockX(), mob.getBlockZ());
		if (site == null || lookup.distanceTo(site, mob.getBlockX(), mob.getBlockZ()) > 0) {
			return;
		}
		Entity civilization = lookup.civilizationOf(site);
		if (civilization != null) {
			joinCivilization(mob, civilization.id(), civilization.race());
		}
	}

	public static int civilizationOf(LivingEntity entity) {
		return entity.getAttachedOrElse(CreatureData.CIVILIZATION, Allegiance.NO_CIV);
	}

	/** True if the two attack each other on sight. False if either has no role. */
	public static boolean areEnemies(LivingEntity a, LivingEntity b) {
		if (a.entityTags().contains(HELD_TAG) || b.entityTags().contains(HELD_TAG)) {
			return false;
		}
		Role roleA = of(a);
		Role roleB = of(b);
		return roleA != null && roleB != null && Allegiance.areEnemies(
			new Allegiance.Member(roleA, civilizationOf(a)),
			new Allegiance.Member(roleB, civilizationOf(b)),
			ExportedWorld.of((ServerLevel) a.level()).relations());
	}

	/** True if the two belong to different peoples that are not enemies, so neither should start a fight. */
	public static boolean areAtPeace(LivingEntity a, LivingEntity b) {
		Role roleA = of(a);
		Role roleB = of(b);
		return roleA != null && roleB != null
			&& roleA.kind() == Role.Kind.CIVILIZED && roleB.kind() == Role.Kind.CIVILIZED
			&& civilizationOf(a) != Allegiance.NO_CIV && civilizationOf(b) != Allegiance.NO_CIV
			&& !areEnemies(a, b);
	}

	private static double heightOf(String race) {
		return switch (race.toUpperCase(Locale.ROOT)) {
			case "DWARF" -> 0.8;
			case "KOBOLD" -> 0.6;
			case "GOBLIN" -> 0.95;
			case "ELF" -> 1.05;
			default -> 1.0;
		};
	}
}
