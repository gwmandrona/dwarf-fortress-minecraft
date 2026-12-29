package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Carry a letter from one real person to another. Where the two know each other, what is in it changes something between them. */
final class Errands implements Work {
	static final String GIVE = "job.give";
	private static final String ID = "dfworlds_letter";
	private static final String TIE = "tie:", FROM = "from:", LATE = "late";
	/** How far letters go, and among how many of the nearest towns. */
	private static final int REACH = 2000, TOWNS = 5;
	/** For a letter in a hurry: this long to begin with, and for each block. */
	private static final int HURRY = 3600, HURRY_PER_BLOCK = 8;

	/** Living, grown-up people a letter from here can go to, in the nearest towns. */
	static List<Town> townsAround(Town town) {
		return town.story().places().stream().filter(p -> p.site().id() != town.id() && p.distance(town.place().centerX(), town.place().centerZ()) <= REACH)
			.flatMap(p -> Town.of(town.level(), town.story(), p.site().id()).stream()).filter(t -> !t.race().equals("GOBLIN") && !t.adults().isEmpty())
			.sorted(Comparator.comparingInt((Town t) -> t.place().distance(town.place().centerX(), town.place().centerZ())).thenComparingInt(Town::id)).limit(TOWNS).toList();
	}

	@Override
	public Assignment plan(Town town, HistoricalFigure boss, Assignment task, Random random) {
		Town goal = town;
		if (task.what().equals(Offers.FAR)) {
			List<Town> others = townsAround(town);
			if (others.isEmpty()) {
				return null;
			}
			goal = others.get(random.nextInt(others.size()));
		}
		List<HistoricalFigure> senders = town.adults(), receivers = goal.adults().stream().filter(p -> p.id() != boss.id()).toList();
		if (senders.size() < 2 || receivers.isEmpty()) {
			return null;
		}
		// Those who know each other write first.
		record Pair(int from, int to, Tie.Kind tie) {
		}
		List<Pair> pairs = new ArrayList<>();
		for (HistoricalFigure receiver : receivers) {
			for (Tie tie : Society.tiesOf(town.level(), receiver.id())) {
				if (senders.stream().anyMatch(s -> s.id() == tie.other()) && tie.other() != receiver.id()) {
					pairs.add(new Pair(tie.other(), receiver.id(), tie.kind()));
				}
			}
		}
		HistoricalFigure receiver = receivers.get(random.nextInt(receivers.size()));
		Pair pair = !pairs.isEmpty() && random.nextInt(3) > 0 ? pairs.get(random.nextInt(pairs.size()))
			: new Pair(senders.stream().filter(s -> s.id() != receiver.id()).skip(random.nextInt(senders.size() - 1)).findFirst().orElse(senders.getFirst()).id(), receiver.id(), null);
		String name = Names.title(town.story().history().figureName(pair.to)), sender = Names.title(town.story().history().figureName(pair.from));
		int blocks = goal.place().distance(town.place().centerX(), town.place().centerZ());
		String text = (task.what().equals(Offers.FAR) ? "From " + sender + " to " + name + " in " + goal.name() + ", " + Compass.describe(goal.place().centerX() - town.place().centerX(), goal.place().centerZ() - town.place().centerZ())
			: "From " + sender + " to " + name + ", here in town") + ". " + task.text().formatted(name) + (task.special() ? " And it cannot wait. If it is late, it is worth only half." : "");
		// The way is the same for everybody, so a better courier gets more for it, but not as much more as for the errand itself.
		int perHundred = (int) Math.round(Prices.JOB_LETTER_FAR_COPPER * Math.sqrt((double) task.pay() / Prices.JOB_LETTER_COPPER));
		return task.about(pair.to, goal.id(), sender, task.title().formatted(name), text).paying(Pay.errand(task.pay(), blocks, perHundred))
			.noted(pair.tie == null ? List.of(FROM + pair.from) : List.of(FROM + pair.from, TIE + pair.tie));
	}

