package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Demand;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.fortress.Rank;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Needs;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The noble in a player's fortress: when they come, what they ask for, and who suffers for it. Their weeks are counted in
 * the days that a player spends there, so nobody comes home to a punishment for something they never heard of.
 */
final class Court {
	private static final String ASK = "court.ask", GIVE = "court.give", STAY = "court.stay", LEAVE = "court.leave", BACK = "court.back";
	/** They want no less than this many days for anything. */
	private static final int FAIR = 3;
	/** Days until another one tries their luck. */
	private static final int AFTER_ONE_LEFT = 14, AFTER_ONE_DIED = 5;
	private static final int MET = 3, LEFT = -5;
	private static final int THOUGHT_DAYS = 3;

	private final LivingWorld living;
	private final ServerLevel level;
	private final FortData data;
	private final BiConsumer<FortData.Fort, Forts.News> teller;

	Court(LivingWorld living, ServerLevel level, FortData data, BiConsumer<FortData.Fort, Forts.News> teller) {
		this.living = living;
		this.level = level;
		this.data = data;
		this.teller = teller;
	}

	private boolean isAllowed() { return level.getGameRules().get(HistoryRules.NOBLES); }

	private static long today(FortData.Fort fort) { return fort.clock / Forts.DAY; }

	static boolean isNoble(FortData.Fort fort, int figure) { return fort.noble != null && fort.noble.figure == figure; }

	/** Such as "Baron Urist Ironbeard". */
	String nameOf(FortData.Fort fort) {
		HistoricalFigure figure = living.story().world().figure(fort.noble.figure);
		return Names.title(titleOf(fort)) + " " + (figure == null ? "Nobody" : Names.title(figure.name()));
	}

	String titleOf(FortData.Fort fort) {
		HistoricalFigure figure = living.story().world().figure(fort.noble.figure);
		return fort.noble.rank.title(figure == null ? HistoricalFigure.MALE : figure.sex());
	}

	// --- Coming ------------------------------------------------------------------------------------------------------

	/** At the end of a day. True if someone is on their way, who needs one of the beds. */
	boolean invite(FortData.Fort fort, int people, int beds, int bedrooms) {
		if (fort.noble != null || !isAllowed() || Rank.of(people) == Rank.NONE || today(fort) < fort.nobleNotBefore || beds <= people || bedrooms == 0
			|| fort.hungryDays > 0 || living.raids().isUnderWay()) return false;
		fort.awaitsNoble = true;
		living.settle(fort.site, 1);
		return true;
	}

	/** History has written down who came. */
	void concluded(FortData.Fort fort, List<HistoricalEvent> events) {
		if (!fort.awaitsNoble) return;
		StoryLevel story = living.story();
		for (HistoricalEvent event : events) {
			if (History.id(event, History.SITE) != fort.site || !event.isType(Events.FIGURE) && !event.isType(Events.MOVED)) continue;
			HistoricalFigure figure = story.world().figure(History.id(event, "hfid"));
			if (figure == null || Needs.isChild(figure, story.year())) continue;
			fort.awaitsNoble = false;
			ennoble(fort, figure.id());
			return;
		}
	}

	/** Also for tests. */
	void ennoble(FortData.Fort fort, int figure) {
		fort.noble = new FortData.Noble(figure, Rank.BARON);
		FortData.Settler settler = fort.settlers.get(figure);
		if (settler != null) settler.job = Job.NONE;
		data.setDirty();
		tell(fort, nameOf(fort) + " has heard of " + placeOf(fort) + ", and is coming to live there. Traders will trust you with more deals, and come more often. But a " + titleOf(fort)
			+ " does no work, and wants things.", ChatFormatting.GOLD);
	}

	/** Call often. The dead and the departed hold no office. */
	void check(FortData.Fort fort) {
		if (fort.noble == null || fort.settlers.containsKey(fort.noble.figure)) return;
		fort.noble = null;
		fort.nobleNotBefore = today(fort) + AFTER_ONE_DIED;
		data.setDirty();
	}

