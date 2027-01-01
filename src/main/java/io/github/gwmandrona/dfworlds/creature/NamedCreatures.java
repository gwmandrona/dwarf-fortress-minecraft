package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.curse.WereKind;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.smithing.Arsenal;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.underworld.Fiend;
import java.util.List;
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
import net.minecraft.world.entity.monster.cubemob.MagmaCube;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Gives people and beasts from the exported history a body in Minecraft. */
public final class NamedCreatures {
	/** Followed by the historical figure's id. */
	public static final String FIGURE_TAG = "dfworlds.figure.";

	/** Marks the nameless demons of the underworld. */
	public static final String FIEND_TAG = "dfworlds.fiend";

	/** On the guards of a town. */
	public static final String WATCH_TAG = "dfworlds.watch";

	private static final Set<String> CITIZENS = Set.of("DWARF", "HUMAN", "ELF", "GNOME", "KOBOLD");

	private static final double VAMPIRE_HEALTH = 60;
	private static final double VAMPIRE_DAMAGE = 9;
	private static final double VAMPIRE_SPEED = 0.42;
	private static final double TRADER_HEALTH = 40;

	private record Body(EntityType<? extends Mob> type, Role role, double scale, double health, double damage) {
	}

	private static final Body CITIZEN = new Body(EntityTypes.VILLAGER, Role.CITIZEN, 1, 0, 0);

	private NamedCreatures() {
	}

	/** Spawns the figure, or returns null if Minecraft refuses the spawn. The caller checks that the figure is alive. */
	public static Mob spawn(ServerLevel level, BlockPos pos, HistoricalFigure figure) {
		String race = figure.race().toUpperCase(Locale.ROOT);
		return spawn(level, pos, figure, race, isNecromancer(figure) && isInTower(level, pos)
			? new Body(EntityTypes.EVOKER, Role.UNDEAD, 1, 0, 0)
			// Towns take in all kinds, such as jaguar men. Those live there like anyone else.
			: Beasts.isBeast(figure) || race.equals("GOBLIN") ? bodyFor(race) : CITIZEN);
	}

	/**
	 * Spawns a werebeast under a full moon. It attacks everyone.
	 *
	 * @param figure whoever turned into it, or null for a stranger
	 */
	public static Mob spawnWerebeast(ServerLevel level, BlockPos pos, HistoricalFigure figure, WereKind kind) {
		String race = kind.name();
		Mob mob = spawn(level, pos, figure, race, bodyFor(race), Curses.WERE_TAG);
		if (mob != null && figure == null) {
			mob.setCustomName(Component.literal(capitalized(kind.title())));
		}
		return mob;
	}

	/** Spawns a vampire who no longer hides. They fight to the end, and everyone's hand is against them. */
	public static Mob spawnVampire(ServerLevel level, BlockPos pos, HistoricalFigure vampire) {
		Mob mob = spawn(level, pos, vampire, vampire.race().toUpperCase(Locale.ROOT), new Body(EntityTypes.VINDICATOR, Role.UNDEAD, 1, 0, 0), Curses.VAMPIRE_TAG);
		if (mob != null) {
			setBase(mob, Attributes.MAX_HEALTH, VAMPIRE_HEALTH);
			setBase(mob, Attributes.ATTACK_DAMAGE, VAMPIRE_DAMAGE);
			setBase(mob, Attributes.MOVEMENT_SPEED, VAMPIRE_SPEED);
			mob.setHealth(mob.getMaxHealth());
			mob.setCustomName(Component.literal(capitalized(vampire.name()) + ", Vampire"));
		}
		return mob;
	}