	@Override
	public Assignment begin(ServerPlayer player, Town town, Assignment task) {
		boolean parcel = task.title().startsWith("A parcel");
		ItemStack letter = new ItemStack(parcel ? Items.RABBIT_HIDE : Items.PAPER);
		letter.set(DataComponents.CUSTOM_NAME, Component.literal((parcel ? "Parcel for " : "Letter to ") + nameOf(town, task.who())).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)));
		letter.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("From " + task.name()), Component.literal("Sealed. " + town.story().history().siteName(task.where())))));
		CustomData.update(DataComponents.CUSTOM_DATA, letter, tag -> tag.putString(ID, task.id()));
		Purse.give(player, letter.copyWithCount(1));
		if (!task.special()) {
			return task;
		}
		int blocks = town.story().place(task.where()).map(p -> p.distance(town.place().centerX(), town.place().centerZ())).orElse(0);
		return task.by(town.level().getDefaultClockTime() + HURRY + (long) blocks * HURRY_PER_BLOCK);
	}

	private static String nameOf(Town town, int figure) {
		return Names.title(town.story().history().figureName(figure));
	}

	private static boolean isIt(ItemStack stack, Assignment task) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getStringOr(ID, "").equals(task.id());
	}

	private static boolean carries(Shift shift) {
		return shift.player().getInventory().contains(stack -> isIt(stack, shift.task()));
	}

	private static void remove(Shift shift) {
		shift.player().getInventory().clearOrCountMatchingItems(stack -> isIt(stack, shift.task()), false, -1, shift.player().inventoryMenu.getCraftSlots());
	}

	@Override
	public Answer greet(Shift shift, HistoricalFigure speaker) {
		return speaker.id() == shift.task().who() && carries(shift) && !isReady(shift.task())
			? new Answer("What do you have there? Is that for me?", List.of(new TalkView.Reply(GIVE, "Something for you, from " + shift.task().name() + "."))) : null;
	}

	@Override
	public Answer answer(Shift shift, HistoricalFigure speaker, String id) {
		if (!id.equals(GIVE) || speaker.id() != shift.task().who() || !carries(shift)) {
			return null;
		}
		remove(shift);
		ServerLevel level = shift.level();
		boolean late = shift.task().due() > 0 && level.getDefaultClockTime() > shift.task().due();
		int from = Integer.parseInt(shift.task().note(FROM));
		String tie = shift.task().note(TIE), sender = shift.task().name();
		String words = read(tie == null ? null : Tie.Kind.valueOf(tie), sender, from + speaker.id());
		Society.changeBond(level, speaker.id(), from, 8);
		Society.feel(level, speaker.id(), "letter", "I had a letter from " + sender + ".", 12, 3);
		Shift done = shift.save((late ? shift.task().paying(shift.task().pay() / 2).with(LATE) : shift.task()).done(shift.task().count()));
		String paid = Jobs.finish(done, speaker);
		return new Answer(words + (late ? " It would have meant more to me yesterday." : "") + " " + paid, null);
	}

	private static String read(Tie.Kind tie, String sender, int taste) {
		if (tie == null) {
			return List.of("From " + sender + "? We met once, at a market. " + sender + " still remembers what I said about the cheese!", sender + " wants to buy my old wagon. I had forgotten that I have one.",
				sender + " asks what the weather is like here. All that way, for the weather!").get(Math.floorMod(taste, 3));
		}
		return switch (tie) {
			case GRUDGE -> "From " + sender + "? I should throw it in the fire. But, wait. This is an apology. After all these years.";
			case SPOUSE, LOVER -> "Give it here! I will not read it out to you. But look at me, I am smiling.";
			case PARENT, CHILD -> sender + " writes that everyone is well, and that I should eat more. Some things never change.";
			case SIBLING -> "Ha! " + sender + " still owes me a goat, and writes three pages so as not to mention it.";
			case FRIEND -> "Good old " + sender + ". There is a joke in here that I cannot explain to you.";
		};
	}

	/** It was paid for where it went. */
	@Override
	public boolean canHandIn(Shift shift) {
		return false;
	}

	@Override
	public String thanks(Shift shift) {
		return "";
	}

	@Override
	public String progress(Shift shift) {
		if (!carries(shift)) {
			return "it is not with you any more";
		}
		long left = shift.task().due() - shift.level().getDefaultClockTime();
		return "bring it to " + shift.nameOf(shift.task().who()) + " in " + Names.title(shift.story().history().siteName(shift.task().where()))
			+ (shift.task().due() == 0 ? "" : left <= 0 ? ". It is late already" : ". You have " + Math.max(1, left / 1200) + " minutes left");
	}

	@Override
	public List<BlockPos> goals(Shift shift) {
		StoryLevel.PlacedSite place = shift.story().place(shift.task().where()).orElse(null);
		if (place == null) {
			return List.of();
		}
		return shift.level().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == shift.task().who()).stream()
			.map(v -> v.blockPosition()).findFirst().map(List::of).orElseGet(() -> List.of(new BlockPos(place.centerX(), place.gateY(), place.centerZ())));
	}

	@Override
	public void end(Shift shift) {
		remove(shift);
	}
}
