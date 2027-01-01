package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.blight.Neighbors;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.embark.FirstSteps;
import io.github.gwmandrona.dfworlds.fighting.Masters;
import io.github.gwmandrona.dfworlds.guild.Chapter;
import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.guild.GuildTalk;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.injury.Treatment;
import io.github.gwmandrona.dfworlds.injury.Wounds;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.living.News;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.github.gwmandrona.dfworlds.underworld.UnderworldModule;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityTypeTest;

/** What a named person says to a player: thanks for a promise kept, a plea for help, or a story. */
final class Conversation {
	private static final int QUEST_STANDING = 10;
	/** Letters that fit under a name on the conversation screen. */
	private static final int WIDEST_ROLE = 46;
	private static final String ACCEPT = "accept:";
	private static final String STORY = "story";
	private static final String TRADE = "trade";
	private static final String NEWS = "news";
	/** Leads to everything about the speaker, so the usual replies stay few. */
	private static final String ABOUT = "about";
	private static final String WISH = "wish";
	private static final String RUMOR = "rumor";
	private static final String CURSED = "cursed";
	private static final TalkView.Reply FAREWELL = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");
	/** About an army that marches on their town. */
	private static final String WARN = "army.warn";
	/** For companions, and those who might become one. */
	private static final String JOIN = "join";
	private static final String WAIT = "wait";
	private static final String FOLLOW = "follow";
	private static final String STATUS = "status";
	private static final String PART = "part";
	/** For those with wounds, in worlds that have them. */
	private static final String DRESS = "dress";
	private static final String HEAL = "heal";
	private static final String WHO_HEALS = "who_heals";
	private static final String FAITH = "faith";
	/** To someone the player was before. */
	private static final String OLD_THINGS = "old_things";

	private final ServerLevel level;
	private final StoryLevel story;
	private final ServerPlayer player;
	private final StoryData data;
	private final StoryData.Journal journal;
	/** The speaker's body, or null to talk through the chat. */
	private final Entity body;
	private final PersonalTalk personal;

	Conversation(ServerLevel level, StoryLevel story, ServerPlayer player) {
		this(level, story, player, null);
	}

