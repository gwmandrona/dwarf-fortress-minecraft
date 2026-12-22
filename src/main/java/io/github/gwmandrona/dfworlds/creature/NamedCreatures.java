package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Gives people and beasts from the exported history a body in Minecraft. */
public final class NamedCreatures {
	/** Followed by the historical figure's id. */
	public static final String FIGURE_TAG = "dfworlds.figure.";

	private static final Set<String> CITIZENS = Set.of("DWARF", "HUMAN", "ELF", "GNOME", "KOBOLD");

	private record Body(EntityType<? extends Mob> type, Role role, double scale, double health, double damage) {
	}

	private NamedCreatures() {
	}

	/** Spawns the figure, or returns null if Minecraft refuses the spawn. The caller checks that the figure is alive. */
	public static Mob spawn(ServerLevel level, BlockPos pos, HistoricalFigure figure) {
		String race = figure.race().toUpperCase(Locale.ROOT);
		Body body = isNecromancer(figure) && isInTower(level, pos)
			? new Body(EntityTypes.EVOKER, Role.UNDEAD, 1, 0, 0) : bodyFor(race);
		Mob mob = body.type().create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		// The role has to be set before the mob enters the level, because its goals are chosen then.
		mob.setAttached(CreatureData.ROLE, body.role());
		if (body.role() == Role.BEAST) {
			setBase(mob, Attributes.SCALE, body.scale());
			setBase(mob, Attributes.MAX_HEALTH, body.health());
			setBase(mob, Attributes.ATTACK_DAMAGE, body.damage());
			mob.setHealth(mob.getMaxHealth());
		} else {
			MobRoles.joinCivilization(mob, civilizationOf(figure), race);
		}
		mob.addTag(FIGURE_TAG + figure.id());
		mob.setCustomName(Component.literal(capitalized(figure.name())));
		mob.setPersistenceRequired();
		return level.addFreshEntity(mob) ? mob : null;
	}

	static boolean isNamedFigure(Mob mob) {
		return mob.entityTags().stream().anyMatch(tag -> tag.startsWith(FIGURE_TAG));
	}

	/** The export lists the secrets a figure has learned. The secret of life and death makes a necromancer. */
	private static boolean isNecromancer(HistoricalFigure figure) {
		return figure.fields().all("interaction_knowledge").stream().anyMatch(secret -> secret.startsWith("SECRET"));
	}

	/** Elsewhere, necromancers hide what they are and live like anyone else. */
	private static boolean isInTower(ServerLevel level, BlockPos pos) {
		WorldLookup lookup = ExportedWorld.of(level).lookup();
		Site site = lookup.nearestSite(pos.getX(), pos.getZ());
		return site != null && site.type().contains("tower") && lookup.distanceTo(site, pos.getX(), pos.getZ()) == 0;
	}

	private static Body bodyFor(String race) {
		if (CITIZENS.contains(race)) {
			return new Body(EntityTypes.VILLAGER, Role.CITIZEN, 1, 0, 0);
		}
		if (race.equals("GOBLIN")) {
			return new Body(EntityTypes.VINDICATOR, Role.GOBLIN, 1, 0, 0);
		}
		if (race.equals("COLOSSUS_BRONZE")) {
			return new Body(EntityTypes.IRON_GOLEM, Role.BEAST, 2, 300, 18);
		}
		if (race.contains("SPIDER")) {
			return new Body(EntityTypes.SPIDER, Role.BEAST, 1.8, 100, 8);
		}
		return new Body(EntityTypes.RAVAGER, Role.BEAST, 1.4, 200, 14);
	}

	private static int civilizationOf(HistoricalFigure figure) {
		for (HistoricalFigure.EntityLink link : figure.entityLinks()) {
			if (link.type().equals("member")) {
				return link.entityId();
			}
		}
		return Allegiance.NO_CIV;
	}

	private static void setBase(Mob mob, Holder<Attribute> attribute, double value) {
		AttributeInstance instance = mob.getAttribute(attribute);
		if (instance != null) {
			instance.setBaseValue(value);
		}
	}

	/** The export writes names in lower case. */
	static String capitalized(String name) {
		StringBuilder text = new StringBuilder(name);
		for (int i = 0; i < text.length(); i++) {
			if (i == 0 || text.charAt(i - 1) == ' ') {
				text.setCharAt(i, Character.toUpperCase(text.charAt(i)));
			}
		}
		return text.toString();
	}
}
