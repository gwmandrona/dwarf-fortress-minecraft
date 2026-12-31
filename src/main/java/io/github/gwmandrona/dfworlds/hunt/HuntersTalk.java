package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

import net.minecraft.server.level.ServerPlayer;

/** What the person in a town who sends out the hunters can tell. Prices are in silver. */
public final class HuntersTalk {
	private static final String BEASTS = "beasts", LESSON = "lesson", PREY = "prey";
	/** One lesson, and one about the very beast that the player follows. */
	public static final int PRICE = 4, WISHED = 6;
	private static final List<Fact> TAUGHT = List.of(Fact.OPENING, Fact.FRAILTY, Fact.BANE, Fact.HIDE, Fact.HABITS);

	private HuntersTalk() {}

	public static boolean isAbout(String what) { return what.equals(BEASTS) || what.equals(LESSON) || what.equals(PREY); }

	public static TalkView.Reply begin(String lead) { return new TalkView.Reply(lead + BEASTS, "Tell me about beasts."); }

	public static List<TalkView.Reply> replies(ServerPlayer player, String lead, String back) {
		List<TalkView.Reply> replies = new ArrayList<>();
		Species prey = prey(player);
		if (prey != null && next(HuntersBook.of(player), prey) != null) replies.add(new TalkView.Reply(lead + PREY, "I hunt " + (prey.clan() == Clan.LONE ? prey.title() : prey.many()) + ". (" + Coins.silverWords(WISHED) + ")"));
		if (!open(player).isEmpty()) replies.add(new TalkView.Reply(lead + LESSON, "Teach me something. (" + Coins.silverWords(PRICE) + ")"));
		replies.add(new TalkView.Reply(back, "Let us talk about work."));
		return replies;
	}

	public static String answer(ServerPlayer player, String what) {
		return switch (what) {
			case LESSON -> {
				List<Species> open = open(player);
				if (open.isEmpty()) yield "You know more about them than I do.";
				if (!Money.take(player, Coins.silver(PRICE))) yield "I paid for this with two fingers. You can pay with coins, once you have them.";
				yield tell(player, open.get(((RandomGenerator) new java.util.Random(player.getRandom().nextLong())).nextInt(open.size())));
			}
			case PREY -> {
				Species prey = prey(player);
				if (prey == null || next(HuntersBook.of(player), prey) == null) yield "You know more about it than I do.";
				if (!Money.take(player, Coins.silver(WISHED))) yield "That is worth something to you, is it not? Come back with the coins.";
				yield tell(player, prey);
			}
			default -> "They are not all the same, and none of them is without a weakness. What do you want to know?";
		};
	}

	private static Species prey(ServerPlayer player) {
		String id = HuntersBook.quarry(player);
		return id.isEmpty() ? null : HuntersBook.of(player).species(id);
	}

	/** First those that the player has met. */
	private static List<Species> open(ServerPlayer player) {
		Bestiary book = HuntersBook.of(player);
		List<Species> met = book.all().stream().filter(s -> next(book, s) != null).toList();
		return met.isEmpty() ? Species.ALL.stream().filter(s -> s.clan() != Clan.GAME && next(book, s) != null).toList() : met;
	}

	private static Fact next(Bestiary book, Species species) { return TAUGHT.stream().filter(f -> species.facts().contains(f) && !book.knows(species, f)).findFirst().orElse(null); }

	private static String tell(ServerPlayer player, Species species) {
		Fact fact = next(HuntersBook.of(player), species);
		HuntersBook.teach(player, species, fact);
		if (EverydaySkills.learns(player)) PlayerSkills.practice(player, Skill.HUNTER, 30);
		return Pages.news(Quarries.world(player.level()), species, fact);
	}
}
