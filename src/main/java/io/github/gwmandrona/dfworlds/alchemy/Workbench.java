package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.alchemy.AlchemyPayloads.Act;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The server's side of the alchemy screen. Everything that a client asks for is checked here. */
final class Workbench {
	private static final int DAY = 24_000, LEVELS_PER_TASTE = 5, MOST_LINES = 6;

	private Workbench() {}

	static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Act.TYPE, (act, context) -> act(context.player(), act));
	}

	static boolean isNear(ServerPlayer player, AlembicBlockEntity still) {
		return player.isAlive() && still.getLevel() == player.level() && !still.isRemoved() && player.distanceToSqr(Vec3.atCenterOf(still.getBlockPos())) <= AlembicBlockEntity.REACH * AlembicBlockEntity.REACH;
	}

	static void open(ServerPlayer player, AlembicBlockEntity still) {
		if (!ServerPlayNetworking.canSend(player, AlchemyPayloads.Still.TYPE)) return;
		still.watch(player);
		AlchemyPayloads.sendNotes(player);
		ServerPlayNetworking.send(player, view(player, still, true));
	}

	static void show(ServerPlayer player, AlembicBlockEntity still) {
		if (ServerPlayNetworking.canSend(player, AlchemyPayloads.Still.TYPE)) ServerPlayNetworking.send(player, view(player, still, false));
	}

	static AlchemyPayloads.Still view(ServerPlayer player, AlembicBlockEntity still, boolean opens) {
		Rules rules = Alchemy.rules(player.level());
		Notes notes = Notebook.of(player);
		List<Substance> parts = still.substances();
		Fire fire = still.fire() == null ? new Fire() : still.fire();
		Outcome outcome = parts.size() < Rules.LEAST ? null : rules.mix(parts);
		int right = outcome == null ? 42 : still.right(rules, outcome);
		boolean smokes = still.isLit() && fire.look(right, still.share()) != Fire.Look.COLD && outcome != null, knowsHeat = outcome != null && outcome.first() >= 0 && notes.knows(Notes.Kind.HEAT, outcome.first());
		String hunch = "";
		boolean sure = false;
		if (parts.size() >= Rules.LEAST) {
			Trial same = new Trial(parts.stream().map(Substance::item).toList(), Form.DRAUGHT, outcome, false);
			// Whatever somebody did once, they know the end of.
			Notes.Hunch expected = notes.trials().stream().anyMatch(same::isLike) ? new Notes.Hunch(outcome, true, List.of()) : notes.expect(rules, parts);
			sure = expected.sure();
			hunch = words(rules, notes, expected, still.base().isEmpty() ? null : Form.of(Alchemy.nameOf(still.base())));
			knowsHeat |= sure && expected.outcome() != null && outcome.first() >= 0 && notes.knows(Notes.Kind.HEAT, outcome.first());
		}
		// The band only shows once there is smoke to tell which it is, or when the player could tell beforehand.
		return new AlchemyPayloads.Still(still.getBlockPos(), still.base(), List.copyOf(still.parts()), still.made(), still.isLit(), (float) fire.fire(), (float) fire.heat(), fire.work() / (float) Fire.WORK,
			fire.look(right, still.share()), knowsHeat && (smokes || sure) ? right : -1, (float) Fire.width(still.isLit() ? still.share() : Alchemy.share(player)), smokes ? outcome.first() : -1, smokes ? outcome.second() : -1,
			still.word(), hunch, sure, opens);
	}

	/** What a player can expect, as far as they know. */
	private static String words(Rules rules, Notes notes, Notes.Hunch hunch, Form form) {
		if (!hunch.unknown().isEmpty()) return "You do not know what is in " + String.join(" and ", hunch.unknown().stream().limit(2).map(s -> Alchemy.stackOf(s.item()).getHoverName().getString()).toList()) + (hunch.unknown().size() > 2 ? " and more." : ".");
		Outcome outcome = hunch.outcome();
		if (outcome == null) return "Something about this is new to you.";
		if (outcome.kind() == Outcome.Kind.INERT) return "Too little of anything would be left.";
		String first = rules.essence(outcome.first()).name();
		if (outcome.kind() == Outcome.Kind.UNSETTLED) return "Careful: as much " + first + " as " + rules.essence(outcome.second()).name() + ".";
		String second = outcome.second() < 0 ? "" : rules.essence(outcome.second()).name();
		boolean knowsVirtue = notes.knows(Notes.Kind.VIRTUE, outcome.first()), knowsTemper = second.isEmpty() || notes.knows(Notes.Kind.TEMPER, outcome.second());
		if (knowsVirtue && knowsTemper && form != null) return rules.brew(outcome, form, Grade.PLAIN).title();
		return "Mostly " + first + (second.isEmpty() ? "" : ", then " + second) + ".";
	}

	static int tastesLeft(ServerPlayer player, Notes notes) {
		int most = 1 + PlayerSkills.of(player).level(Skill.ALCHEMIST) / LEVELS_PER_TASTE;
		return notes.day() == today(player) ? Math.max(0, most - notes.tasted()) : most;
	}

	private static long today(ServerPlayer player) { return player.level().getGameTime() / DAY; }

	private static void act(ServerPlayer player, Act act) {
		switch (act.deed()) {
			case NOTES -> AlchemyPayloads.showNotes(player);
			case TASTE -> taste(player, act.number());
			case GUESS -> {
				Notes notes = Notebook.of(player);
				notes.guess(act.item(), act.number());
				Notebook.keep(player, notes);
				AlchemyPayloads.sendNotes(player);
			}
			default -> {
				if (player.level().isLoaded(act.pos()) && player.level().getBlockEntity(act.pos()) instanceof AlembicBlockEntity still) {
					if (act.deed() == AlchemyPayloads.Deed.LEAVE) still.leave(player);
					else if (isNear(player, still) && !player.isSpectator()) work(player, still, act.deed(), act.number());
				}
			}
		}
	}

	static void work(ServerPlayer player, AlembicBlockEntity still, AlchemyPayloads.Deed deed, int number) {
		Inventory pack = player.getInventory();
		switch (deed) {
			case PUT -> {
				if (number < 0 || number >= Inventory.INVENTORY_SIZE) return;
				String problem = still.put(pack.getItem(number));
				if (problem != null) still.say(problem);
				else player.level().playSound(null, still.getBlockPos(), SoundEvents.BUNDLE_INSERT, SoundSource.BLOCKS, 0.8F, 1);
			}
			case TAKE_OUT -> give(player, still.takeOut(number));
			case COLLECT -> give(player, still.collect());
			case LIGHT -> still.light(player);
			case BELLOWS, DAMPER -> still.blow(deed == AlchemyPayloads.Deed.BELLOWS);
			case REPEAT -> {
				List<Trial> trials = Notebook.of(player).trials();
				if (number >= 0 && number < trials.size()) repeat(player, still, trials.get(number));
			}
			default -> { }
		}
	}

	static void give(ServerPlayer player, ItemStack stack) {
		if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
	}

	/** Puts in what a trial took, as far as the player has it. */
	private static void repeat(ServerPlayer player, AlembicBlockEntity still, Trial trial) {
		if (still.isLit()) return;
		for (int at = Rules.MOST; at >= 0; at--) give(player, still.takeOut(at));
		String missing = "";
		for (String part : trial.parts()) {
			if (!putNamed(player, still, List.of(part))) missing = Alchemy.stackOf(part).getHoverName().getString();
		}
		if (!putNamed(player, still, trial.form().bases())) missing = Alchemy.stackOf(trial.form().bases().getFirst()).getHoverName().getString();
		if (!missing.isEmpty()) still.say("You have no " + missing + ".");
	}

	private static boolean putNamed(ServerPlayer player, AlembicBlockEntity still, List<String> names) {
		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (!stack.isEmpty() && names.contains(Alchemy.nameOf(stack))) return still.put(stack) == null;
		}
		return false;
	}

	static void taste(ServerPlayer player, int slot) {
		ItemStack stack = slot < 0 || slot >= Inventory.INVENTORY_SIZE ? ItemStack.EMPTY : player.getInventory().getItem(slot);
		Substance substance = Alchemy.substanceOf(stack);
		Notes notes = Notebook.of(player);
		if (substance == null || player.isSpectator() || notes.knows(Notes.Fact.of(substance))) return;
		if (tastesLeft(player, notes) <= 0) {
			player.sendOverlayMessage(Component.literal("Your tongue is numb. Try again tomorrow."));
			return;
		}
		Rules rules = Alchemy.rules(player.level());
		int essence = rules.essence(substance);
		notes.taste(today(player));
		Notebook.keep(player, notes);
		stack.consume(1, player);
		player.level().playSound(null, player.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 0.7F, 1);
		// What it does to you tells what the essence is good for.
		List<Notes.Fact> facts = Alchemy.isRisky(player.level()) ? List.of(Notes.Fact.of(substance), Notes.Fact.of(Notes.Kind.VIRTUE, essence)) : List.of(Notes.Fact.of(substance));
		if (Alchemy.isRisky(player.level())) Brewing.harm(player.level(), null, player, AlembicBlockEntity.fumes(rules, essence));
		tellLearned(player, Notebook.teach(player, facts), "");
		AlchemyPayloads.sendNotes(player);
	}

	/** Puts what a player just learned in their chat. */
	static void tellLearned(ServerPlayer player, List<Notes.Fact> learned, String otherwise) {
		Rules rules = Alchemy.rules(player.level());
		List<Notes.Fact> all = learned.stream().filter(f -> f.kind() != Notes.Kind.HEAT).filter(f -> f.kind() != Notes.Kind.OPPOSITE || Integer.parseInt(f.of()) < rules.opposite(Integer.parseInt(f.of()))).toList();
		if (all.isEmpty()) {
			if (!otherwise.isEmpty()) player.sendOverlayMessage(Component.literal(otherwise));
			return;
		}
		player.sendSystemMessage(Component.literal("Written in your notes:").withStyle(ChatFormatting.GOLD));
		all.stream().limit(MOST_LINES).forEach(fact -> player.sendSystemMessage(Component.literal(" " + Notebook.tell(rules, fact)).withStyle(ChatFormatting.GRAY)));
		if (all.size() > MOST_LINES) player.sendSystemMessage(Component.literal(" And " + (all.size() - MOST_LINES) + " more.").withStyle(ChatFormatting.GRAY));
	}
}
