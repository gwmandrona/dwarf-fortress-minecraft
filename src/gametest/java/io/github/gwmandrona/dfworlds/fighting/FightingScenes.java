package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Sets up fighters and masters for the test in the real client. */
public final class FightingScenes {
	private static final int UP = 60;
	private static BlockPos room;
	private static Mob foe;
	private static School school;
	private static Villager master;

	private FightingScenes() {
	}

	/** A yard with walls of stone, high up, where nobody disturbs anyone. */
	public static void yard(ServerPlayer player) {
		ServerLevel level = player.level();
		room = player.blockPosition().above(UP);
		for (BlockPos pos : BlockPos.betweenClosed(room.offset(-8, -1, -9), room.offset(8, 5, 6))) {
			int x = pos.getX() - room.getX(), y = pos.getY() - room.getY(), z = pos.getZ() - room.getZ();
			boolean wall = Math.abs(x) == 8 || z == -9 || z == 6;
			level.setBlockAndUpdate(pos, (y == -1 ? Blocks.POLISHED_ANDESITE : wall && y < 3 ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState());
		}
		stand(player);
		player.getInventory().clearContent();
	}

	private static void stand(ServerPlayer player) {
		player.teleportTo(player.level(), room.getX() + 0.5, room.getY(), room.getZ() + 1.5, Set.of(), 180, 5, true);
	}

	/** Somebody who has learned one style and heard of the others. */
	public static void pupil(ServerPlayer player) {
		List<School> all = Fighting.schools(player.level()).all();
		School first = all.stream().filter(s -> s.weapon() == Weapon.SWORD).findFirst().orElseThrow();
		Fighting.change(player, training -> {
			while (!training.teach(first).isEmpty()) {
				// Until there is no lesson left.
			}
			for (int i = 0; i < Training.FAMILIAR + 5; i++) {
				training.used(first.first());
			}
			all.stream().limit(6).forEach(s -> training.hear(s.founder()));
		});
	}

	public static void learnAll(ServerPlayer player) {
		FightingCommands.learnAll(player);
		Fighting.change(player, training -> {
			training.choose(Weapon.SWORD, false, Move.WHIRL);
			training.choose(Weapon.SWORD, true, Move.RIPOSTE);
		});
	}

	public static void hold(ServerPlayer player, Weapon weapon) {
		player.setItemInHand(InteractionHand.MAIN_HAND, Fighting.sample(weapon));
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
	}

	public static void focus(ServerPlayer player, float focus) {
		Combatants.of(player).focus = focus;
		Combatants.of(player).lastFight = player.level().getGameTime();
	}

	public static float focus(ServerPlayer player) {
		return Combatants.focus(player);
	}

	/** Three who can take a lot and do nothing. */
	public static void crowd(ServerPlayer player) {
		stand(player);
		clear(player);
		for (int i = -1; i <= 1; i++) {
			Mob mob = FightingCommands.foe(player, Weapon.AXE);
			mob.snapTo(room.getX() + 0.5 + i * 1.6, room.getY(), room.getZ() - 0.9 + Math.abs(i) * 0.8, 0, 0);
			mob.setNoAi(true);
		}
	}

	private static void clear(ServerPlayer player) {
		player.level().getEntities(EntityTypes.HUSK, mob -> true).forEach(Mob::discard);
	}

	public static boolean isCrowdHurt(ServerPlayer player) {
		return player.level().getEntities(EntityTypes.HUSK, mob -> mob.getHealth() < mob.getMaxHealth()).size() == 3;
	}

	/** Somebody shows what they are about to do. Call {@link #winding} each tick. */
	public static void sign(ServerPlayer player, Weapon weapon, Move move) {
		stand(player);
		clear(player);
		player.setHealth(player.getMaxHealth());
		foe = FightingCommands.foe(player, weapon);
		foe.snapTo(room.getX() + 0.5, room.getY(), room.getZ() - 2.2, 0, 0);
		foe.setNoAi(true);
		Foes.begin(foe, player, move, weapon, 1);
	}

	public static boolean winding(ServerPlayer player) {
		return Foes.go(foe);
	}

	// --- A master at home ----------------------------------------------------------------------------------------------------

	/** Next to the gate of a town with a master. */
	public static void visitMaster(ServerPlayer player) {
		clear(player);
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		school = Fighting.schools(level).all().stream().filter(s -> s.weapon() != Weapon.FISTS && !s.weapon().isRanged() && Masters.of(level, s).isPresent()
			&& story.place(s.home()).filter(p -> !p.plan().underground()).isPresent()).findFirst().orElseThrow();
		StoryLevel.PlacedSite town = story.place(school.home()).orElseThrow();
		int x = town.centerX() + 6, z = town.centerZ() + 6;
		player.teleportTo(level, x + 0.5, story.dry().at(x, z) + 1, z + 0.5, Set.of(), 180, 5, true);
	}

	/** False until they are there. */
	public static boolean bringMaster(ServerPlayer player) {
		int id = Masters.of(player.level(), school).orElseThrow().id();
		master = player.level().getEntities(EntityTypes.VILLAGER, v -> NamedCreatures.figureId(v) == id).stream().findFirst().orElse(null);
		if (master == null) {
			return false;
		}
		master.teleportTo(player.getX(), player.getY(), player.getZ() - 2.5);
		return true;
	}

	public static void talk(ServerPlayer player) {
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, master, null);
	}

	public static void duel(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
		master.teleportTo(player.getX(), player.getY(), player.getZ() - 3.5);
		Duels.begin(master, player, school, won -> { });
	}

	public static boolean isFighting(ServerPlayer player) {
		return Duels.areDueling(master, player);
	}

	/** Keeps the player on their feet. */
	public static void rest(ServerPlayer player) {
		player.setHealth(player.getMaxHealth());
	}
}
