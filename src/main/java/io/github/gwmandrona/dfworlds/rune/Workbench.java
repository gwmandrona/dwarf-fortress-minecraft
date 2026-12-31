package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Where runes are carved: with a chisel in one hand, and the thing in the other or a runestone in front of the player. */
final class Workbench {
	private static final double REACH = 6;
	/** From these levels of the skill on, somebody can put three and four runes on one thing. */
	static final int THREE = 2, FOUR = 6;
	private static final int PRACTICE = 60, WEAR = 2;
	private static final float BURST = 5;
	/** Parts of its life that a thing loses when runes burst in it, and when somebody scrapes them off. */
	private static final double CRACK = 0.25, SCRAPE = 0.1;

	private Workbench() {}

	/** How many runes somebody can put on one thing. */
	static int room(ServerPlayer player) {
		int level = CreatureModule.isDfLevel(player.level()) ? PlayerSkills.of(player).level(Skill.ENGRAVER) : 0;
		return player.isCreative() || level >= FOUR ? Reading.MOST : level >= THREE ? 3 : Reading.LEAST;
	}

	private static InteractionHand chisel(ServerPlayer player) {
		return player.getMainHandItem().is(Runes.CHISEL) ? InteractionHand.MAIN_HAND : player.getOffhandItem().is(Runes.CHISEL) ? InteractionHand.OFF_HAND : null;
	}

	/** The thing beside the chisel, or nothing if no runes can be carved into it. */
	private static ItemStack thing(ServerPlayer player) {
		InteractionHand hand = chisel(player);
		ItemStack other = hand == null ? ItemStack.EMPTY : hand == InteractionHand.MAIN_HAND ? player.getOffhandItem() : player.getMainHandItem();
		return Runes.fits(other) ? other : ItemStack.EMPTY;
	}

	private static RunestoneBlockEntity stone(ServerPlayer player, BlockPos pos) {
		return pos != null && player.position().closerThan(Vec3.atCenterOf(pos), REACH) && player.level().getBlockEntity(pos) instanceof RunestoneBlockEntity stone && stone.clue() == null ? stone : null;
	}

	/** @param pos of a runestone, or null for what is in the player's other hand */
	static void open(ServerPlayer player, BlockPos pos) {
		RunePayloads.send(player);
		show(player, pos, "");
	}

	private static void show(ServerPlayer player, BlockPos pos, String word) {
		if (!RunePayloads.canShow(player)) {
			if (!word.isEmpty()) player.sendSystemMessage(Component.literal(word));
			return;
		}
		RunestoneBlockEntity stone = stone(player, pos);
		ItemStack thing = stone != null ? new ItemStack(Runes.STONE_ITEM) : thing(player).copy();
		Carving carving = stone != null ? stone.carving() : Carving.of(thing);
		ServerPlayNetworking.send(player, new RunePayloads.Show(RunePayloads.Page.CARVE, Optional.ofNullable(stone == null ? null : pos), thing, carving == null ? List.of() : carving.signs(), word));
	}

	/** Everything in this comes from the client, so nothing about it is certain. */
	static void act(ServerPlayer player, RunePayloads.Act act) {
		if (!player.isAlive() || player.isSpectator()) return;
		BlockPos pos = act.stone().orElse(null);
		List<Integer> numbers = act.numbers();
		switch (act.deed()) {
			case NOTES -> RunePayloads.show(player, RunePayloads.Page.RUNES);
			case CARVE -> {
				if (numbers.isEmpty() || numbers.getFirst() < 0 || numbers.getFirst() >= Inlay.values().length) return;
				String word = carve(player, pos, Inlay.values()[numbers.getFirst()], numbers.subList(1, numbers.size()));
				show(player, pos, word);
			}
			case SCRAPE -> show(player, pos, scrape(player, pos));
			case PENCIL -> {
				if (numbers.size() == 2) Runebook.change(player, cipher -> {
					cipher.pencil(numbers.getFirst(), numbers.getLast() < 0 || numbers.getLast() >= Sense.values().length ? null : Sense.values()[numbers.getLast()]);
					return null;
				});
			}
			case ALOUD -> {
				if (Runebook.of(player).clues().stream().anyMatch(clue -> clue.signs().equals(numbers))) {
					String word = switch (Runebook.aloud(player, numbers)) {
						case RIGHT -> "The runes answer you. Every one of them is right.";
						case WRONG -> "It stings. At least one of these words is wrong.";
						case UNFINISHED -> "Nothing happens. Your tongue is still numb.";
					};
					if (RunePayloads.canShow(player)) ServerPlayNetworking.send(player, new RunePayloads.Show(RunePayloads.Page.STONES, Optional.empty(), ItemStack.EMPTY, List.of(), word));
				}
			}
		}
	}