	private static Mob spawn(ServerLevel level, BlockPos pos, HistoricalFigure figure, String race, Body body, String... tags) {
		Mob mob = body.type().create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		// The role has to be set before the mob enters the level, because its goals are chosen then.
		mob.setAttached(CreatureData.ROLE, body.role());
		if (body.role() == Role.BEAST) {
			Megabeasts.setRace(mob, race);
			if (mob instanceof Behemoth behemoth) {
				behemoth.setForm(Forms.of(ExportedWorld.of(level).world(), race, figure.id(), figure.spheres()));
			} else if (mob instanceof LegendaryBeast legend) {
				legend.setBreed(Breed.of(race).orElseThrow(), twistOf(level, figure));
			} else {
				setBase(mob, Attributes.SCALE, body.scale());
				setBase(mob, Attributes.MAX_HEALTH, body.health());
				setBase(mob, Attributes.ATTACK_DAMAGE, body.damage());
				mob.setHealth(mob.getMaxHealth());
			}
		} else {
			MobRoles.joinCivilization(mob, civilizationOf(figure), race);
		}
		List.of(tags).forEach(mob::addTag);
		if (figure != null) {
			mob.addTag(FIGURE_TAG + figure.id());
			mob.setCustomName(Component.literal(capitalized(figure.name())));
		}
		mob.setPersistenceRequired();
		return level.addFreshEntity(mob) ? mob : null;
	}

	/**
	 * Spawns a nameless demon. It attacks every people, and vanishes once it is far from any player.
	 *
	 * @param name what this world calls its kind
	 */
	public static Mob spawnFiend(ServerLevel level, BlockPos pos, Fiend kind, String name) {
		EntityType<? extends Mob> type = switch (kind) {
			case BRUTE -> EntityTypes.RAVAGER;
			case REAVER -> EntityTypes.WITHER_SKELETON;
			case SLAG -> EntityTypes.MAGMA_CUBE;
			case FLAME -> EntityTypes.BLAZE;
		};
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		mob.setAttached(CreatureData.ROLE, Role.BEAST);
		if (kind == Fiend.BRUTE) {
			// Small enough for a passage, and no match for a named one.
			setBase(mob, Attributes.SCALE, 0.65);
			setBase(mob, Attributes.MAX_HEALTH, 45);
			setBase(mob, Attributes.ATTACK_DAMAGE, 8);
			mob.setHealth(mob.getMaxHealth());
		} else if (mob instanceof MagmaCube slag) {
			slag.setSize(3, true);
		} else if (kind == Fiend.REAVER) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
		}
		mob.addTag(FIEND_TAG);
		mob.setCustomName(Component.literal(capitalized(name)));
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

	/** Spawns the immortal who guards a mysterious place, in the arms of an age long gone. */
	public static Mob spawnGuardian(ServerLevel level, BlockPos pos, HistoricalFigure figure) {
		int rank = Beasts.guardianRank(figure);
		Mob mob = spawnFighter(level, pos, figure, Role.BANDIT, civilizationOf(figure), figure.race(), "Guardian", Items.NETHERITE_AXE);
		if (mob != null) {
			setBase(mob, Attributes.MAX_HEALTH, 40 + 40 * rank);
			setBase(mob, Attributes.ARMOR, 4 + 4 * rank);
			setBase(mob, Attributes.KNOCKBACK_RESISTANCE, 0.5);
			mob.setHealth(mob.getMaxHealth());
		}
		return mob;
	}

