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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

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
			? new Body(EntityTypes.EVOKER, Role.UNDEAD, 1, 0, 0) : bodyFor(race, figure.id());
		Mob mob = body.type().create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		// The role has to be set before the mob enters the level, because its goals are chosen then.
		mob.setAttached(CreatureData.ROLE, body.role());
		if (body.role() == Role.BEAST) {
			Megabeasts.setRace(mob, race);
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

	/**
	 * Spawns an armed outlaw who attacks everyone outside the gang, players included. Killing one is no crime.
	 *
	 * @param figure the named bandit, or null for an ordinary gang member
	 * @param gangId the gang's entity id in the export
	 * @param race   creature id, such as HUMAN
	 * @return the bandit, or null if Minecraft refuses the spawn
	 */
	public static Mob spawnBandit(ServerLevel level, BlockPos pos, HistoricalFigure figure, int gangId, String race) {
		return spawnFighter(level, pos, figure, Role.BANDIT, gangId, race, "Bandit", figure == null ? Items.STONE_AXE : Items.IRON_AXE);
	}

	private static Mob spawnFighter(ServerLevel level, BlockPos pos, HistoricalFigure figure, Role role, int civId, String race,
			String title, Item axe) {
		// Leaders fight up close, and about a third of the others shoot.
		boolean shoots = figure == null && level.getRandom().nextInt(3) == 0;
		EntityType<? extends Mob> type = shoots ? EntityTypes.PILLAGER : EntityTypes.VINDICATOR;
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		mob.setAttached(CreatureData.ROLE, role);
		MobRoles.joinCivilization(mob, civId, race);
		mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(shoots ? Items.CROSSBOW : axe));
		if (figure == null) {
			mob.setCustomName(Component.literal(title));
		} else {
			mob.addTag(FIGURE_TAG + figure.id());
			mob.setCustomName(Component.literal(capitalized(figure.name())));
		}
		mob.setPersistenceRequired();
		return level.addFreshEntity(mob) ? mob : null;
	}

	/**
	 * Spawns a fighter for a civilization at war. It attacks its civilization's enemies, but a player only if they are one
	 * or hit a soldier first. Goblins are goblins wherever they go, so those still attack every player.
	 *
	 * @param figure the named leader, or null for an ordinary soldier
	 * @param civId  the civilization's entity id in the export
	 * @param race   creature id, such as DWARF
	 * @return the soldier, or null if Minecraft refuses the spawn
	 */
	public static Mob spawnSoldier(ServerLevel level, BlockPos pos, HistoricalFigure figure, int civId, String race) {
		boolean goblin = race.equalsIgnoreCase("GOBLIN");
		return spawnFighter(level, pos, figure, goblin ? Role.GOBLIN : Role.SOLDIER, civId, race, goblin ? "Goblin" : "Soldier",
			figure == null ? Items.IRON_AXE : Items.DIAMOND_AXE);
	}

	/** The historical figure's id, or -1 if the mob is nobody in particular. */
	public static int figureId(Mob mob) {
		return mob.entityTags().stream().filter(tag -> tag.startsWith(FIGURE_TAG)).findFirst()
			.map(tag -> Integer.parseInt(tag.substring(FIGURE_TAG.length()))).orElse(-1);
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

	private static Body bodyFor(String race, int figureId) {
		if (CITIZENS.contains(race)) {
			return new Body(EntityTypes.VILLAGER, Role.CITIZEN, 1, 0, 0);
		}
		if (race.equals("GOBLIN")) {
			return new Body(EntityTypes.VINDICATOR, Role.GOBLIN, 1, 0, 0);
		}
		BeastKind kind = BeastKind.of(race, figureId);
		EntityType<? extends Mob> type = switch (kind.body()) {
			case BRUTE -> EntityTypes.RAVAGER;
			case GIANT -> EntityTypes.VINDICATOR;
			case SPIDER -> EntityTypes.SPIDER;
			case STATUE -> EntityTypes.IRON_GOLEM;
		};
		return new Body(type, Role.BEAST, kind.scale(), kind.health(), kind.damage());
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