	// --- Demands -----------------------------------------------------------------------------------------------------

	/** Null if they want nothing now. */
	Demand open(FortData.Fort fort) {
		HistoricalFigure figure = fort.noble == null ? null : living.story().world().figure(fort.noble.figure);
		return figure == null || fort.noble.wish.isEmpty() || !isAllowed() ? null : Demand.of(fort.noble.wish, figure.race());
	}

	/** At the end of a day, after everyone has eaten. */
	void endDay(FortData.Fort fort, int people, Storeroom stores) {
		FortData.Noble noble = fort.noble;
		HistoricalFigure figure = noble == null ? null : living.story().world().figure(noble.figure);
		if (figure == null || !isAllowed()) return;
		if (Rank.of(people).compareTo(noble.rank) > 0) {
			String before = nameOf(fort);
			noble.rank = Rank.of(people);
			tell(fort, before + " is " + titleOf(fort) + " of " + placeOf(fort) + " from now on.", ChatFormatting.GOLD);
		}
		Demand wish = open(fort);
		if (wish != null && stores.count(wish.item()) >= wish.count()) {
			stores.take(wish.item(), wish.count());
			tell(fort, nameOf(fort) + " has taken " + Purse.describe(wish) + " from the stores, and is content.", ChatFormatting.GOLD);
			met(fort, wish);
			stores.put(Coins.Coin.SILVER.item(), wish.reward());
		} else if (wish != null && today(fort) >= wish.until()) {
			unmet(fort, wish);
			if (fort.noble == null) return;
		}
		Demand next = noble.wish.isEmpty() ? Demand.on(noble.figure, figure.race(), today(fort)) : null;
		if (next != null && !next.key().equals(noble.last) && next.until() - today(fort) >= FAIR) {
			noble.wish = noble.last = next.key();
			tell(fort, nameOf(fort) + (next.luxury() ? " wants " : " orders ") + Purse.describe(next) + (next.luxury() ? "" : " for the place") + ", " + next.timeLeft(today(fort))
				+ ". Put them in a storeroom, or bring them yourself.", ChatFormatting.GOLD);
		}
		data.setDirty();
	}

	private void met(FortData.Fort fort, Demand wish) {
		fort.noble.wish = "";
		fort.noble.unmet = 0;
		data.setDirty();
		feel(fort.noble.figure, "Here they know what I need.", 10);
		if (fort.overseer != null && level.getPlayerByUUID(fort.overseer) instanceof ServerPlayer overseer) Standing.earn(overseer, civ(fort), MET);
	}

	private void unmet(FortData.Fort fort, Demand wish) {
		FortData.Noble noble = fort.noble;
		noble.wish = "";
		noble.unmet++;
		feel(noble.figure, "Nobody here cares for what I ask.", -12);
		StoryLevel story = living.story();
		List<Integer> subjects = fort.settlers.keySet().stream().filter(id -> id != noble.figure && !Companions.isCompanion(level, id))
			.filter(id -> story.world().figure(id) != null && !Needs.isChild(story.world().figure(id), story.year())).toList();
		String words = nameOf(fort) + " did not get " + Purse.describe(wish) + ".";
		if (!wish.luxury() && !subjects.isEmpty()) {
			int blamed = subjects.get(wish.blames(subjects.size()));
			FortData.Settler settler = fort.settlers.get(blamed);
			settler.restsUntil = fort.clock + Forts.DAY;
			settler.fails("Beaten for what nobody made");
			feel(blamed, "I was beaten because somebody wanted " + Purse.describe(wish) + ".", -20);
			words += " " + Names.title(story.history().figureName(blamed)) + " was beaten for it, and will not work today.";
		}
		tell(fort, words, ChatFormatting.RED);
		if (noble.unmet >= Rank.PATIENCE) dismiss(fort, nameOf(fort) + " will not stay where nobody listens, and leaves " + placeOf(fort) + ".");
	}

