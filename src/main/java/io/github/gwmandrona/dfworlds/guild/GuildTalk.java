package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What people of a guild say. Keepers and masters say the same. */
public final class GuildTalk {
	/** Starts the id of every reply about it. */
	public static final String REPLY = "guild.";
	private static final String MENU = REPLY + "menu", JOIN = REPLY + "join", ABOUT = REPLY + "about", WORK = REPLY + "work", TAKE = REPLY + "take:", GIVE = REPLY + "give", HAND = REPLY + "hand:", RISE = REPLY + "rise",
		COUNCIL = REPLY + "council", VOTE = REPLY + "vote:", DUES = REPLY + "dues", LEAD = REPLY + "lead", LEARNED = REPLY + "learned", SORRY = REPLY + "sorry", SELL = REPLY + "sell", COOL = REPLY + "cool", COOLED = REPLY + "cool:",
		LEAVE = REPLY + "leave", GONE = REPLY + "gone";
	/** Silver: to be forgiven, for the feast of a new head, and what a guild gives its head every season. */
	private static final int AMENDS = 20, FEAST = 50, SHARE = 8;
	/** Seasons for which a head can collect at once. */
	private static final int SAVED = 4;
	private static final TalkView.Reply BACK = new TalkView.Reply(MENU, "Something else.");

	private GuildTalk() {}

	private static TalkView.Reply say(String id, String words) { return new TalkView.Reply(id, words); }
	private static boolean leads(ServerPlayer player, Chapter chapter) { return !chapter.hero().isEmpty() && chapter.hero().equals(Legends.nameOf(player)); }

	/** A house of the enemy, while there is a feud. */
	private static boolean isFoe(ServerPlayer player, Chapter chapter) { return chapter.feud() && GuildData.of(player).rank(chapter.guild().rival()) != null && GuildData.of(player).rank(chapter.guild().id()) == null; }

	/** What somebody hears who comes in. */
	public static Answer open(ServerPlayer player, Chapter chapter, int site) {
		Guild guild = chapter.guild();
		GuildData.Member member = GuildData.of(player);
		String words;
		GuildData.Place place = member.place(guild.id()).orElse(null);
		if (!GuildModule.knows(player, chapter)) words = "This is a storehouse. Old barrels, older ropes. Nothing for you here.";
		else if (member.isBanned(guild.id())) words = "We know whose hands took our book. You have some nerve to come here.";
		else if (isFoe(player, chapter)) words = "You smell of " + GuildModule.nameOf(player.level(), guild.rival()) + ". As long as there is a feud, their people have no business here. Out.";
		else if (place == null) words = guild.temper().greeting() + " This is a house of " + guild.name() + ".";
		else if (!place.isMember()) words = "Back already? " + member.tasks().stream().filter(t -> t.guild() == guild.id()).findFirst().map(t -> GuildWork.words(player.level(), t)).orElse(guild.temper().saying());
		else if (leads(player, chapter)) words = "Master " + Legends.nameOf(player) + "! The council waits for your word.";
		else words = "Good to see you, " + place.rank().title() + ". " + (chapter.feud() ? "Keep your eyes open, we have a feud." : guild.temper().saying());
		return new Answer(words, usual(player, chapter, site));
	}

