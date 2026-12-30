package io.github.gwmandrona.dfworlds.smithing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Act;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Deed;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Known;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Pot;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;

/** The metals of each world, what every player found out about them, and the server's side of the crucible's screen. */
public final class Melting {
	static final TagKey<Block> HOT = TagKey.create(Registries.BLOCK, Metals.id("melts_metal"));
	private static final double REACH = 8;
	private static final int DISCOVERY = 200, FAILURE = 60;
	private static final Codec<Assay> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.listOf().optionalFieldOf("facts", List.of()).forGetter(Assay::facts),
		Codec.STRING.listOf().optionalFieldOf("made", List.of()).forGetter(Assay::made)
	).apply(i, Assay::new));
	private static final AttachmentType<Assay> NOTES = AttachmentRegistry.create(Metals.id("metal_notes"), builder -> builder.persistent(CODEC).copyOnDeath());
	private static String ringOf;
	private static Ring ring;

	private Melting() {
	}

	static void init() {
		CruciblePayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (act, context) -> act(context.player(), act));
	}

	/** The rules of this world's metals. They follow from its name, so they never change. */
	public static synchronized Ring ring(ServerLevel level) {
		String name = StoryModule.storyOf(level).or(() -> StoryModule.storyOf(level.getServer().overworld())).map(story -> story.world().name()).orElseGet(() -> "seed " + level.getServer().overworld().getSeed());
		if (!name.equals(ringOf)) {
			ring = new Ring(name);
			ringOf = name;
		}
		return ring;
	}

	static Addition additionOf(ItemStack stack) {
		for (Addition addition : Addition.values()) {
			if (Cast.of(stack) == null && stack.is(Cast.itemOf(addition.bar()))) {
				return addition;
			}
		}
		return null;
	}

	// --- What players know -------------------------------------------------------------------------------------------------

	/** A copy, so that changes only count once they are {@link #keep kept}. */
	public static Assay notes(ServerPlayer player) {
		return player.getAttachedOrElse(NOTES, new Assay()).copy();
	}

	public static void keep(ServerPlayer player, Assay notes) {
		player.setAttached(NOTES, notes);
		send(player, false);
	}

	/** For the next character. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(NOTES);
	}

	private static void send(ServerPlayer player, boolean opens) {
		if (ServerPlayNetworking.canSend(player, Known.TYPE)) {
			ServerPlayNetworking.send(player, Known.of(ring(player.level()), notes(player), opens));
		}
	}

	/** Writes down what came of it, and tells the player what follows from it. */
	static void learn(ServerPlayer player, Alloy alloy) {
		Assay notes = notes(player);
		boolean knewRing = notes.isRingKnown();
		boolean isNew = notes.observe(alloy);
		keep(player, notes);
		if (isNew) {
			player.sendSystemMessage(Component.literal("You found out how to make " + alloy.name().toLowerCase(Locale.ROOT) + ": " + words(alloy.traits()) + ".").withStyle(ChatFormatting.GOLD));
		}
		if (!alloy.isSpoiled()) {
			Progress.did(player, Milestone.MADE_ALLOY);
		}
		if (!knewRing && notes.isRingKnown()) {
			player.sendSystemMessage(Component.literal("Now you know how all the metals of this world stand to each other. Look at your notes.").withStyle(ChatFormatting.GOLD));
		}
		if (EverydaySkills.learns(player)) {
			PlayerSkills.practice(player, Skill.METALSMITH, isNew ? DISCOVERY : alloy.isSpoiled() ? FAILURE : 0);
		}
	}

	static String words(List<Grant> traits) {
		return traits.stream().map(grant -> Trait.of(grant.trait()).title(grant.level())).collect(Collectors.joining(" and "));
	}

	/** What a player can say about it before it is melted. */
	static String hunch(Ring ring, Assay notes, Metal metal, Addition first, Addition second) {
		if (metal == null || first == null) {
			return "";
		}
		if (!notes.knowsTrait(first) || second != null && !notes.knowsTrait(second)) {
			Addition unknown = notes.knowsTrait(first) ? second : first;
			return "You do not know what " + unknown.title() + " does to it.";
		}
		if (second != null && second != first && notes.distance(first, second) == 0) {
			return "You do not know how " + first.title() + " and " + second.title() + " get on.";
		}
		Alloy alloy = ring.melt(metal, first, second);
		return alloy.isSpoiled() ? "Careful: these two drive each other out." : alloy.name() + ": " + words(alloy.traits()) + ".";
	}

	// --- At the crucible -----------------------------------------------------------------------------------------------------

	static boolean isNear(ServerPlayer player, CrucibleBlockEntity pot) {
		return player.isAlive() && pot.getLevel() == player.level() && !pot.isRemoved() && player.distanceToSqr(Vec3.atCenterOf(pot.getBlockPos())) <= REACH * REACH;
	}

	static void open(ServerPlayer player, CrucibleBlockEntity pot) {
		if (ServerPlayNetworking.canSend(player, Pot.TYPE)) {
			pot.watch(player);
			send(player, false);
			show(player, pot, true);
		}
	}

	static void show(ServerPlayer player, CrucibleBlockEntity pot, boolean opens) {
		if (ServerPlayNetworking.canSend(player, Pot.TYPE)) {
			ServerPlayNetworking.send(player, view(player, pot, opens));
		}
	}

	static Pot view(ServerPlayer player, CrucibleBlockEntity pot, boolean opens) {
		Ring ring = ring(player.level());
		Assay notes = notes(player);
		Addition first = pot.addition(0), second = pot.addition(1);
		String hunch = hunch(ring, notes, pot.metal(), first, second);
		return new Pot(pot.getBlockPos(), List.of(pot.at(0).copy(), pot.at(1).copy(), pot.at(2).copy(), pot.at(3).copy()), pot.isMelting(), pot.progress(), pot.isHot(), pot.word(), hunch, hunch.startsWith("Careful"), opens);
	}

	private static void act(ServerPlayer player, Act act) {
		if (act.deed() == Deed.NOTES) {
			send(player, true);
		} else if (player.level().isLoaded(act.pos()) && player.level().getBlockEntity(act.pos()) instanceof CrucibleBlockEntity pot) {
			if (act.deed() == Deed.LEAVE) {
				pot.leave(player);
			} else if (isNear(player, pot) && !player.isSpectator()) {
				work(player, pot, act.deed(), act.number());
			}
		}
	}

	static void work(ServerPlayer player, CrucibleBlockEntity pot, Deed deed, int number) {
		switch (deed) {
			case PUT -> {
				if (number < 0 || number >= Inventory.INVENTORY_SIZE) {
					return;
				}
				String problem = pot.put(player.getInventory().getItem(number));
				if (problem != null) {
					pot.say(problem);
				} else {
					player.level().playSound(null, pot.getBlockPos(), SoundEvents.DECORATED_POT_INSERT, SoundSource.BLOCKS, 0.8F, 1);
				}
			}
			case TAKE_OUT -> {
				ItemStack out = pot.takeOut(number);
				if (!out.isEmpty()) {
					player.getInventory().placeItemBackInInventory(out, Prediction.SERVER_ONLY);
				}
			}
			case MELT -> pot.melt(player);
			default -> { }
		}
	}
}
