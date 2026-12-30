package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.blight.Husks;
import io.github.gwmandrona.dfworlds.coin.Loot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.player.Player;

/** Bodies that cursed land has taken: husks that a cloud made of the living, and the dead that got up by themselves. */
public final class Turned {
	/** On those who got up. They do not do so twice. */
	public static final String RISEN_TAG = "dfworlds.got_up";
	/** The dead rot, so they are weaker than they were, but husks feel no pain. */
	private static final double HUSK_HEALTH = 28;

	private Turned() {
	}

	/** True for wild animals and for nameless soldiers, goblins and bandits. */
	public static boolean canTurn(Mob mob) {
		if (!mob.isAlive() || mob.isPassenger() || Surrender.hasSurrendered(mob)) return false;
		if (mob instanceof Animal animal) return Wildlife.isGame(animal);
		Role role = MobRoles.of(mob);
		return (role == Role.GOBLIN || role == Role.BANDIT || role == Role.SOLDIER) && NamedCreatures.figureId(mob) < 0;
	}

	/** @param word what people call one, such as "thrall". Null if Minecraft refuses. */
	public static Mob turn(ServerLevel level, Mob mob, String word) {
		Mob husk = mob instanceof Animal ? animal(level, mob, word) : person(level, mob, word);
		if (husk == null) return null;
		// Whoever counts the living has lost one.
		mob.ejectPassengers();
		mob.setHealth(0);
		mob.discard();
		return husk;
	}

	private static Mob person(ServerLevel level, Mob mob, String word) {
		String who = switch (MobRoles.of(mob)) {
			case GOBLIN -> "Goblin ";
			case BANDIT -> "Bandit ";
			default -> "Soldier ";
		};
		return Necromancy.rise(level, mob.blockPosition(), EntityTypes.HUSK, "", mob.getScale(), husk -> {
			husk.setCustomName(Component.literal(NamedCreatures.capitalized(who + word)));
			husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(HUSK_HEALTH);
			husk.setHealth(husk.getMaxHealth());
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				if (!mob.getItemBySlot(slot).isEmpty() && slot.getType() != EquipmentSlot.Type.ANIMAL_ARMOR) husk.setItemSlot(slot, mob.getItemBySlot(slot).copy());
			}
		});
	}

	private static Mob animal(ServerLevel level, LivingEntity animal, String word) {
		Behemoth husk = NightSpawner.spawnDead(level, animal.blockPosition(), Husks.of(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getPath(), new java.util.Random(animal.getId())),
			animal.getType().getDescription().getString() + " " + word, RISEN_TAG);
		if (husk != null) Loot.markWorthless(husk);
		return husk;
	}

	// --- The dead --------------------------------------------------------------------------------------------------------

	/** What is left of someone who died where the dead do not rest. */
	public interface Remains {
		/** Null if Minecraft refuses. */
		Mob rise(ServerLevel level, BlockPos pos);
	}

	/** Null for those who stay down: beasts, golems, pets, and whoever got up once already. */
	public static Remains remainsOf(LivingEntity dead) {
		if (dead.entityTags().contains(RISEN_TAG) || MobRoles.of(dead) == Role.BEAST || Necromancers.isServant(dead) || Necromancy.hasNecromancerNear(dead)) return null;
		if (dead instanceof Animal animal) {
			if (!Wildlife.isGame(animal)) return null;
			// The entity is gone by the time this is asked again.
			var form = Husks.of(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).getPath(), new java.util.Random(animal.getId()));
			String name = "Dead " + animal.getType().getDescription().getString().toLowerCase(java.util.Locale.ROOT);
			return (level, pos) -> worthless(NightSpawner.spawnDead(level, pos, form, name, RISEN_TAG));
		}
		if (dead instanceof Spider) {
			var form = Husks.of("spider", new java.util.Random(dead.getId()));
			return (level, pos) -> worthless(NightSpawner.spawnDead(level, pos, form, "Dead spider", RISEN_TAG));
		}
		boolean wasDead = MobRoles.of(dead) == Role.UNDEAD && dead instanceof net.minecraft.world.entity.monster.zombie.Zombie;
		if (!wasDead && !Necromancy.isPerson(dead)) return null;
		// Not much is left of those who were dead before.
		EntityType<? extends Mob> body = wasDead ? EntityTypes.SKELETON : Necromancy.bodyOf(dead);
		String name = !wasDead && (dead instanceof Player || dead.hasCustomName()) ? dead.getName().getString() : "";
		double height = dead.getScale();
		return (level, pos) -> worthless(Necromancy.rise(level, pos, body, name, height, mob -> mob.addTag(RISEN_TAG)));
	}

	/** Someone nameless out of the ground. */
	public static Mob nameless(ServerLevel level, BlockPos pos, String tag) {
		return worthless(Necromancy.rise(level, pos, level.getRandom().nextInt(3) == 0 ? EntityTypes.SKELETON : EntityTypes.ZOMBIE, "", 1, mob -> {
			mob.addTag(RISEN_TAG);
			mob.addTag(tag);
		}));
	}

	private static Mob worthless(Mob mob) {
		if (mob != null) Loot.markWorthless(mob);
		return mob;
	}
}