	/** What they can say. */
	public static List<TalkView.Reply> usual(ServerPlayer player, Chapter chapter, int site) {
		Guild guild = chapter.guild();
		GuildData.Member member = GuildData.of(player);
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!GuildModule.knows(player, chapter)) return replies;
		if (member.isBanned(guild.id())) return List.of(say(SORRY, "I want to make up for it. (" + Coins.silverWords(AMENDS) + ")"));
		if (isFoe(player, chapter)) return replies;
		GuildData.Place place = member.place(guild.id()).orElse(null);
		if (place == null) {
			replies.add(say(JOIN, "I want to join."));
			replies.add(say(ABOUT, "What is this guild?"));
			return replies;
		}
		if (handIn(member, chapter, site).stream().anyMatch(t -> GuildWork.isReady(player, t))) replies.add(say(GIVE, "I have what you asked for."));
		if (place.isMember()) {
			GuildRank next = place.rank().next();
			replies.add(say(WORK, "Is there any work?"));
			if (next != null && place.honor() >= next.honor(guild.temper())) replies.add(say(RISE, "I want to become a " + next.title() + "."));
			if (place.rank() == GuildRank.MASTER && chapter.hero().isEmpty()) replies.add(say(LEAD, "I want to lead this guild. (" + Coins.silverWords(FEAST) + ")"));
			if (leads(player, chapter)) replies.add(say(DUES, "What did the guild earn?"));
			if (place.rank().voice() > 0) replies.add(say(COUNCIL, "What does the council talk about?"));
			replies.add(say(LEARNED, "Remind me what I know."));
			if (guild.craft().isSecret()) {
				replies.add(say(SELL, "I have something to sell."));
				replies.add(say(COOL, "People talk about me."));
			}
		}
		replies.add(say(ABOUT, "What is this guild?"));
		replies.add(say(LEAVE, place.isMember() ? "I want to leave the guild." : "I changed my mind."));
		return replies;
	}

	/** Tasks that somebody can hand in at this house. */
	private static List<GuildTask> handIn(GuildData.Member member, Chapter chapter, int site) {
		return member.tasks().stream().filter(t -> t.guild() == chapter.guild().id() && (t.kind() != GuildTask.Kind.LETTER || t.target() == site)).toList();
	}

	/** Null if it makes no sense. The id comes from the client, so nothing about it is certain. */
	public static Answer answer(ServerPlayer player, Chapter chapter, int site, String id) {
		ServerLevel level = player.level();
		Guild guild = chapter.guild();
		GuildData.Member member = GuildData.of(player);
		GuildData.Place place = member.place(guild.id()).orElse(null);
		if (!GuildModule.knows(player, chapter) || isFoe(player, chapter)) return null;
		if (member.isBanned(guild.id())) {
			if (!id.equals(SORRY)) return null;
			if (!Money.take(player, Coins.silver(AMENDS))) return new Answer("Words cost nothing. Our secrets did.", null);
			GuildData.change(player, m -> {
				m.pardon(guild.id());
				return null;
			});
			return new Answer("Fine. That is settled. But I will count the books when you leave.", null);
		}
		if (id.equals(MENU)) return new Answer(guild.temper().saying(), null);
		if (id.equals(ABOUT)) return new Answer(about(level, chapter), null);
		if (id.equals(JOIN)) return place == null ? join(player, chapter, site) : null;
		if (place == null) return null;
		if (id.equals(LEAVE)) {
			return new Answer(leads(player, chapter) ? "You lead us, and want to go?" : place.isMember() ? "What you learned stays with you. But you would have to start again from below." : "Are you sure?",
				List.of(say(GONE, "Yes. Farewell."), say(MENU, "No, I stay.")));
		}
		if (id.equals(GONE)) {
			leave(player, chapter);
			return new Answer("Then go. The door stays open, but not wide.", null);
		}
		if (id.equals(GIVE)) {
			List<GuildTask> ready = handIn(member, chapter, site).stream().filter(t -> GuildWork.isReady(player, t)).toList();
			if (ready.size() == 1) return new Answer(GuildWork.finish(player, chapter, ready.getFirst()), null);
			return ready.isEmpty() ? null : new Answer("Which of it?", with(ready.stream().map(t -> say(HAND + t.id(), GuildWork.heading(level, t) + ".")).toList()));
		}
		if (id.startsWith(HAND)) {
			String words = handIn(member, chapter, site).stream().filter(t -> t.id().equals(id.substring(HAND.length()))).findFirst().map(t -> GuildWork.finish(player, chapter, t)).orElse(null);
			return words == null ? null : new Answer(words, null);
		}
		if (!place.isMember()) return null;
		if (id.equals(WORK)) return work(player, chapter, site);
		if (id.startsWith(TAKE)) {
			GuildTask task = GuildWork.offers(player, chapter, site).stream().filter(t -> t.id().equals(id.substring(TAKE.length()))).findFirst().orElse(null);
			if (task == null || isBusy(member)) return null;
			GuildData.change(player, m -> {
				m.take(task);
				return null;
			});
			return new Answer("Good. " + GuildWork.words(level, task) + (task.kind() == GuildTask.Kind.LEDGER || task.kind() == GuildTask.Kind.LOOT ? " And if somebody sees you, we never met." : ""), null);
		}
		if (id.equals(RISE)) return rise(player, chapter, site, place);
		if (id.equals(LEARNED)) {
			String known = member.secrets().stream().map(s -> s.title() + ": " + s.effect()).collect(Collectors.joining(" "));
			return new Answer(known.isEmpty() ? "Not much yet. We teach the first secret to our fellows." : known, null);
		}
		if (id.equals(COUNCIL) && place.rank().voice() > 0) return council(player, chapter);
		if (id.startsWith(VOTE)) return vote(player, chapter, place, id.substring(VOTE.length()));
		if (id.equals(LEAD) && place.rank() == GuildRank.MASTER && chapter.hero().isEmpty()) return lead(player, chapter);
		if (id.equals(DUES) && leads(player, chapter)) return dues(player, chapter);
		if (!guild.craft().isSecret()) return null;
		if (id.equals(SELL)) return new Answer(Thievery.fence(player, site), null);
		if (id.equals(COOL)) return heat(player);
		if (id.startsWith(COOLED)) return cool(player, id.substring(COOLED.length()));
		return null;
	}

	private static List<TalkView.Reply> with(List<TalkView.Reply> replies) {
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.add(BACK);
		return all;
	}

	private static boolean isBusy(GuildData.Member member) { return member.tasks().stream().filter(t -> !t.isTrial()).count() >= GuildWork.MOST; }

	private static String about(ServerLevel level, Chapter chapter) {
		Guild guild = chapter.guild();
		StringBuilder words = new StringBuilder("We are " + guild.name() + ", a guild of " + guild.craft().title() + ", and people call us " + guild.temper().title() + ". ");
		String founder = guild.founder() < 0 ? "" : StoryModule.storyOf(level).map(s -> Names.title(s.history().figureName(guild.founder()))).orElse("");
		words.append(founder.isEmpty() ? "It began" : founder + " began it").append(" in ").append(GuildModule.townName(level, guild.seat())).append(" in the year ").append(guild.founded()).append(". ");
		words.append(chapter.houses().size() == 1 ? "This is our only house. " : "We have " + chapter.houses().size() + " houses. ");
		if (guild.rival() != -1) words.append(chapter.feud() ? "We have a feud with " : "Do not speak to me of ").append(GuildModule.nameOf(level, guild.rival())).append(". ").append(Names.sentences(guild.quarrel())).append(guild.quarrel().endsWith(".") ? " " : ". ");
		words.append("Those who rise learn three secrets here. The first is ").append(within(guild.secrets().getFirst().title())).append(".");
		return words.toString();
	}

	private static String within(String title) { return Character.toLowerCase(title.charAt(0)) + title.substring(1); }

	private static Answer join(ServerPlayer player, Chapter chapter, int site) {
		Guild guild = chapter.guild();
		GuildData.Member member = GuildData.of(player);
		for (GuildData.Place other : member.places()) {
			Chapter theirs = GuildModule.chapter(player.level(), other.guild());
			if (theirs == null || theirs.guild().craft() != guild.craft() || !theirs.stands()) continue;
			return new Answer("You belong to " + theirs.guild().name() + ". Nobody serves two guilds of the same craft. Leave them first.", null);
		}
		if (StoryModule.storyOf(player.level()).flatMap(s -> s.history().site(site)).filter(s -> Standing.isEnemy(player, Standing.peopleOf(player.level(), s.ownerId() >= 0 ? s.ownerId() : s.civId()))).isPresent() && !guild.craft().isSecret()) {
			return new Answer("With what you did to this town? No.", null);
		}
		GuildTask trial = GuildWork.trial(player, guild, site, GuildRank.PRENTICE);
		GuildData.change(player, m -> {
			// One of theirs that is gone makes no difference.
			m.places().stream().filter(p -> GuildModule.chapter(player.level(), p.guild()) == null || GuildModule.chapter(player.level(), p.guild()).guild().craft() == guild.craft()).forEach(p -> m.leave(p.guild()));
			m.put(new GuildData.Place(guild.id(), null, 0));
			m.take(trial);
			return null;
		});
		String rival = guild.rival() != -1 && member.rank(guild.rival()) != null ? "One of " + GuildModule.nameOf(player.level(), guild.rival()) + "? We will keep an eye on you. " : "";
		return new Answer(rival + "Show us first that you can do anything at all. " + GuildWork.words(player.level(), trial), null);
	}

	static void leave(ServerPlayer player, Chapter chapter) {
		if (leads(player, chapter)) StoryModule.order(player, GuildOrder.of(GuildOrder.Kind.RESIGN, chapter.guild().id())).forEach(line -> GuildModule.tell(player, line));
		GuildData.change(player, m -> {
			m.leave(chapter.guild().id());
			return null;
		});
	}

	private static Answer work(ServerPlayer player, Chapter chapter, int site) {
		if (isBusy(GuildData.of(player))) return new Answer("You have enough to do. Finish that first.", null);
		List<GuildTask> offers = GuildWork.offers(player, chapter, site);
		if (offers.isEmpty()) return new Answer("Nothing more at the moment. There is something new every " + GuildBoard.DAYS + " days, and our other houses have work too.", null);
		return new Answer(offers.stream().map(t -> GuildWork.words(player.level(), t)).collect(Collectors.joining(" ")),
			with(offers.stream().map(t -> say(TAKE + t.id(), GuildWork.heading(player.level(), t) + ". (" + Coins.silverWords(t.pay()) + ")")).toList()));
	}

	private static Answer rise(ServerPlayer player, Chapter chapter, int site, GuildData.Place place) {
		GuildRank next = place.rank().next();
		if (next == null || place.honor() < next.honor(chapter.guild().temper())) return null;
		GuildTask had = GuildData.of(player).tasks().stream().filter(t -> t.isTrial() && t.guild() == chapter.guild().id()).findFirst().orElse(null);
		GuildTask trial = had == null ? GuildWork.trial(player, chapter.guild(), site, next) : had;
		if (had == null) {
			GuildData.change(player, m -> {
				m.take(trial);
				return null;
			});
		}
		return new Answer("You have done enough for us. Now show what you can do. " + GuildWork.words(player.level(), trial), null);
	}

	// --- The council ---------------------------------------------------------------------------------------------------------

	private static String words(ServerLevel level, Motion motion) {
		return motion.words(motion.kind() == Motion.Kind.FEUD || motion.kind() == Motion.Kind.PEACE ? GuildModule.nameOf(level, motion.target()) : GuildModule.townName(level, motion.target()));
	}

	private static Answer council(ServerPlayer player, Chapter chapter) {
		if (chapter.motions().isEmpty()) return new Answer("About nothing but the weather.", null);
		String all = chapter.motions().stream().map(m -> words(player.level(), m)).map(GuildTalk::within).collect(Collectors.joining(", or "));
		if (GuildData.of(player).hasVoted(chapter.guild().id(), StoryModule.seasonsOf(player.level()))) return new Answer("Whether to " + all + ". You have spoken already. We decide when the season ends.", null);
		return new Answer((leads(player, chapter) ? "We could " : "Some want to ") + all + ". What do you say?",
			with(chapter.motions().stream().map(m -> say(VOTE + m.kind() + ":" + m.target(), words(player.level(), m) + ".")).toList()));
	}

	private static Answer vote(ServerPlayer player, Chapter chapter, GuildData.Place place, String which) {
		int season = StoryModule.seasonsOf(player.level()), id = chapter.guild().id();
		Motion motion = chapter.motions().stream().filter(m -> which.equals(m.kind() + ":" + m.target())).findFirst().orElse(null);
		if (motion == null || place.rank().voice() == 0 || GuildData.of(player).hasVoted(id, season)) return null;
		StoryModule.order(player, GuildOrder.vote(id, motion, place.rank().voice()));
		GuildData.change(player, m -> {
			m.voted(id, season);
			return null;
		});
		Progress.did(player, Milestone.VOTED_IN_GUILD);
		return new Answer(leads(player, chapter) ? "As you wish. It will be done when the season ends." : "Written down" + (place.rank().voice() > 1 ? ", and it counts for " + (place.rank().voice() == 3 ? "three" : "six") : "") + ". We decide when the season ends.", null);
	}

	private static Answer lead(ServerPlayer player, Chapter chapter) {
		if (!Money.take(player, Coins.silver(FEAST))) return new Answer("Whoever wants to lead us has to give a feast for all of us first. That is the custom.", null);
		StoryModule.order(player, GuildOrder.of(GuildOrder.Kind.LEAD, chapter.guild().id())).forEach(line -> GuildModule.tell(player, line));
		GuildData.change(player, m -> {
			m.setDues(chapter.guild().id(), StoryModule.seasonsOf(player.level()));
			return null;
		});
		Progress.did(player, Milestone.LEADS_GUILD);
		return new Answer("Then it is done. " + chapter.guild().title() + " is yours to lead. From now on, what you say in the council is what happens.", null);
	}

	private static Answer dues(ServerPlayer player, Chapter chapter) {
		int now = StoryModule.seasonsOf(player.level()), id = chapter.guild().id();
		int seasons = Math.min(SAVED, now - GuildData.of(player).dues(id, now));
		GuildData.change(player, m -> {
			m.setDues(id, now);
			return null;
		});
		if (seasons <= 0) return new Answer("Nothing yet. We count when a season ends.", null);
		// A feud is bad for business.
		int silver = Math.max(1, seasons * SHARE / (chapter.feud() ? 2 : 1));
		Money.give(player, Coins.silver(silver));
		return new Answer("This is your share: " + Coins.silverWords(silver) + "." + (chapter.feud() ? " It would be twice as much without the feud." : ""), null);
	}

	// --- Thieves -------------------------------------------------------------------------------------------------------------

	private static Answer heat(ServerPlayer player) {
		long day = GuildData.today(player.level());
		List<Integer> towns = GuildData.of(player).towns(day);
		if (towns.isEmpty()) return new Answer("They do not. Nobody has anything to say about you. Keep it that way.", null);
		return new Answer("We know people who can turn talk to other things. For a price.", with(towns.stream().limit(6).map(t -> say(COOLED + t,
			"Make " + GuildModule.townName(player.level(), t) + " forget me. (" + Coins.silverWords(Heat.price(GuildData.of(player).heat(t, day))) + ")")).toList()));
	}

	private static Answer cool(ServerPlayer player, String which) {
		long day = GuildData.today(player.level());
		Integer site = GuildData.of(player).towns(day).stream().filter(t -> which.equals(String.valueOf(t))).findFirst().orElse(null);
		if (site == null) return null;
		if (!Money.take(player, Coins.silver(Heat.price(GuildData.of(player).heat(site, day))))) return new Answer("Silence costs more than that.", null);
		GuildData.change(player, m -> {
			m.setHeat(site, day, 0);
			return null;
		});
		return new Answer("Tomorrow they will talk about somebody else.", null);
	}
}