	/** Uses the conversation screen if the player's client has it, and the chat if not. */
	Conversation(ServerLevel level, StoryLevel story, ServerPlayer player, Entity body) {
		this.body = body != null && ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE) ? body : null;
		this.level = level;
		this.story = story;
		this.player = player;
		if (body instanceof LivingEntity living) Listening.begin(player, living, this.body != null);
		data = StoryData.of(level);
		journal = data.journal(player.getUUID());
		personal = new PersonalTalk(level, story, player);
	}

	void talk(HistoricalFigure speaker) {
		FirstSteps.talked(player);
		int home = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		if (Standing.isEnemy(player, civilizationOf(home))) {
			say(speaker, Society.accusation(player, speaker).orElse("I have nothing to say to an enemy of my people."), withFarewell(CivicModule.replies(player, story, speaker, home)));
			return;
		}
		Moods moods = StoryModule.livingOf(level).map(LivingWorld::moods).orElse(null);
		if (moods != null) {
			Moods.Answer strange = moods.talk(player, speaker).orElse(null);
			if (strange != null) {
				if (!personal.isHated(speaker)) personal.meet(speaker);
				speakStrangely(speaker, strange);
				return;
			}
			String gift = moods.claim(player, speaker, home).orElse(null);
			if (gift != null) {
				if (!personal.isHated(speaker)) personal.meet(speaker);
				say(speaker, gift);
				return;
			}
		}
		Answer work = Jobs.greet(player, speaker);
		if (work != null) {
			if (!personal.isHated(speaker)) personal.meet(speaker);
			say(speaker, work.words(), withFarewell(work.replies()));
			return;
		}
		String made = personal.isHated(speaker) ? null : Smiths.claim(player, story, speaker, home).orElse(null);
		if (made != null) {
			personal.meet(speaker);
			say(speaker, made);
			return;
		}
		String thanks = personal.isHated(speaker) ? null : scarcity().flatMap(s -> s.claim(player, speaker, home))
			.or(() -> StoryModule.livingOf(level).flatMap(l -> l.nights().claim(player, speaker, home).or(() -> l.bygones().claim(player, speaker, home)))).orElse(null);
		if (thanks != null) {
			personal.meet(speaker);
			say(speaker, thanks);
			return;
		}
		if (personal.isHated(speaker)) {
			say(speaker, Society.accusation(player, speaker).orElse("I remember what you did.") + " Leave me alone.", personal.amends(speaker, FAREWELL));
			return;
		}
		String introduction = personal.introduction(speaker);
		personal.meet(speaker);
		String owed = Bounty.owedIn(journal, home);
		if (owed != null) {
			offerChoice(speaker, "We still owe you something.", owed);
			return;
		}
		for (String key : List.copyOf(journal.accepted())) {
			Quest quest = story.quest(key).orElse(null);
			// Anyone from the same town can pass on the thanks, in case the one who asked has died.
			if (quest != null && quest.giverSiteId() == home && tryFinish(quest, speaker)) return;
		}
		if (body instanceof Villager villager && Companions.isCompanionOf(villager, player)) {
			say(speaker, Companions.isWaiting(villager) ? "I am still here. Shall we go?" : "What is it?", companionReplies(villager));
			return;
		}
		String plea = StoryModule.livingOf(level).flatMap(l -> l.nights().plea(player, speaker)).orElse(null);
		if (plea != null) {
			say(speaker, plea, personal.replies(speaker, FAREWELL));
			return;
		}
		Optional<Quest> offer = story.questMaker().open(data.deeds()).stream()
			.filter(q -> q.giverId() == speaker.id() && q.targetSiteId() >= 0).findFirst();
		if (offer.isEmpty()) {
			List<TalkView.Reply> replies = usualReplies();
			if (body instanceof Villager villager && !villager.isBaby() && !Companions.isTravelling(villager)) {
				replies.add(replies.size() - 1, new TalkView.Reply(JOIN, "Come with me."));
			}
			say(speaker, (introduction.isEmpty() ? personal.greeting(speaker) : introduction) + personal.onTheirMind(speaker).orElseGet(() -> smallTalk(speaker, home)), replies);
		} else if (journal.accepted().contains(offer.get().key())) {
			say(speaker, "Is it done? " + direction(offer.get()));
		} else {
			List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(ACCEPT + offer.get().key(), "I promise to help.")));
			replies.addAll(usualReplies());
			say(speaker, offer.get().plea() + " " + Bounty.promise(offer.get()), replies);
			if (body == null) player.sendSystemMessage(Component.literal("[Promise to help]").withStyle(style -> style.withColor(ChatFormatting.GREEN)
				.withClickEvent(new ClickEvent.RunCommand("/df accept " + offer.get().key()))));
		}
	}

	/** The player picked one of the replies they were shown. The id comes from the client, so nothing about it is certain. */
	void reply(HistoricalFigure speaker, String id) {
		int home = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		boolean enemy = Standing.isEnemy(player, civilizationOf(home));
		if (!enemy) {
			Moods moods = StoryModule.livingOf(level).map(LivingWorld::moods).orElse(null);
			if (moods != null && moods.talk(player, speaker).isPresent()) {
				moods.give(player, speaker, id);
				speakStrangely(speaker, moods.talk(player, speaker).orElseThrow());
				return;
			}
			if (personal.isHated(speaker) && !id.equals(PersonalTalk.GIFT) && !id.startsWith("job.")) return;
		}
		Answer civic = court().map(c -> c.answer(player, speaker, id)).orElseGet(() -> CivicModule.answer(player, story, speaker, home, id));
		if (civic != null) {
			say(speaker, civic.words(), civic.replies() == null ? usualReplies() : withFarewell(civic.replies()));
			return;
		}
		if (enemy) return;
		Answer work = Jobs.answer(player, story, speaker, home, id);
		if (work != null) {
			say(speaker, work.words(), work.replies() == null ? personal.isHated(speaker) ? List.of(FAREWELL) : usualReplies() : withFarewell(work.replies()));
			return;
		}
		if (Bounty.isPick(id)) {
			String taken = Bounty.pick(player, journal, home, id);
			data.setDirty();
			if (taken != null) say(speaker, "A good choice. May it serve you well.");
			return;
		}
		if (id.startsWith(Vampires.REPLY)) {
			accuse(speaker, StoryModule.livingOf(level).flatMap(l -> l.vampires().answer(player, speaker, id)).orElse(null));
			return;
		}
		if (id.startsWith(Plots.REPLY)) {
			accuse(speaker, StoryModule.livingOf(level).flatMap(l -> l.intrigues().answer(player, speaker, id)).orElse(null));
			return;
		}
		Answer order = Smiths.answer(player, story, speaker, home, id);
		if (order != null) {
			say(speaker, order.words(), order.replies() == null ? usualReplies() : withFarewell(order.replies()));
			return;
		}
		Answer style = Masters.answer(player, story, speaker, home, id);
		if (style != null) {
			say(speaker, style.words(), style.replies() == null ? usualReplies() : withFarewell(style.replies()));
			return;
		}
		Chapter guild = id.startsWith(GuildTalk.REPLY) ? GuildModule.ledBy(player, speaker.id()) : null;
		if (guild != null) {
			// Masters have a house at home, or else they speak for the first one.
			int house = guild.houses().contains(home) ? home : guild.houses().getFirst();
			Answer told = id.equals(GUILD) ? GuildTalk.open(player, guild, house) : GuildTalk.answer(player, guild, house, id);
			if (told != null) {
				Chapter now = GuildModule.ledBy(player, speaker.id());
				say(speaker, told.words(), now == null ? usualReplies() : withFarewell(told.replies() == null ? GuildTalk.usual(player, now, house) : told.replies()));
				return;
			}
		}
		Answer feast = StoryModule.livingOf(level).map(l -> l.festivities().answer(player, speaker, home, id)).orElse(null);
		if (feast != null) {
			say(speaker, feast.words(), feast.replies() == null ? usualReplies() : withFarewell(feast.replies()));
			return;
		}
		Answer want = id.equals(Scarcity.PLACE) ? null : scarcity().map(s -> s.answer(player, speaker, home, id)).orElse(null);
		if (want != null) {
			say(speaker, want.words(), want.replies() == null ? usualReplies() : withFarewell(want.replies()));
			return;
		}
		if (id.startsWith(Reigns.REPLY)) {
			Answer power = StoryModule.livingOf(level).map(l -> l.reigns().answer(player, speaker, home, id)).orElse(null);
			if (power != null) say(speaker, power.words(), power.replies() == null ? usualReplies() : withFarewell(power.replies()));
			return;
		}
		if (id.startsWith(ThreatTalk.REPLY)) {
			Answer said = threat() == null ? null : ThreatTalk.answer(threat(), player, speaker, home, id);
			if (said != null) say(speaker, said.words(), said.replies() == null ? usualReplies() : withFarewell(said.replies()));
			return;
		}
		if (id.startsWith(Creeds.REPLY) || id.equals(FAITH)) {
			Answer creed = StoryModule.livingOf(level).map(l -> id.equals(FAITH) ? l.creeds().faith(player, speaker, home) : l.creeds().answer(player, speaker, home, id)).orElse(null);
			if (creed != null) say(speaker, creed.words(), creed.replies() == null ? usualReplies() : withFarewell(creed.replies()));
			return;
		}
		String memory = StoryModule.livingOf(level).map(l -> Optional.ofNullable(l.nights().answer(player, speaker, id)).orElseGet(() -> l.bygones().answer(player, speaker, id))).orElse(null);
		if (memory != null) {
			say(speaker, memory, personal.replies(speaker, FAREWELL));
			return;
		}
		if (id.startsWith(ACCEPT)) {
			String key = id.substring(ACCEPT.length());
			Quest quest = story.questMaker().open(data.deeds()).stream()
				.filter(q -> q.key().equals(key) && q.giverId() == speaker.id() && q.targetSiteId() >= 0).findFirst().orElse(null);
			if (quest == null) {
				say(speaker, "That is no longer needed.");
			} else {
				if (journal.accepted().add(key)) data.setDirty();
				say(speaker, "Then I will wait for you. " + direction(quest));
			}
		} else if (id.equals(STORY) || id.equals(Scarcity.PLACE) || Festivities.isPlace(id)) {
			say(speaker, tellMore(home));
		} else if (id.equals(NEWS)) {
			say(speaker, news(home));
		} else if (id.equals(WARN)) {
			say(speaker, StoryModule.livingOf(level).map(l -> l.armies().warn(player, home)).orElse("We know, and we are ready."));
		} else if (id.equals(CURSED)) {
			say(speaker, here().map(town -> Neighbors.tell(level, town)).orElse("I do not know this land."));
		} else if (id.equals(RUMOR)) {
			say(speaker, rumor(home));
		} else if (id.equals(ABOUT)) {
			say(speaker, personal.howAreYou(speaker), personal.replies(speaker, FAREWELL));
		} else if (id.equals(WISH)) {
			say(speaker, StoryModule.livingOf(level).map(l -> l.ambitionOf(speaker).say(story.history())).orElse("To be left in peace."),
				personal.replies(speaker, FAREWELL));
		} else if (id.equals(PersonalTalk.BACK)) {
			say(speaker, "Gladly. What do you want to know?",
				body instanceof Villager villager && Companions.isCompanionOf(villager, player) ? companionReplies(villager) : usualReplies());
		} else if (personal.answers(id)) {
			say(speaker, personal.answer(speaker, id), personal.replies(speaker, FAREWELL));
		} else if (id.equals(TRADE) && body instanceof Villager villager) {
			villager.mobInteract(player, InteractionHand.MAIN_HAND);
		} else if (id.equals(HEAL)) {
			say(speaker, heal(speaker, home));
		} else if (id.equals(WHO_HEALS)) {
			say(speaker, whoHeals(home));
		} else if (id.equals(OLD_THINGS)) {
			say(speaker, Legends.handOver(player, speaker.id()));
		} else if (id.equals(JOIN) && body instanceof Villager villager && !Companions.isTravelling(villager)) {
			askAlong(speaker, villager);
		} else if (body instanceof Villager villager && Companions.isCompanionOf(villager, player)) {
			command(speaker, villager, id);
		}
	}

	/** Someone in a strange mood has no time for anything else. */
	private void speakStrangely(HistoricalFigure speaker, Moods.Answer answer) {
		List<TalkView.Reply> replies = new ArrayList<>(answer.replies());
		replies.add(FAREWELL);
		say(speaker, answer.words(), replies);
		if (body != null) return;
		answer.replies().forEach(r -> player.sendSystemMessage(Component.literal("[" + r.text() + "]").withStyle(style -> style.withColor(ChatFormatting.GREEN)
			.withClickEvent(new ClickEvent.RunCommand("/df give " + r.id())))));
	}

	/** Whatever is said about crimes in this town. Someone who is found out may have no more to say, and the answer is null. */
	private void accuse(HistoricalFigure speaker, Moods.Answer answer) {
		if (answer == null) {
			Listening.end(player);
			return;
		}
		List<TalkView.Reply> replies = new ArrayList<>(answer.replies());
		if (!replies.isEmpty()) replies.add(new TalkView.Reply(PersonalTalk.BACK, "Let us talk of something else."));
		replies.add(FAREWELL);
		say(speaker, answer.words(), replies);
	}

	/** While an army is coming or a vampire is about, or after a crime, nobody has ears for other news. */
	private List<TalkView.Reply> withDeaths(HistoricalFigure speaker, List<TalkView.Reply> replies) {
		int home = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		LivingWorld living = StoryModule.livingOf(level).orElse(null);
		if (living == null) return replies;
		TalkView.Reply instead = living.armies().canWarn(player, home) ? new TalkView.Reply(WARN, "An army is coming for this town!")
			: living.vampires().isTheTalkOf(home) ? new TalkView.Reply(Vampires.DEATHS, "What do you know about the deaths?")
			: living.intrigues().isTheTalkOf(home) ? new TalkView.Reply(Plots.ASK, living.intrigues().question(home)) : null;
		return instead == null ? replies : replies.stream().map(r -> r.id().equals(NEWS) ? instead : r).toList();
	}

	private void askAlong(HistoricalFigure speaker, Villager villager) {
		if (Curses.isMask(speaker) || StoryModule.livingOf(level).filter(l -> l.intrigues().isInvolved(speaker.id())).isPresent()) {
			say(speaker, "My place is here. My people need me.");
			return;
		}
		switch (Companions.ask(player, villager, speaker, story.residents().isLeader(speaker))) {
			case JOINS -> {
				Society.befriend(player, speaker.id(), 10, "You took me along.");
				say(speaker, "Then I am with you. If you have a better weapon, armor or food for me, crouch and hand it over.",
				companionReplies(villager));
			}
			case STRANGER -> say(speaker, "I hardly know you. Do something for my people first.");
			case HAS_DUTIES -> say(speaker, "My place is here. My people need me.");
			case TOO_YOUNG -> say(speaker, "I am not old enough.");
			case PARTY_FULL -> say(speaker, "You have company enough already.");
		}
	}

	private void command(HistoricalFigure speaker, Villager villager, String id) {
		switch (id) {
			case WAIT -> {
				Companions.setWaiting(villager, true);
				say(speaker, "I will wait here.", companionReplies(villager));
			}
			case FOLLOW -> {
				Companions.setWaiting(villager, false);
				say(speaker, "Lead on.", companionReplies(villager));
			}
			case DRESS -> {
				int treated = Treatment.treatAll(player, villager);
				boolean done = Injuries.of(villager).untreated().isEmpty();
				say(speaker, done ? "That will hold. Thank you." : (treated > 0 ? "That is some of it. " : "")
					+ "You need wool, string or paper for each wound, and two sticks for a broken bone.", companionReplies(villager));
			}
			case STATUS -> say(speaker, condition(villager), companionReplies(villager));
			case PART -> {
				Companions.part(villager);
				say(speaker, "It was an honor. I will find my own way home.", List.of(FAREWELL));
			}
			default -> { }
		}
	}

	private static List<TalkView.Reply> companionReplies(Villager villager) {
		return List.of(Companions.isWaiting(villager) ? new TalkView.Reply(FOLLOW, "Follow me.") : new TalkView.Reply(WAIT, "Wait here."),
			new TalkView.Reply(STATUS, "How are you holding up?"), new TalkView.Reply(PART, "Our ways part here."),
			new TalkView.Reply(ABOUT, "Tell me about yourself."), FAREWELL);
	}

	private static String condition(Villager villager) {
		float health = villager.getHealth() / villager.getMaxHealth();
		StringBuilder words = new StringBuilder(health > 0.9 ? "Not a scratch." : health > 0.3 ? "I have a few wounds." : "I am badly hurt.");
		Wounds wounds = Injuries.of(villager);
		if (!wounds.isEmpty()) words.append(" I have a ").append(wounds.describe()).append(".");
		SkillSheet skills = Companions.skillsOf(villager);
		String known = Arrays.stream(Skill.values()).filter(skill -> skill.group() == Skill.Group.COMBAT && skills.level(skill) > 0)
			.map(skill -> skill.title().toLowerCase(Locale.ROOT) + " (" + SkillLevels.nameOf(skills.level(skill)) + ")").collect(Collectors.joining(", "));
		return words.append(known.isEmpty() ? " I am still learning to fight." : " I know the ways of the " + known + ".").toString();
	}

	private Optional<HistoricalFigure> healerOf(int site) {
		List<HistoricalFigure> here = story.residents().of(site).stream().limit(Inhabitants.MAX_PEOPLE)
			.filter(f -> !data.isGone(f.id()) && !Companions.isCompanion(level, f.id())).toList();
		return Healers.among(here, story.residents(), story.year());
	}

	private boolean isHealer(HistoricalFigure speaker, int home) {
		return Injuries.isOn(player) && healerOf(home).filter(speaker::equals).isPresent();
	}

	/** What a healer asks. Those who have earned a people's respect are treated for nothing. */
	private int fee(int home) {
		boolean respected = Standing.rank(player, civilizationOf(home)).compareTo(Reputation.Rank.RESPECTED) >= 0;
		return respected ? 0 : Treatment.forHealer(player) * Treatment.SILVER_PER_WOUND;
	}

	private String heal(HistoricalFigure speaker, int home) {
		if (!isHealer(speaker, home) || Treatment.forHealer(player) == 0) return "There is nothing for me to treat.";
		int fee = fee(home);
		if (!Money.take(player, Coins.silver(fee))) {
			return "I ask " + Coins.silverWords(fee) + ". Until then, keep it clean and rest. A night in bed does more than you think.";
		}
		Treatment.healerTreats(player);
		boolean bones = !Injuries.of(player).isEmpty() || Injuries.company(player).stream().anyMatch(c -> !Injuries.of(c).isEmpty());
		return bones ? "The cuts are closed and the bones are set. Give them a few minutes to mend." : "There. As good as new.";
	}

	private String whoHeals(int home) {
		HistoricalFigure healer = healerOf(home).orElse(null);
		if (healer == null) return "Nobody here can help you. Bind it with wool or string, and rest.";
		String name = Names.title(healer.name());
		for (Entity entity : level.getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && Inhabitants.figureId(v) == healer.id())) {
			return name + " sees to our wounds, " + Compass.nearby(entity.getBlockX() - player.getBlockX(), entity.getBlockZ() - player.getBlockZ()) + ".";
		}
		return name + " sees to our wounds. Ask around.";
	}

	/** Puts what can be said about wounds before the farewell, for as long as anyone has them. */
	private List<TalkView.Reply> withWounds(HistoricalFigure speaker, List<TalkView.Reply> replies) {
		if (replies.size() < 2 || !Injuries.isOn(player) || personal.isPersonal(replies)) return replies;
		List<TalkView.Reply> all = new ArrayList<>(replies);
		if (body instanceof Villager villager && Companions.isCompanionOf(villager, player)) {
			if (!Injuries.of(villager).untreated().isEmpty()) all.add(all.size() - 1, new TalkView.Reply(DRESS, "Let me see to your wounds."));
			return all;
		}
		int home = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		if (Treatment.forHealer(player) == 0) return all;
		int fee = fee(home);
		all.add(all.size() - 1, isHealer(speaker, home)
			? new TalkView.Reply(HEAL, "Treat our wounds. " + (fee == 0 ? "(free)" : "(" + Coins.silverWords(fee) + ")"))
			: new TalkView.Reply(WHO_HEALS, "Who here can treat a wound?"));
		return all;
	}

	/** Last before the farewell, whenever there is time for small talk. */
	private List<TalkView.Reply> withFaith(HistoricalFigure speaker, List<TalkView.Reply> replies) {
		if (replies.stream().noneMatch(r -> r.id().equals(STORY))) return replies;
		List<TalkView.Reply> all = new ArrayList<>(replies);
		TalkView.Reply usual = new TalkView.Reply(FAITH, "Who do you pray to?");
		all.add(all.size() - 1, StoryModule.livingOf(level).filter(LivingWorld::canGoOn).map(l -> l.creeds().question(player, speaker, usual)).orElse(usual));
		return all;
	}

	private Threat threat() { return StoryModule.livingOf(level).map(LivingWorld::threat).orElse(null); }

	private Optional<Scarcity> scarcity() { return StoryModule.livingOf(level).map(LivingWorld::scarcity); }

	private Optional<Court> court() { return StoryModule.livingOf(level).map(l -> l.forts().court()); }

	private static List<TalkView.Reply> withFarewell(List<TalkView.Reply> replies) {
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.add(FAREWELL);
		return all;
	}

	/** Matters of the town, whenever there is time for small talk. */
	private List<TalkView.Reply> withCivics(HistoricalFigure speaker, List<TalkView.Reply> replies) {
		if (replies.stream().noneMatch(r -> r.id().equals(FAITH))) return replies;
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.addAll(all.size() - 1, court().map(c -> c.replies(player, speaker)).orElse(List.of()));
		all.addAll(all.size() - 1, CivicModule.replies(player, story, speaker, story.history().homeOf(speaker).map(s -> s.id()).orElse(-1)));
		StoryModule.livingOf(level).flatMap(l -> l.reigns().reply(player, speaker)).ifPresent(r -> all.add(all.size() - 1, r));
		return all;
	}

	/** The smith talks about work and not about gods, so that everything still fits. With a trail in town, their god may matter more than old stories. */
	private List<TalkView.Reply> withOrders(HistoricalFigure speaker, List<TalkView.Reply> replies) {
		if (replies.stream().noneMatch(r -> r.id().equals(FAITH))) return replies;
		if (Legends.keepsThingsFor(player, speaker.id())) {
			return replies.stream().map(r -> r.id().equals(FAITH) ? new TalkView.Reply(OLD_THINGS, "Do you still have your old things?") : r).toList();
		}
		TalkView.Reply order = Smiths.reply(player, story, speaker, story.history().homeOf(speaker).map(s -> s.id()).orElse(-1)).orElse(null);
		if (order == null) return replies;
		String instead = replies.stream().anyMatch(r -> r.id().equals(Plots.ASK)) ? STORY : FAITH;
		return replies.stream().map(r -> r.id().equals(instead) ? order : r).toList();
	}

	private static final String GUILD = GuildTalk.REPLY + "open";

	/** Whoever leads a guild or teaches a style talks about that instead of old stories. */
	private List<TalkView.Reply> withStyle(HistoricalFigure speaker, int home, List<TalkView.Reply> replies) {
		if (replies.stream().noneMatch(r -> r.id().equals(STORY))) return replies;
		TalkView.Reply style = Masters.reply(player, speaker, home).orElse(null);
		if (style == null && GuildModule.ledBy(player, speaker.id()) instanceof Chapter guild) style = new TalkView.Reply(GUILD, "You lead " + guild.guild().name() + ", I hear.");
		TalkView.Reply instead = style;
		return style == null ? replies : replies.stream().map(r -> r.id().equals(STORY) ? instead : r).toList();
	}

	/** In a town that lacks something, that comes before old stories. */
	private List<TalkView.Reply> withWant(int home, List<TalkView.Reply> replies) {
		return StoryModule.livingOf(level).map(l -> l.scarcity().with(home, l.festivities().with(home, replies, STORY), STORY)).orElse(replies);
	}

	/** A story of this place that the player has not heard, or an old one once they know them all. */
	private String tellMore(int home) {
		Teller teller = new Teller(story.history());
		List<HistoricalEvent> memories = story.history().site(home).map(s -> teller.memories(s, 12)).orElse(List.of());
		if (memories.isEmpty()) return "There is little to tell.";
		HistoricalEvent event = memories.stream().filter(e -> !journal.knownEvents().contains(e.id())).findFirst().orElse(null);
		if (event == null) {
			return "You have heard all I know. " + teller.tell(memories.get(level.getRandom().nextInt(memories.size()))).orElseThrow();
		}
		journal.knownEvents().add(event.id());
		data.setDirty();
		EverydaySkills.heardSomethingNew(player);
		return teller.tell(event).orElseThrow();
	}

	/** What happened lately, near enough for word to have come here. Each answer brings something the player has not heard. */
	String news(int home) {
		HistoricalEvent event = story.history().site(home)
			.flatMap(town -> StoryModule.livingOf(level).flatMap(l -> News.heardIn(story.history(), l.since(), town).stream()
				.filter(e -> !journal.knownEvents().contains(e.id())).findFirst())).orElse(null);
		if (event == null) return "Nothing you have not heard already.";
		journal.knownEvents().add(event.id());
		data.setDirty();
		EverydaySkills.heardSomethingNew(player);
		return new Teller(story.history()).tell(event).orElseThrow();
	}

	/** Somewhere to go: a beast, bandits, a ruin or a lost treasure nearby. It goes on the player's map. */
	private String rumor(int home) {
		String army = StoryModule.livingOf(level).flatMap(l -> l.armies().hearsay(player, home)).orElse(null);
		if (army != null) return army;
		String caravan = StoryModule.livingOf(level).flatMap(l -> l.caravans().hearsay(player, home)).orElse(null);
		if (caravan != null) return caravan;
		String crime = StoryModule.livingOf(level).flatMap(l -> l.intrigues().hearsay(player, home)).orElse(null);
		if (crime != null) return crime;
		String want = scarcity().flatMap(s -> s.hearsay(player, home)).orElse(null);
		if (want != null) return want;
		String feast = StoryModule.livingOf(level).flatMap(l -> l.festivities().hearsay(player, home)).orElse(null);
		if (feast != null) return feast;
		String prophet = StoryModule.livingOf(level).flatMap(l -> l.creeds().hearsay(player, home)).orElse(null);
		if (prophet != null) return prophet;
		String style = Masters.hearsay(player, story, home);
		if (style != null) return style;
		Rumors rumors = new Rumors(story.history(), story.questMaker(), data.deeds());
		Set<Integer> known = new HashSet<>(journal.visitedSites());
		// Those have a mark already.
		journal.accepted().forEach(key -> story.quest(key).ifPresent(q -> known.add(q.targetSiteId())));
		Rumors.Rumor rumor = story.history().site(home).flatMap(town -> rumors.next(town, journal.rumors().keySet(), known)).orElse(null);
		StoryLevel.PlacedSite place = rumor == null ? null : story.place(rumor.siteId()).orElse(null);
		// Dwarves know what lies beneath their halls. Others only remember it when they have nothing better to tell.
		boolean deepFolk = !journal.rumors().isEmpty() && story.place(home).filter(p -> p.plan().underground()).isPresent();
		Optional<String> tale = place != null && !deepFolk ? Optional.empty() : story.place(home).flatMap(town -> UnderworldModule.tale(player, story, town));
		if (tale.isPresent()) return tale.get();
		if (place == null) {
			return journal.openRumors().isEmpty() ? "Nothing worth your time. It is quiet around here."
				: "You have heard all we know. Ask in another town, once you have seen to those.";
		}
		boolean marked = RumorMarks.add(player, journal, place, rumor);
		data.setDirty();
		EverydaySkills.heardSomethingNew(player);
		return rumor.words() + " It is " + Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ()) + "."
			+ (marked ? " I will mark it on your map." : "");
	}

	private List<TalkView.Reply> usualReplies() {
		List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(STORY, "Tell me about this place."),
			new TalkView.Reply(NEWS, "What news is there?"), new TalkView.Reply(RUMOR, "Have you heard any rumors?"),
			new TalkView.Reply(ABOUT, "Tell me about yourself.")));
		if (body instanceof Villager villager && !villager.isBaby() && !villager.getOffers().isEmpty()) {
			replies.add(new TalkView.Reply(TRADE, "Show me what you have to trade."));
		}
		if (body instanceof Villager villager && !Companions.isTravelling(villager) && here().filter(town -> Neighbors.has(level, town)).isPresent()) {
			replies.add(new TalkView.Reply(CURSED, "What is wrong with the land near here?"));
		}
		replies.add(FAREWELL);
		return replies;
	}

	/** The town that they stand in. */
	private Optional<StoryLevel.PlacedSite> here() { return story.placeAt(player.getBlockX(), player.getBlockZ()); }

	private boolean tryFinish(Quest quest, HistoricalFigure speaker) {
		Deed.Kind needed = quest.needs();
		boolean done = data.deeds().stream().anyMatch(d -> d.kind() == needed && d.subjectId() == quest.targetId()
			&& d.player().equals(Legends.nameOf(player)));
		if (!done && quest.kind() == Quest.Kind.RECOVER_ARTIFACT) {
			ItemStack relic = heldRelic(quest.targetId());
			if (relic.isEmpty()) return false;
			relic.shrink(1);
			data.add(quest.deed(story.year(), Legends.nameOf(player)));
			done = true;
		}
		if (!done) return false;
		journal.accepted().remove(quest.key());
		journal.finished().add(quest.key());
		data.setDirty();
		Standing.earn(player, civilizationOf(quest.giverSiteId()), QUEST_STANDING);
		personal.keptPromise(quest, speaker);
		EverydaySkills.keptPromise(player);
		player.giveExperiencePoints(quest.renown() * 4);
		boolean choice = Bounty.pay(player, journal, quest);
		String thanks = "It is done, then. They will carve your name beside the old ones, " + Legends.nameOf(player) + ". Here are "
			+ Coins.silverWords(Prices.quest(quest.renown())) + ".";
		if (choice) offerChoice(speaker, thanks, quest.key());
		else say(speaker, thanks);
		return true;
	}

	/** Asks what the player would like. Without the conversation screen they cannot say, and get the best. */
	private void offerChoice(HistoricalFigure speaker, String before, String key) {
		List<TalkView.Reply> choices = Bounty.replies(journal, key);
		if (body == null) {
			String taken = Bounty.pick(player, journal, journal.owed().get(key).site(), choices.getFirst().id());
			data.setDirty();
			say(speaker, before + " And take this: " + taken + ".");
			return;
		}
		say(speaker, before + " And you may pick one of these. If you want to think about it, anyone here will keep them for you.", withFarewell(choices));
	}

	/** The people of a site: whoever holds it now, else whoever founded it. */
	private int civilizationOf(int siteId) {
		return story.history().site(siteId).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1);
	}

	private ItemStack heldRelic(int artifactId) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (Relics.idOf(stack) == artifactId) return stack;
		}
		return ItemStack.EMPTY;
	}

	/** True once the player only has to go back and say so. */
	boolean isFulfilled(Quest quest) {
		return quest.kind() == Quest.Kind.RECOVER_ARTIFACT ? !heldRelic(quest.targetId()).isEmpty()
			: data.deeds().stream().anyMatch(d -> d.kind() == quest.needs() && d.subjectId() == quest.targetId()
				&& d.player().equals(Legends.nameOf(player)));
	}

	void accept(String key) {
		Optional<Quest> open = story.questMaker().open(data.deeds()).stream().filter(q -> q.key().equals(key)).findFirst();
		if (open.isEmpty()) {
			player.sendSystemMessage(Component.literal("Nobody needs that done any more."));
		} else if (journal.accepted().add(key)) {
			data.setDirty();
			player.sendSystemMessage(Component.literal(open.get().title() + ". " + direction(open.get())).withStyle(ChatFormatting.GOLD));
		}
	}

	/** Talk of the town's past, a different memory each day. */
	private String smallTalk(HistoricalFigure speaker, int home) {
		String gossip = StoryModule.livingOf(level).flatMap(l -> l.moods().gossip(home).or(() -> l.vampires().gossip(home)).or(() -> l.intrigues().gossip(home))
			.or(() -> l.festivities().gossip(home, speaker)).or(() -> l.scarcity().gossip(home, speaker))
			.or(() -> l.reigns().gossip(player, speaker, home)).or(() -> l.creeds().gossip(player, speaker, home))).orElse(null);
		if (gossip != null) return gossip;
		String legend = StoryModule.livingOf(level).flatMap(l -> Legends.gossip(player, l, speaker, home)).orElse(null);
		if (legend != null) return legend;
		String memory = StoryModule.livingOf(level).flatMap(l -> l.bygones().gossip(player, speaker)).orElse(null);
		if (memory != null) return memory;
		var memories = story.history().site(home).map(s -> new Teller(story.history()).memories(s, 12)).orElse(List.of());
		if (memories.isEmpty()) return "Quiet days, stranger. May they last.";
		var event = memories.get((int) Math.floorMod(level.getGameTime() / 24_000 + speaker.id(), (long) memories.size()));
		if (journal.knownEvents().add(event.id())) data.setDirty();
		return "They still tell it here. " + new Teller(story.history()).tell(event).orElseThrow();
	}

	/** Distance and compass direction to a quest's place, from where the player stands. */
	String direction(Quest quest) {
		return story.place(quest.targetSiteId()).map(place -> {
			int dx = place.centerX() - player.getBlockX(), dz = place.centerZ() - player.getBlockZ();
			return Names.sentences(story.history().siteName(quest.targetSiteId())) + " is " + Compass.describe(dx, dz) + ".";
		}).orElse("");
	}

	private void say(HistoricalFigure speaker, String words) {
		say(speaker, words, usualReplies());
	}

	private void say(HistoricalFigure speaker, String words, List<TalkView.Reply> replies) {
		if (body != null) {
			String job = Names.race(speaker.associatedType());
			String home = story.history().homeOf(speaker).map(s -> story.history().siteName(s.id())).orElse("");
			int site = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
			boolean heals = isHealer(speaker, site);
			boolean forges = Smiths.smithOf(level, story, site).filter(speaker::equals).isPresent();
			boolean teaches = Masters.taughtBy(level, speaker, site).isPresent();
			String role = heals ? "healer" : teaches ? "fighting master" : forges ? "smith" : speaker.associatedType().isBlank() || job.equals("standard") ? Names.race(speaker) : job;
			if (StoryModule.livingOf(level).filter(l -> l.isLegendary(speaker.id())).isPresent()) role = "legendary " + role;
			String known = home.isEmpty() ? role : role + " of " + home;
			String nature = PersonalTalk.natureOf(speaker).describe();
			if (known.length() + nature.length() < WIDEST_ROLE) known += ", " + nature;
			String about = known;
			ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(body.getId(), Names.title(speaker.name()),
				StoryModule.livingOf(level).flatMap(l -> l.creeds().calling(speaker)).orElse(about), words, ThreatTalk.with(threat(), Jobs.with(player, story, speaker, site, withWant(site, withStyle(speaker, site, withOrders(speaker, withCivics(speaker, withFaith(speaker, withWounds(speaker, withDeaths(speaker, replies)))))))), STORY, FAITH))));
			return;
		}
		player.sendSystemMessage(Component.literal(Names.title(speaker.name()) + ": ").withStyle(ChatFormatting.YELLOW)
			.append(Component.literal(words).withStyle(ChatFormatting.WHITE)));
	}
}
