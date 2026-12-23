package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Need;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.society.Tastes;
import io.github.gwmandrona.dfworlds.society.Thought;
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
	private static final Set<String> ANSWERED = Set.of(TIES, TASTE, GIFT);
	/** For the first talk of a day. */
	private static final int CHAT = 2;
	private static final int PROMISE = 30;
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

	/** An empty string unless they have reason to be warm or cold. */
	String greeting(HistoricalFigure speaker) {
		String name = player.getGameProfile().name();
		return switch (Society.regardOf(player, speaker.id()).rank()) {
			case CLOSE_FRIEND -> name + ", my friend! ";
			case FRIEND -> "Good to see you, " + name + ". ";
			case DISLIKED -> "Oh. You. ";
			default -> "";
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
		if (!thoughts.isEmpty()) return words + " " + thoughts.getFirst().words();
		return words + Society.needsOf(level, speaker.id()).stream().filter(n -> Society.needOf(level, speaker.id(), n) >= Need.PRESSING)
			.findFirst().map(n -> " " + n.complaint()).orElse("");
	}

	List<TalkView.Reply> replies(HistoricalFigure speaker, TalkView.Reply farewell) {
		if (isHated(speaker)) return amends(speaker, farewell);
		List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(TIES, "Who is close to you?"),
			new TalkView.Reply("wish", "What do you want most?"), new TalkView.Reply(TASTE, "What do you like?")));
		gift(speaker).ifPresent(replies::add);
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

	private static int worth(HistoricalFigure speaker, ItemStack held) {
		String item = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
		return Tastes.of(speaker).item().equals(item) ? Tastes.FAVORITE : Tastes.isPleasant(item) ? Tastes.PLEASANT : 0;
	}

	boolean answers(String id) { return ANSWERED.contains(id); }

	String answer(HistoricalFigure speaker, String id) {
		return switch (id) {
			case TIES -> ties(speaker);
			case TASTE -> {
				Society.setRegard(player, speaker.id(), Society.regardOf(player, speaker.id()).withTaste());
				yield "I never say no to " + Tastes.of(speaker).name() + ".";
			}
			default -> take(speaker);
		};
	}

	private String ties(HistoricalFigure speaker) {
		Society.setRegard(player, speaker.id(), Society.regardOf(player, speaker.id()).withTies());
		List<String> lines = Ties.describe(story.history(), Society.tiesOf(level, speaker.id()));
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
		held.shrink(1);
		regard = regard.change(worth, "You gave me a gift.").gifted(today);
		boolean favorite = worth == Tastes.FAVORITE;
		Society.setRegard(player, speaker.id(), favorite ? regard.withTaste() : regard);
		Society.feel(level, speaker.id(), "gift", player.getGameProfile().name() + " gave me a gift. That was kind.", favorite ? 14 : 6, 2);
		return favorite ? "For me? How did you know that I love " + Tastes.of(speaker).name() + "?" : "Thank you. That is kind of you: " + what + ".";
	}

	/** The one who asked is grateful, and so is whoever passes on the thanks. */
	void keptPromise(Quest quest, HistoricalFigure speaker) {
		Society.befriend(player, quest.giverId(), PROMISE, "You kept your promise to me.");
		Society.feel(level, quest.giverId(), "promise", player.getGameProfile().name() + " did what I asked. I can sleep again.", 30, 8);
		if (speaker.id() != quest.giverId()) Society.befriend(player, speaker.id(), PASSED_ON_THANKS, "You helped my town.");
	}
}