	private void dismiss(FortData.Fort fort, String words) {
		int figure = fort.noble.figure;
		tell(fort, words, ChatFormatting.RED);
		if (fort.overseer != null && level.getPlayerByUUID(fort.overseer) instanceof ServerPlayer overseer) Standing.change(overseer, civ(fort), LEFT);
		fort.noble = null;
		fort.nobleNotBefore = today(fort) + AFTER_ONE_LEFT;
		data.setDirty();
		living.leave(figure);
	}

	// --- Talk --------------------------------------------------------------------------------------------------------

	/** The fortress that this person rules together with the player. */
	private FortData.Fort seatOf(ServerPlayer player, int figure) {
		return data.all().stream().filter(f -> isNoble(f, figure) && player.getUUID().equals(f.overseer)).findFirst().orElse(null);
	}

	/** What the overseer can say to their noble. Nothing to anyone else. */
	List<TalkView.Reply> replies(ServerPlayer player, HistoricalFigure speaker) {
		FortData.Fort fort = seatOf(player, speaker.id());
		if (fort == null) return List.of();
		List<TalkView.Reply> replies = new ArrayList<>();
		Demand wish = open(fort);
		boolean has = wish != null && Purse.count(player, Purse.item(wish.item())) >= wish.count();
		replies.add(has ? new TalkView.Reply(GIVE, "I have brought " + Purse.describe(wish) + ".") : new TalkView.Reply(ASK, "Is there anything you need?"));
		replies.add(new TalkView.Reply(STAY, "About your stay here..."));
		return replies;
	}

	/** Null if this is about something else. The id comes from the client, so nothing about it is certain. */
	Answer answer(ServerPlayer player, HistoricalFigure speaker, String id) {
		FortData.Fort fort = id.startsWith("court.") ? seatOf(player, speaker.id()) : null;
		if (fort == null) return null;
		Demand wish = open(fort);
		if (id.equals(GIVE) && wish != null && Purse.take(player, Purse.item(wish.item()), wish.count())) {
			met(fort, wish);
			Money.give(player, Coins.silver(wish.reward()));
			return new Answer("You brought it yourself? How charming. This is for your trouble.", null);
		}
		if (id.equals(STAY)) {
			return new Answer("What about it? The air is stale, and the ale is thin, but I make do.", List.of(new TalkView.Reply(LEAVE, "This place no longer needs you. Leave."), new TalkView.Reply(BACK, "Nothing. Make yourself at home.")));
		}
		if (id.equals(LEAVE)) {
			dismiss(fort, nameOf(fort) + " leaves " + placeOf(fort) + ", and will tell everyone why.");
			return new Answer("You will regret this. My people will hear how I was treated.", List.of());
		}
		if (id.equals(BACK)) return new Answer("I intend to.", null);
		return new Answer(wish == null ? "Not at the moment. I will let you know."
			: (wish.luxury() ? "My rooms are a disgrace. I want " : "I have ordered ") + Purse.describe(wish) + ", " + wish.timeLeft(today(fort)) + ". Your settlers can put them in the stores.", null);
	}

	/** For the journal's page. */
	String note(FortData.Fort fort) {
		Demand wish = open(fort);
		return wish == null ? "Wants for nothing" : "Wants " + Purse.describe(wish) + " " + wish.timeLeft(today(fort));
	}

	private int civ(FortData.Fort fort) { return living.story().world().site(fort.site).civId(); }

	private String placeOf(FortData.Fort fort) { return Names.title(living.story().history().siteName(fort.site)); }

	private void feel(int figure, String words, int strength) { Society.feel(level, figure, "fort.court", words, strength, THOUGHT_DAYS); }

	private void tell(FortData.Fort fort, String line, ChatFormatting color) { teller.accept(fort, new Forts.News(line, color)); }
}
