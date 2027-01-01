package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.kitchen.Palate;
import io.github.gwmandrona.dfworlds.kitchen.Pour;
import io.github.gwmandrona.dfworlds.kitchen.Serving;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Greeting;
import io.github.gwmandrona.dfworlds.society.Nature;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tastes;
import io.github.gwmandrona.dfworlds.society.Thought;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.society.Ties;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** The part of a conversation that is about the speaker: how they are, who is close to them, and what they think of the player. */
final class PersonalTalk {
	static final String BACK = "back";
	private static final String TIES = "ties";
	private static final String TASTE = "taste";
	static final String GIFT = "gift";
	private static final String PEACE = "peace";
	private static final Set<String> ANSWERED = Set.of(TIES, TASTE, GIFT, PEACE);
	private static final int PEACEMAKER = 15;
	/** For the first talk of a day. */
	private static final int CHAT = 2;
	private static final int PROMISE = 30;
	private static final int HATED_DISH = -2;
	private static final int PASSED_ON_THANKS = 8;

	private final ServerLevel level;
	private final StoryLevel story;
	private final ServerPlayer player;

	PersonalTalk(ServerLevel level, StoryLevel story, ServerPlayer player) {
		this.level = level;
		this.story = story;
		this.player = player;
	}

	boolean isHated(HistoricalFigure speaker) {
		return Society.regardOf(player, speaker.id()).rank() == Regard.Rank.HATED;
	}

	/** From now on the two know each other. Coming back on another day makes a better impression than asking twice. */
	void meet(HistoricalFigure speaker) {
		Regard regard = Society.regardOf(player, speaker.id());
		long today = Society.day(level);
		if (regard.talkedOn() == today) return;
		Society.setRegard(player, speaker.id(), regard.change(CHAT, "").talked(today));
		Society.satisfy(level, speaker.id(), Need.COMPANY);
	}

	/** To someone they never met but were told about at home. An empty string if there is nothing to say. Ask before {@link #meet}. */
	String introduction(HistoricalFigure speaker) {
		Regard regard = Society.regardOf(player, speaker.id());
		return regard.talkedOn() >= 0 || regard.memories().isEmpty() || !regard.memories().getFirst().endsWith("me about you.") ? ""
			: "You must be " + Legends.nameOf(player) + ". " + regard.memories().getFirst() + " ";
	}

	/** The character they were born with. */
	static Nature natureOf(HistoricalFigure person) { return Nature.of(person.id(), person.race(), Goods.tradeOf(person)); }

	/** How somebody of their people and character speaks to whoever comes by. */
	String greeting(HistoricalFigure speaker) {
		String name = Legends.nameOf(player);
		return switch (Society.regardOf(player, speaker.id()).rank()) {
			case CLOSE_FRIEND -> name + ", my friend! ";
			case FRIEND -> "Good to see you, " + name + ". ";
			case DISLIKED -> "Oh. You. ";
			default -> story.history().homeOf(speaker).filter(home -> Property.livesIn(player, home.id())).isPresent() ? "Good day, neighbor. "
				: Greeting.line(natureOf(speaker).isGruff() ? Greeting.Manner.COOL : Greeting.Manner.POLITE, speaker.race(), natureOf(speaker), name, (int) Math.floorMod(level.getDefaultClockTime(), 24_000L), (int) Society.day(level) + speaker.id()) + " ";
		};
	}

	/** Something they cannot keep to themselves. On other days they make small talk. */
	Optional<String> onTheirMind(HistoricalFigure speaker) {
		return Society.thoughtsOf(level, speaker.id()).stream().findFirst()
			.filter(t -> Math.abs(t.strength()) >= Thought.TELLING && (Society.day(level) + speaker.id()) % 2 == 0).map(Thought::words);
	}

