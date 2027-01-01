package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.hunt.Quarries;
import io.github.gwmandrona.dfworlds.hunt.Species;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.underworld.Fiend;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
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

/** Gives a body to the great threat of a world, and to those who fight for it. */
public final class Foes {
	/** On the threat itself, and on its host. */
	public static final String FOE = "dfworlds.foe", HOST = "dfworlds.foe.host";
	private static final double SPEED = 0.33;

	private Foes() {}

	/** A god has no body in history. It takes the shape of a titan, as its spheres would have it. */
	private static String raceOf(Doom doom, HistoricalFigure figure) { return doom.origin() == Origin.GOD ? "TITAN" : figure.race().toUpperCase(Locale.ROOT); }

	private static Form formOf(DfWorld world, Doom doom, HistoricalFigure figure) {
		return doom.origin() == Origin.KING || doom.origin() == Origin.SORCERER || !Forms.hasForm(raceOf(doom, figure)) ? null : Forms.of(world, raceOf(doom, figure), figure.id(), figure.spheres());
	}

	/** What hunters would call it, so that it has a weakness which players can learn. */
	public static Species speciesOf(DfWorld world, Doom doom, HistoricalFigure figure) {
		Form form = formOf(world, doom, figure);
		if (form != null) return Species.lone("" + figure.id(), NamedCreatures.capitalized(figure.name()), form);
		String race = raceOf(doom, figure);
		Species known = switch (doom.origin()) {
			case KING -> Species.ofBody("wither_skeleton");
			case SORCERER -> Species.ofBody("husk");
			default -> Breed.of(race).map(breed -> Species.ofBody("breed " + breed.name())).orElseGet(() -> Species.ofBody(switch (BeastKind.of(race).body()) {
				case SPIDER -> "spider";
				case WOLF -> "wolf";
				case BEAR -> "polar_bear";
				default -> "ravager";
			}));
		};
		return known == null ? Species.ofBody("ravager") : known;
	}

	/** Spawns the threat itself, or returns null if Minecraft refuses. It is not in the world of history as a body, so its death is only written down by whoever plays the fight. */
	public static Mob spawnFoe(ServerLevel level, BlockPos pos, Doom doom, double health) {
		DfWorld world = ExportedWorld.of(level).world();
		HistoricalFigure figure = world.figure(doom.figure());
		if (figure == null) return null;
		String race = raceOf(doom, figure);
		Form form = formOf(world, doom, figure);
		BeastKind kind = BeastKind.of(race);
		EntityType<? extends Mob> type = switch (doom.origin()) {
			case KING -> EntityTypes.WITHER_SKELETON;
			case SORCERER -> EntityTypes.EVOKER;
			default -> form != null ? Behemoth.TYPE : Breed.of(race).isPresent() ? LegendaryBeast.TYPE : switch (kind.body()) {
				case BRUTE, GIANT -> EntityTypes.RAVAGER;
				case SPIDER -> EntityTypes.SPIDER;
				case WOLF -> EntityTypes.WOLF;
				case BEAR -> EntityTypes.POLAR_BEAR;
			};
		};
		Mob foe = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (foe == null) return null;
		boolean dead = doom.origin() == Origin.KING || doom.origin() == Origin.SORCERER;
		foe.setAttached(CreatureData.ROLE, dead ? Role.UNDEAD : Role.BEAST);
		if (!dead) Megabeasts.setRace(foe, race);
		if (foe instanceof Behemoth behemoth) {
			behemoth.setForm(form);
		} else if (foe instanceof LegendaryBeast legend) {
			legend.setBreed(Breed.of(race).orElseThrow(), NamedCreatures.twistOf(level, figure));
		} else if (dead) {
			set(foe, Attributes.SCALE, doom.origin() == Origin.KING ? 1.5 : 1.6);
			set(foe, Attributes.MOVEMENT_SPEED, doom.origin() == Origin.KING ? SPEED : 0.45);
			set(foe, Attributes.ATTACK_DAMAGE, 6);
		} else {
			set(foe, Attributes.SCALE, kind.scale() * 1.3);
			set(foe, Attributes.ATTACK_DAMAGE, Math.max(8, kind.damage()));
		}
		if (doom.origin() == Origin.KING) {
			wear(foe, EquipmentSlot.MAINHAND, Items.NETHERITE_SWORD);
			wear(foe, EquipmentSlot.HEAD, Items.GOLDEN_HELMET);
			wear(foe, EquipmentSlot.CHEST, Items.NETHERITE_CHESTPLATE);
		}
		set(foe, Attributes.MAX_HEALTH, health);
		set(foe, Attributes.KNOCKBACK_RESISTANCE, 0.9);
		set(foe, Attributes.FOLLOW_RANGE, 48);
		foe.setHealth(foe.getMaxHealth());
		foe.addTag(FOE);
		foe.setCustomName(Component.literal(NamedCreatures.capitalized(figure.name())));
		foe.setPersistenceRequired();
		Loot.markWorthless(foe);
		Quarries.mark(foe, speciesOf(world, doom, figure));
		return level.addFreshEntity(foe) ? foe : null;
	}

