package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Puts players among runes, for the tests of the server and of the client. */
public final class RuneScenes {
	private RuneScenes() {}

	/** The signs for this, in the script of the level. */
	public static List<Integer> write(ServerLevel level, Sense... senses) { return Stream.of(senses).map(Runes.script(level)::sign).toList(); }

	/** A power on the side of a moment where it reaches others, or its bearer. */
	public static List<Integer> write(ServerLevel level, Sense power, boolean outward, Sense moment, Sense... rest) {
		List<Sense> all = new ArrayList<>(outward == Runes.script(level).outwardFirst() ? List.of(power, moment) : List.of(moment, power));
		all.addAll(List.of(rest));
		return write(level, all.toArray(Sense[]::new));
	}

	public static ItemStack carved(ItemStack stack, List<Integer> signs) {
		stack.set(Carving.TYPE, new Carving(signs, 1, 1));
		return stack;
	}

	public static void learn(ServerPlayer player, Sense... senses) {
		Runebook.change(player, cipher -> {
			for (Sense sense : senses) cipher.teach(sense);
			return null;
		});
	}

	public static Cipher book(ServerPlayer player) { return Runebook.of(player); }

	/** A flat meadow at noon with one old stone and one of the player's own. */
	public static void clear(ServerPlayer player) {
		ServerLevel level = player.level();
		player.getInventory().clearContent();
		BlockPos middle = new BlockPos(player.getBlockX(), 200, player.getBlockZ());
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-24, -2, -24), middle.offset(24, 14, 24))) {
			level.setBlock(pos, (pos.getY() < 199 ? Blocks.DIRT : pos.getY() == 199 ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
		}
		Runestones.put(level, middle.offset(-1, 0, 4), Direction.NORTH, Inscriptions.lonely(Runes.script(level), new Random(3)));
		level.setBlockAndUpdate(middle.offset(1, 0, 4), Runes.STONE.defaultBlockState().setValue(RunestoneBlock.FACING, Direction.NORTH));
		if (level.getBlockEntity(middle.offset(1, 0, 4)) instanceof RunestoneBlockEntity stone) stone.carve(new Carving(write(level, Sense.STONE, Sense.LIFE, Sense.STILLNESS, Sense.BLOOD), 1, 1));
		player.teleportTo(level, middle.getX() + 0.5, 200, middle.getZ() + 1.5, java.util.Set.of(), 0, 12, false);
	}

	/** Reads a dozen stones and guesses the rest of one. */
	public static void study(ServerPlayer player) {
		ServerLevel level = player.level();
		Script script = Runes.script(level);
		Random random = new Random(8);
		Runebook.change(player, cipher -> {
			for (int i = 0; i < 8; i++) cipher.add(Inscriptions.lonely(script, random));
			for (Clue clue : cipher.clues()) for (int sign : clue.signs()) if (cipher.known(sign) == null) cipher.pencil(sign, script.sense(sign));
			return null;
		});
		RunePayloads.send(player);
	}

	public static void openNotes(ServerPlayer player) { RunePayloads.show(player, RunePayloads.Page.RUNES); }

	/** Knows everything, with a chisel, a sword and plenty to fill runes with. */
	public static void equip(ServerPlayer player) {
		RuneCommands.learnAll(player);
		PlayerSkills.practice(player, Skill.ENGRAVER, SkillLevels.experienceFor(8));
		player.getInventory().clearContent();
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Runes.CHISEL));
		player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.IRON_SWORD));
		player.getInventory().add(new ItemStack(Items.LAPIS_LAZULI, 20));
		RunePayloads.send(player);
	}

	public static List<Integer> wildfire(ServerLevel level) { return write(level, Sense.FIRE, Sense.WIND, Sense.STRIKE, Sense.BLOOD); }

	public static boolean isCarved(ServerPlayer player) { return Carving.of(player.getOffhandItem()) != null; }

	/** Surrounds the player with helpless foes, and lets a great word work. */
	public static void unleash(ServerPlayer player, Great word) {
		ServerLevel level = player.level();
		level.getEntitiesOfClass(Mob.class, new AABB(player.blockPosition()).inflate(40)).forEach(Mob::discard);
		for (int i = 0; i < 6; i++) {
			Monster foe = EntityTypes.SKELETON.create(level, EntitySpawnReason.COMMAND);
			double angle = Math.PI * 2 * i / 6 + 0.4;
			foe.snapTo(player.getX() + Math.cos(angle) * 5, player.getY(), player.getZ() + 5 + Math.sin(angle) * 2, 180, 0);
			foe.setNoAi(true);
			foe.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
			level.addFreshEntity(foe);
		}
		Workings.speak(level, player, null, new Reading.Phrase(Sense.SLAYING, List.of(), List.of(), java.util.Optional.of(word), 1.5), 1);
	}

	/** Two things with runes, whose words the player can read. */
	public static ItemStack famous(ServerLevel level) {
		ItemStack sword = carved(new ItemStack(Items.IRON_SWORD), write(level, Sense.STORM, true, Sense.STRIKE, Sense.BLOOD));
		sword.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("The Hollow Thunder"));
		return sword;
	}

	static boolean didCarve(ServerPlayer player) { return Progress.known(player).contains("did carved-runes"); }
}