	private static Mob spawnFighter(ServerLevel level, BlockPos pos, HistoricalFigure figure, Role role, int civId, String race,
			String title, Item axe, String... tags) {
		// Leaders fight up close, and about a third of the others shoot.
		boolean shoots = figure == null && level.getRandom().nextInt(3) == 0;
		EntityType<? extends Mob> type = shoots ? EntityTypes.PILLAGER : EntityTypes.VINDICATOR;
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) {
			return null;
		}
		mob.setAttached(CreatureData.ROLE, role);
		MobRoles.joinCivilization(mob, civId, race);
		if (shoots || axe == Items.NETHERITE_AXE) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(shoots ? Items.CROSSBOW : axe));
		} else {
			Arsenal.arm(level, mob, new ItemStack(axe), race, figure == null ? -1 : figure.id());
		}
		if (figure == null) {
			mob.setCustomName(Component.literal(title));
		} else {
			mob.addTag(FIGURE_TAG + figure.id());
			mob.setCustomName(Component.literal(capitalized(figure.name())));
		}
		for (String tag : tags) {
			mob.addTag(tag);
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

	/** Spawns a guard for a town. They keep the peace there, and never leave it. */
	public static Mob spawnWatchman(ServerLevel level, BlockPos pos, int civId, String race, String staffTag) {
		return spawnFighter(level, pos, null, Role.GUARD, civId, race, race.equalsIgnoreCase("DWARF") ? "Hall Guard" : race.equalsIgnoreCase("ELF") ? "Grove Warden" : "Town Guard", Items.IRON_AXE, WATCH_TAG, staffTag);
	}

	/**
	 * Spawns someone who travels with goods. They have nothing to do until the caller gives them goals and offers.
	 *
	 * @param figure who it is, or null for a trader without a name
	 */
	public static WanderingTrader spawnTrader(ServerLevel level, BlockPos pos, HistoricalFigure figure, int civId, String race) {
		WanderingTrader trader = EntityTypes.WANDERING_TRADER.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (trader == null) {
			return null;
		}
		// Vanilla's goals have them drink themselves invisible at night and run from everything.
		((MobAccessor) trader).dfworlds$goals().removeAllGoals(goal -> true);
		trader.setAttached(CreatureData.ROLE, Role.CITIZEN);
		MobRoles.joinCivilization(trader, civId, race);
		setBase(trader, Attributes.MAX_HEALTH, TRADER_HEALTH);
		trader.setHealth(trader.getMaxHealth());
		trader.setDespawnDelay(0);
		trader.setCustomName(Component.literal(figure == null ? "Trader" : capitalized(figure.name())));
		if (figure != null) {
			trader.addTag(FIGURE_TAG + figure.id());
		}
		trader.setPersistenceRequired();
		return level.addFreshEntity(trader) ? trader : null;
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

	/** True if this person looks and lives like the people of a town, and does not fight everyone. */
	public static boolean isCitizen(HistoricalFigure figure) {
		String race = figure.race().toUpperCase(Locale.ROOT);
		return CITIZENS.contains(race) || !Beasts.isBeast(figure) && !race.equals("GOBLIN");
	}

	/** What sets it apart from others of its breed. It follows from history, so it is the same after every load. */
	static int twistOf(ServerLevel level, HistoricalFigure figure) {
		return Breed.twist(ExportedWorld.of(level).world().name(), figure.id(), figure.sex() != HistoricalFigure.FEMALE);
	}

	private static Body bodyFor(String race) {
		if (CITIZENS.contains(race)) {
			return CITIZEN;
		}
		if (race.equals("GOBLIN")) {
			return new Body(EntityTypes.VINDICATOR, Role.GOBLIN, 1, 0, 0);
		}
		BeastKind kind = BeastKind.of(race);
		if (Forms.hasForm(race)) {
			// Its form decides on the rest.
			return new Body(Behemoth.TYPE, Role.BEAST, 1, 0, 0);
		}
		if (Breed.of(race).isPresent()) {
			return new Body(LegendaryBeast.TYPE, Role.BEAST, 1, 0, 0);
		}
		EntityType<? extends Mob> type = switch (kind.body()) {
			case BRUTE -> EntityTypes.RAVAGER;
			case GIANT -> EntityTypes.VINDICATOR;
			case SPIDER -> EntityTypes.SPIDER;
			case WOLF -> EntityTypes.WOLF;
			case BEAR -> EntityTypes.POLAR_BEAR;
		};
		return new Body(type, Role.BEAST, kind.scale(), kind.health(), kind.damage());
	}

	static int civilizationOf(HistoricalFigure figure) {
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