	/** Spawns one of those who fight for it. */
	public static Mob spawnHost(ServerLevel level, BlockPos pos, Origin origin) {
		RandomSource random = level.getRandom();
		Mob mob = switch (origin) {
			case DEMON -> {
				Fiend kind = List.of(Fiend.REAVER, Fiend.FLAME, Fiend.SLAG, Fiend.REAVER, Fiend.BRUTE).get(random.nextInt(5));
				Mob fiend = NamedCreatures.spawnFiend(level, pos, kind, kind.nameIn(ExportedWorld.of(level).world()));
				if (fiend != null) fiend.addTag(HOST);
				yield fiend;
			}
			case BEAST -> random.nextInt(4) == 0 ? body(level, pos, EntityTypes.RAVAGER, Role.BEAST, 0.55, 36, 6) : random.nextBoolean() ? body(level, pos, EntityTypes.WOLF, Role.BEAST, 1.35, 20, 4) : body(level, pos, EntityTypes.SPIDER, Role.BEAST, 1.25, 22, 4);
			case SORCERER -> body(level, pos, random.nextBoolean() ? EntityTypes.HUSK : random.nextBoolean() ? EntityTypes.ZOMBIE : EntityTypes.SKELETON, Role.UNDEAD, 1, 0, 0);
			case KING -> body(level, pos, random.nextInt(3) == 0 ? EntityTypes.STRAY : EntityTypes.SKELETON, Role.UNDEAD, 1.08, 24, 0);
			case GOD -> body(level, pos, random.nextInt(3) == 0 ? EntityTypes.PILLAGER : EntityTypes.VINDICATOR, Role.BEAST, 1, 0, 0);
		};
		if (mob == null || origin == Origin.DEMON) return mob;
		switch (origin) {
			case SORCERER -> {
				// The sun would end them, or there would be no danger by day.
				wear(mob, EquipmentSlot.HEAD, Items.LEATHER_HELMET);
				if (mob.getType() == EntityTypes.SKELETON) wear(mob, EquipmentSlot.MAINHAND, Items.BOW);
			}
			case KING -> {
				wear(mob, EquipmentSlot.HEAD, Items.IRON_HELMET);
				wear(mob, EquipmentSlot.CHEST, Items.CHAINMAIL_CHESTPLATE);
				wear(mob, EquipmentSlot.MAINHAND, mob.getType() == EntityTypes.STRAY ? Items.BOW : Items.IRON_SWORD);
				mob.setCustomName(Component.literal("Fallen Soldier"));
			}
			case GOD -> {
				wear(mob, EquipmentSlot.MAINHAND, mob.getType() == EntityTypes.PILLAGER ? Items.CROSSBOW : Items.GOLDEN_AXE);
				mob.setCustomName(Component.literal("Devout"));
			}
			default -> {}
		}
		mob.addTag(HOST);
		mob.setPersistenceRequired();
		return level.addFreshEntity(mob) ? mob : null;
	}

	/** Makes one of the host the leader of a pack. */
	public static void promote(Mob mob, Doom doom) {
		set(mob, Attributes.MAX_HEALTH, 30 + 15 * doom.stage());
		if (mob.getAttribute(Attributes.SCALE) instanceof AttributeInstance scale) scale.setBaseValue(scale.getBaseValue() * 1.25);
		mob.setHealth(mob.getMaxHealth());
		mob.setCustomName(Component.literal("Herald of " + doom.title()));
		mob.setPersistenceRequired();
	}

	private static Mob body(ServerLevel level, BlockPos pos, EntityType<? extends Mob> type, Role role, double scale, double health, double damage) {
		Mob mob = type.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (mob == null) return null;
		mob.setAttached(CreatureData.ROLE, role);
		set(mob, Attributes.SCALE, scale);
		if (health > 0) set(mob, Attributes.MAX_HEALTH, health);
		if (damage > 0) set(mob, Attributes.ATTACK_DAMAGE, damage);
		mob.setHealth(mob.getMaxHealth());
		return mob;
	}

	private static void wear(Mob mob, EquipmentSlot slot, Item item) {
		mob.setItemSlot(slot, new ItemStack(item));
		mob.setDropChance(slot, 0);
	}

	private static void set(Mob mob, Holder<Attribute> attribute, double value) {
		if (mob.getAttribute(attribute) instanceof AttributeInstance instance) instance.setBaseValue(value);
	}
}