	private static Item item(Inlay inlay) { return BuiltInRegistries.ITEM.getValue(Identifier.parse(inlay.item())); }

	/** @return what happened, for the player to read */
	static String carve(ServerPlayer player, BlockPos pos, Inlay inlay, List<Integer> signs) {
		InteractionHand hand = chisel(player);
		RunestoneBlockEntity stone = stone(player, pos);
		ItemStack thing = pos == null ? thing(player) : ItemStack.EMPTY;
		if (hand == null) return "You need a rune chisel in your hand.";
		if (stone == null && thing.isEmpty()) return "There is nothing to carve into.";
		if ((stone != null ? stone.carving() : Carving.of(thing)) != null) return "There are runes on it already. Scrape them off first.";
		Cipher cipher = Runebook.of(player);
		if (signs.size() < Reading.LEAST || signs.size() > room(player) || !cipher.seen().containsAll(signs)) return "";
		Item filling = item(inlay);
		if (!player.isCreative()) {
			if (player.getInventory().countItem(filling) < signs.size()) return "You need " + signs.size() + " of " + new ItemStack(filling).getHoverName().getString() + ".";
			player.getInventory().clearOrCountMatchingItems(stack -> stack.is(filling), false, signs.size(), player.inventoryMenu.getCraftSlots());
		}
		ServerLevel level = player.level();
		Vec3 at = stone != null ? Vec3.atCenterOf(pos).add(0, 0.6, 0) : player.getEyePosition().add(player.getLookAngle().scale(0.6));
		player.getItemInHand(hand).hurtAndBreak(WEAR * signs.size(), player, hand);
		Reading reading = Reading.of(Runes.script(level), signs);
		if (reading.isSilent()) {
			level.playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.6F, 0.6F);
			return "The runes stay dark, and what you filled them with crumbles away. They need a power right beside a moment.";
		}
		if (reading.bursts()) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 40, 0.3, 0.3, 0.3, 0.3);
			level.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1, 0.7F);
			if (!thing.isEmpty()) crack(thing, CRACK);
			player.hurtServer(level, player.damageSources().magic(), Math.min(BURST, Math.max(0, player.getHealth() - 1)));
			Runebook.change(player, book -> book.watch("Runes that burst", signs));
			practice(player, PRACTICE);
			return "They burst! " + reading.quarrel().stream().map(p -> Runes.script(level).name(Runes.script(level).sign(p))).collect(Collectors.joining(" and ")) + " cannot stand side by side.";
		}
		double force = (CreatureModule.isDfLevel(level) ? 1 + PlayerSkills.of(player).bonus(Skill.ENGRAVER) : 1) * inlay.force();
		Carving carving = new Carving(signs, force, inlay.cost());
		if (stone != null) stone.carve(carving);
		else thing.set(Carving.TYPE, carving);
		level.sendParticles(ParticleTypes.ENCHANT, at.x, at.y, at.z, 30, 0.3, 0.3, 0.3, 0.5);
		level.playSound(null, player.blockPosition(), SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 1, 1.3F);
		level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, 0.7F);
		Progress.did(player, Milestone.CARVED_RUNES);
		practice(player, PRACTICE * signs.size());
		return "The runes begin to glow.";
	}

	private static void practice(ServerPlayer player, int amount) {
		if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.ENGRAVER, amount);
	}

	/** Never breaks it. */
	private static void crack(ItemStack thing, double share) { thing.setDamageValue((int) Math.min(thing.getMaxDamage() - 1, thing.getDamageValue() + thing.getMaxDamage() * share)); }

	static String scrape(ServerPlayer player, BlockPos pos) {
		RunestoneBlockEntity stone = stone(player, pos);
		ItemStack thing = pos == null ? thing(player) : ItemStack.EMPTY;
		if (chisel(player) == null || (stone != null ? stone.carving() : Carving.of(thing)) == null) return "";
		if (stone != null) stone.carve(null);
		else {
			thing.remove(Carving.TYPE);
			crack(thing, SCRAPE);
		}
		player.level().playSound(null, player.blockPosition(), SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1, 1);
		return "The runes are gone.";
	}
}