	String howAreYou(HistoricalFigure speaker) {
		String words = Society.moodOf(level, speaker.id()).words();
		List<Thought> thoughts = Society.thoughtsOf(level, speaker.id());
		if (!thoughts.isEmpty()) words += " " + thoughts.getFirst().words();
		else words += Society.needsOf(level, speaker.id()).stream().filter(n -> Society.needOf(level, speaker.id(), n) >= Need.PRESSING)
			.findFirst().map(n -> " " + n.complaint()).orElse("");
		return words + " " + natureOf(speaker).words();
	}

	List<TalkView.Reply> replies(HistoricalFigure speaker, TalkView.Reply farewell) {
		if (isHated(speaker)) return amends(speaker, farewell);
		List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(TIES, "Who is close to you?"),
			new TalkView.Reply("wish", "What do you want most?"), new TalkView.Reply(TASTE, "What do you like?")));
		StoryModule.livingOf(level).ifPresent(living -> {
			replies.addAll(living.nights().replies(player, speaker));
			replies.addAll(living.bygones().replies(player, speaker));
		});
		gift(speaker).ifPresent(replies::add);
		rivalOf(speaker).filter(r -> Society.regardOf(player, speaker.id()).toldTies()).ifPresent(r -> replies.add(
			new TalkView.Reply(PEACE, "Make peace with " + story.history().figureName(r) + ".")));
		replies.add(new TalkView.Reply(BACK, "Let us talk of something else."));
		replies.add(farewell);
		return replies;
	}

	/** Even someone who hates a player takes a gift, and thinks a little better of them. */
	List<TalkView.Reply> amends(HistoricalFigure speaker, TalkView.Reply farewell) {
		List<TalkView.Reply> replies = new ArrayList<>();
		gift(speaker).ifPresent(replies::add);
		replies.add(farewell);
		return replies;
	}

	boolean isPersonal(List<TalkView.Reply> replies) {
		return replies.stream().anyMatch(r -> r.id().equals(BACK) || r.id().equals(GIFT));
	}

	private Optional<TalkView.Reply> gift(HistoricalFigure speaker) {
		ItemStack held = player.getMainHandItem();
		return held.isEmpty() || worth(speaker, held) == 0 ? Optional.empty()
			: Optional.of(new TalkView.Reply(GIFT, "This is for you. (1 " + held.getHoverName().getString() + ")"));
	}

	/** What they think of a dish or a drink. Null for anything else. */
	private static Palate.Verdict verdict(HistoricalFigure speaker, ItemStack held) {
		Palate palate = Palate.of(speaker.id(), speaker.race());
		return Serving.in(held).map(s -> palate.of(s.dish().fares())).orElse(Pour.in(held).isPresent() ? Palate.Verdict.FINE : null);
	}

	private static int worth(HistoricalFigure speaker, ItemStack held) {
		Palate.Verdict verdict = verdict(speaker, held);
		if (verdict != null) return verdict == Palate.Verdict.LOVED ? Tastes.FAVORITE : verdict == Palate.Verdict.FINE ? Tastes.PLEASANT : HATED_DISH;
		String item = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
		return Tastes.of(speaker).item().equals(item) ? Tastes.FAVORITE : Tastes.isPleasant(item) ? Tastes.PLEASANT : 0;
	}

	boolean answers(String id) { return ANSWERED.contains(id); }

	String answer(HistoricalFigure speaker, String id) {
		return switch (id) {
			case TIES -> ties(speaker);
			case TASTE -> {
				Society.setRegard(player, speaker.id(), Society.regardOf(player, speaker.id()).withTaste());
				yield "I never say no to " + Tastes.of(speaker).name() + ". " + Palate.of(speaker.id(), speaker.race()).words();
			}
			case PEACE -> makePeace(speaker);
			default -> take(speaker);
		};
	}

	/** Someone they cannot stand who lives here too. */
	private Optional<Integer> rivalOf(HistoricalFigure speaker) {
		int home = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		return Society.tiesOf(level, speaker.id()).stream().filter(t -> t.kind() == Tie.Kind.GRUDGE).map(Tie::other)
			.filter(id -> story.residents().of(home).stream().anyMatch(f -> f.id() == id)).findFirst();
	}

	/** Both have to think well of the player, or neither listens. */
	private String makePeace(HistoricalFigure speaker) {
		int rival = rivalOf(speaker).orElse(-1);
		if (rival < 0) return "I have no quarrel with anyone here.";
		String name = story.history().figureName(rival);
		if (!isFriendly(speaker.id())) return "And who are you to tell me that? I hardly know you.";
		if (!isFriendly(rival)) return "I might, if it came from both sides. " + Names.sentences(name) + " will not listen to someone they hardly know.";
		Society.changeBond(level, speaker.id(), rival, 20 - Society.bond(level, speaker.id(), rival));
		reconcile(speaker.id(), rival);
		reconcile(rival, speaker.id());
		return "You are right. It has gone on for too long. I will talk to " + name + ". Thank you.";
	}

	private boolean isFriendly(int figure) {
		return Society.regardOf(player, figure).rank().compareTo(Regard.Rank.FRIENDLY) >= 0;
	}

	private void reconcile(int one, int other) {
		String name = story.history().figureName(other);
		Society.feel(level, one, "quarrel:" + other, Names.sentences(name + " and I made peace. A weight is off my shoulders."), 20, 8);
		Society.befriend(player, one, PEACEMAKER, "You ended my quarrel with " + name + ".");
	}

	private String ties(HistoricalFigure speaker) {
		Society.setRegard(player, speaker.id(), Society.regardOf(player, speaker.id()).withTies());
		List<String> lines = new ArrayList<>(Ties.describe(story.history(), Society.tiesOf(level, speaker.id())));
		String calling = Lineage.calling(story.history(), speaker);
		if (!calling.isEmpty()) lines.addFirst(calling);
		return lines.isEmpty() ? "Nobody in particular. I keep to myself." : String.join(" ", lines);
	}

	private String take(HistoricalFigure speaker) {
		ItemStack held = player.getMainHandItem();
		int worth = held.isEmpty() ? 0 : worth(speaker, held);
		if (worth == 0) return "What did you want to give me?";
		Regard regard = Society.regardOf(player, speaker.id());
		long today = Society.day(level);
		if (regard.giftOn() == today) return "You gave me something today already. Keep it.";
		String what = held.getHoverName().getString().toLowerCase(Locale.ROOT);
		Palate.Verdict verdict = verdict(speaker, held);
		if (verdict == Palate.Verdict.HATED) {
			held.shrink(1);
			Society.setRegard(player, speaker.id(), regard.change(HATED_DISH, "").gifted(today));
			return "Oh. You could not know, but I cannot stand " + Palate.of(speaker.id(), speaker.race()).hates().title() + ". The dog will be happy.";
		}
		held.shrink(1);
		regard = regard.change(worth, "You gave me a gift.").gifted(today);
		boolean favorite = worth == Tastes.FAVORITE;
		Society.setRegard(player, speaker.id(), favorite ? regard.withTaste() : regard);
		Society.feel(level, speaker.id(), "gift", Legends.nameOf(player) + " gave me a gift. That was kind.", favorite ? 14 : 6, 2);
		if (verdict == Palate.Verdict.LOVED) return "Is that for me? With " + Palate.of(speaker.id(), speaker.race()).loves().title() + "! I could eat this every day.";
		return favorite ? "For me? How did you know that I love " + Tastes.of(speaker).name() + "?" : "Thank you. That is kind of you: " + what + ".";
	}

	/** The one who asked is grateful, and so is whoever passes on the thanks. */
	void keptPromise(Quest quest, HistoricalFigure speaker) {
		Society.befriend(player, quest.giverId(), PROMISE, "You kept your promise to me.");
		Society.feel(level, quest.giverId(), "promise", Legends.nameOf(player) + " did what I asked. I can sleep again.", 30, 8);
		if (speaker.id() != quest.giverId()) Society.befriend(player, speaker.id(), PASSED_ON_THANKS, "You helped my town.");
	}
}
