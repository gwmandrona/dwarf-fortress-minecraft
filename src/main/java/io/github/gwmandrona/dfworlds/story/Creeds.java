package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.*;
import io.github.gwmandrona.dfworlds.living.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.society.Needs;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.RealmView.Button;
import io.github.gwmandrona.dfworlds.ui.RealmView.Look;
import io.github.gwmandrona.dfworlds.ui.RealmView.Row;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import io.github.gwmandrona.dfworlds.ui.Territory;
import java.util.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * What players see of the faiths of the world, and what they can do for them or against them. Who believes what is decided in the history
 * by {@code Preachers}. {@link Rites} shows the sermons, and what cults do at night.
 */
public final class Creeds {
	/** Starts the id of every reply about it. */
	static final String REPLY = "creed.";
	private static final String ASK = REPLY + "ask", TAKE = REPLY + "take:", WORD = REPLY + "word", DISPUTE = REPLY + "dispute", ROAD = REPLY + "road", SPARE = REPLY + "spare",
		FIRE = REPLY + "fire", HUSH = REPLY + "hush", JOIN = REPLY + "join", TELL = REPLY + "tell", TOLD = REPLY + "told";
	/** On the page. */
	private static final String LEAVE = "leave", FOUND = "found:";
	private static final TalkView.Reply NEVER_MIND = new TalkView.Reply(PersonalTalk.BACK, "Let us talk of something else.");
	/** What a cult pays for silence. */
	/** Days until the same person listens to the same talk again. */
	private static final int LISTENS = 3;
	/** What a people thinks of whoever finds out a cult, and what a god thinks of whoever does what the faith asks. */
	private static final int GRATEFUL = 10, PLEASED = 6;
	/** What a ruler must think of a player to listen. */
	private static final int TRUSTED = 25;
	/** Percent of a town that rulers begin to worry about. */
	private static final int MINORITY = 10;
	private static final int HEARSAY = 14, NEWS = 2, SHOWN = 6;
	/** How many of a cult can be met. */
	private static final int CIRCLE = 4;
	/** Ticks until a beast comes for what it was promised. */
	private static final int REVENGE = 2_400;

	/** What each player has heard, seen and tried, such as "talk:12", and the day it was. */
	private static final AttachmentType<Map<String, Long>> KNOWN = AttachmentRegistry.create(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "creeds"),
		builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Codec.LONG)).copyOnDeath());

	private final LivingWorld living;
	private final ServerLevel level;
	private final Rites rites;
	private Faiths faiths = Faiths.NONE;

	Creeds(LivingWorld living, ServerLevel level) {
		this.living = living;
		this.level = level;
		rites = new Rites(living, this, level);
	}

	static void init() {
		ServerPlayNetworking.registerGlobalReceiver(RealmPayloads.AskFaith.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			if (!CreatureModule.isDfLevel(player.level())) return;
			StoryModule.livingOf(player.level()).ifPresent(living -> {
				living.catchUp();
				if (!ask.action().isEmpty()) living.creeds().act(player, ask.action());
				ServerPlayNetworking.send(player, new RealmPayloads.ShowFaith(living.creeds().view(player), living.creeds().map(player)));
			});
		});
	}

	/** A new character of the same player has seen nothing yet. */
	static void forget(ServerPlayer player) { player.removeAttached(KNOWN); }

	/** History went on. */
	void changed(Faiths now) {
		faiths = now;
		Set<Integer> devout = new HashSet<>();
		now.prophets().forEach(p -> devout.add(p.figure()));
		// Enough of them have to be there to be seen at their fire.
		now.cults().forEach(cult -> living.story().residents().of(cult.site()).stream().filter(f -> isMember(f, cult) && !Needs.isChild(f, living.story().year()))
			.sorted(Comparator.comparing(f -> f.id() != cult.leader())).limit(CIRCLE).forEach(f -> devout.add(f.id())));
		StoryData.of(level).devout = Set.copyOf(devout);
	}

	Faiths faiths() { return faiths; }
	Rites rites() { return rites; }
	private History history() { return living.story().history(); }
	/** For the middle of a sentence. */
	String nameOf(int creed) { return faiths.name(history(), creed); }
	private String godOf(Creed creed) { return Creed.whom(history(), creed.god()); }
	private String townName(int site) { return history().siteName(site); }
	boolean hasFaith(ServerPlayer player) {
		return of(player).isPresent();
	}

	private Optional<Creed> of(ServerPlayer player) { return faiths.of(Legends.nameOf(player)); }

	// --- What players remember ---------------------------------------------------------------------------------------

	private long day() { return Faith.day(level); }
	private static Map<String, Long> known(ServerPlayer player) { return player.getAttachedOrElse(KNOWN, Map.of()); }

	/** Tells if this is the first time in so many days, and remembers it. */
	private boolean first(ServerPlayer player, String what, long days) {
		Long before = known(player).get(what);
		if (before != null && day() - before < days && day() >= before) return false;
		Map<String, Long> all = new HashMap<>(known(player));
		all.put(what, day());
		player.setAttached(KNOWN, Map.copyOf(all));
		return true;
	}

	/** True if this player has sworn to that cult. */
	boolean isOneOf(ServerPlayer player, int creed) { return of(player).filter(c -> c.id() == creed).isPresent(); }
	private boolean knows(ServerPlayer player, int cult) { return known(player).containsKey("cult:" + cult); }

	/** A player saw what a cult does at night. */
	void witness(ServerPlayer player, Faiths.Cult cult, Villager leader, int people) {
		if (!first(player, "cult:" + cult.creed(), Long.MAX_VALUE) || isOneOf(player, cult.creed())) return;
		String who = nameOf(Inhabitants.figureId(leader), "Someone");
		say(player, Names.sentences((people == 1 ? who + " stands" : who + " and " + (people == 2 ? "someone else" : (people - 1) + " others") + " from " + townName(cult.site()) + " stand") + " at a blue fire and "
			+ (people == 1 ? "calls" : "call") + " " + Creed.whom(history(), cult.patron()) + ". They leave it something to eat, so that it spares the town. Talk to them about it, or tell their neighbors."), ChatFormatting.DARK_PURPLE);
		EverydaySkills.heardSomethingNew(player);
	}

	/** Someone who has sworn to a cult is at its fire. */
	void standWith(ServerPlayer player, Faiths.Cult cult) {
		if (!first(player, "fire:" + cult.creed(), 1)) return;
		living.preach(Legends.nameOf(player), Calling.preach(cult.creed(), cult.site(), 2));
		say(player, "You stand with them until the fire burns low. Next time there will be more of you.", ChatFormatting.DARK_PURPLE);
	}

	/** What is said at the fire. */
	String chant(Faiths.Cult cult) {
		String beast = Names.sentences(Creed.whom(history(), cult.patron())), town = townName(cult.site());
		return switch (level.getRandom().nextInt(4)) {
			case 0 -> "Take this and be full, and let " + town + " sleep.";
			case 1 -> beast + " knows our names. It will not take us.";
			case 2 -> "Nobody has to know what it costs. They only have to live.";
			default -> "Who is it to be next time? We have to choose.";
		};
	}

	/** What a prophet tells a crowd, one line after the other. */
	List<String> sermon(Faiths.Prophet prophet) {
		Creed creed = faiths.creeds().get(prophet.creed());
		String god = Names.sentences(godOf(creed)), town = townName(prophet.site());
		List<String> lines = new ArrayList<>(List.of(prophet.since() == prophet.begun() ? "You all know me, people of " + town + ". Today I ask you to listen."
			: "Come closer, people of " + town + ". I have walked far to say this.", calling(prophet.figure())));
		lines.addAll(switch (creed.tenet()) {
			case SWORD -> List.of("Whoever only prays has done half of it. " + god + " gave you two hands.", "What was holy is in the hands of others. How long will you look on?");
			case BREAD -> List.of("If your neighbor goes to bed hungry, do not tell me that you have prayed.", god + " does not count your candles. " + god + " counts the plates on your table.");
			case ROAD -> List.of("A word that stays at home dies there. Carry it to the next town.", god + " was never in the walls of a temple. You find " + god + " on the way.");
			case HEARTH -> List.of("Your grandmother knew all of this. When did you stop listening to her?", "New words are cheap. Keep what was handed to you, and hand it on.");
			case VEIL -> List.of("There are things that I can say only to those who have sworn.");
		});
		living.shortageAt(prophet.site()).ifPresent(s -> lines.add("Look at your empty stores. Did those in your temple warn you?"));
		if (faiths.wars().stream().anyMatch(w -> w.creed() == creed.id())) lines.add("Our brothers and sisters are fighting at this hour, and they do not fight for gold.");
		int here = faiths.known(prophet.site()).of(creed.id());
		lines.add(here >= 50 ? "Look around you. We are more than they are now." : here >= 20 ? "A year ago we would have fitted around one table. Look at us now." : "Laugh, if you like. They all laughed at first.");
		lines.add(creed.tenet().law() + " That is all. Ask me, and I will tell you more.");
		return lines;
	}

	/** A player listened to a prophet. */
	void heard(ServerPlayer player, int prophet) {
		if (!first(player, "prophet:" + prophet, Long.MAX_VALUE)) return;
		EverydaySkills.heardSomethingNew(player);
		beginningOf(prophet).ifPresent(e -> know(player, e));
	}

	private Optional<HistoricalEvent> beginningOf(int prophet) {
		return living.since().stream().filter(e -> e.isType(Events.PROPHET) && History.id(e, "hfid") == prophet).reduce((a, b) -> b);
	}

	private void know(ServerPlayer player, HistoricalEvent event) {
		if (StoryData.of(level).journal(player.getUUID()).knownEvents().add(event.id())) StoryData.of(level).setDirty();
	}

	/** Who tells a cult's own people from others. They never say so. */
	boolean isMember(HistoricalFigure someone, Faiths.Cult cult) {
		return someone.id() == cult.leader() || history().homeOf(someone).filter(s -> s.id() == cult.site()).isPresent()
			&& faiths.towns().getOrDefault(cult.site(), Following.NONE).faithOf(someone.id(), -1) == cult.creed();
	}

	/** True if a player belongs to those who feed this beast. It lets them pass. */
	boolean isFedBy(ServerPlayer player, int beast) { return of(player).filter(c -> c.god() == beast).isPresent(); }

	// --- What people say ---------------------------------------------------------------------------------------------

	/** What takes the place of the question about their god. */
	TalkView.Reply question(ServerPlayer player, HistoricalFigure speaker, TalkView.Reply usual) {
		if (faiths.prophet(speaker.id()).isPresent()) return new TalkView.Reply(ASK, "What do you preach?");
		return secretOf(player, speaker).map(cult -> isMember(speaker, cult) ? new TalkView.Reply(FIRE, "I saw you at the fire.")
			: new TalkView.Reply(TELL, "Your neighbors go out at night.")).orElse(usual);
	}

	/** The cult in this person's town, if the player has seen it. */
	private Optional<Faiths.Cult> secretOf(ServerPlayer player, HistoricalFigure speaker) {
		return history().homeOf(speaker).flatMap(home -> faiths.cultIn(home.id())).filter(cult -> knows(player, cult.creed()));
	}

	/** What somebody says about their god, and what a player can say to that. */
	Answer faith(ServerPlayer player, HistoricalFigure speaker, int home) {
		StringBuilder words = new StringBuilder(Temples.tell(player, living.story(), speaker, home));
		Following town = faiths.known(home);
		int own = history().gods().faithOf(speaker), largest = town.largest();
		if (own >= 0) words.append(" I belong to ").append(nameOf(own)).append('.');
		if (largest != -1 && largest != own) words.append(" Most people here keep to ").append(nameOf(largest)).append('.');
		List<TalkView.Reply> replies = new ArrayList<>();
		Creed mine = of(player).orElse(null);
		if (mine != null && !mine.secret() && mine.id() != own && living.canGoOn()) replies.add(new TalkView.Reply(WORD, "Let me tell you what I believe."));
		if (own != -1 && (mine == null || mine.id() != own) && living.canGoOn()) replies.add(new TalkView.Reply(TAKE + own, "I want to pray as you do."));
		if (troubled(home, speaker) != -1) replies.add(new TalkView.Reply(SPARE, "Let people believe what they want."));
		if (replies.isEmpty()) return new Answer(words.toString(), null);
		replies.add(NEVER_MIND);
		return new Answer(words.toString(), replies);
	}

	/** Null if this person has nothing to say about it. The id comes from the client, so nothing about it is certain. */
	Answer answer(ServerPlayer player, HistoricalFigure speaker, int home, String id) {
		if (!id.startsWith(REPLY) || !living.canGoOn()) return null;
		if (id.equals(JOIN)) return secretOf(player, speaker).filter(cult -> isMember(speaker, cult)).map(cult -> join(player, speaker, cult)).orElse(null);
		if (id.startsWith(TAKE)) return take(player, speaker, Fields.parseInt(id.substring(TAKE.length())));
		if (id.equals(WORD)) return persuade(player, speaker, home);
		if (id.equals(SPARE)) return plead(player, speaker, home);
		Faiths.Cult cult = secretOf(player, speaker).orElse(null);
		if (cult != null) return isMember(speaker, cult) ? conspire(player, speaker, cult, id) : warn(player, speaker, cult, id);
		return faiths.prophet(speaker.id()).map(prophet -> prophet(player, speaker, prophet, id)).orElse(null);
	}

	private Answer prophet(ServerPlayer player, HistoricalFigure speaker, Faiths.Prophet prophet, String id) {
		Creed creed = faiths.creeds().get(prophet.creed());
		if (creed == null) return null;
		heard(player, speaker.id());
		boolean follows = of(player).filter(creed::equals).isPresent();
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!follows) replies.add(new TalkView.Reply(TAKE + creed.id(), "I will follow you."));
		if (!id.equals(ROAD)) replies.add(new TalkView.Reply(ROAD, "Where does your road lead?"));
		if (!follows && !id.equals(DISPUTE)) replies.add(new TalkView.Reply(DISPUTE, "You are wrong, and I can say why."));
		replies.add(NEVER_MIND);
		return switch (id) {
			case DISPUTE -> follows ? null : dispute(player, speaker, prophet, creed, replies);
			case ROAD -> {
				List<Integer> held = faiths.held(creed.id());
				yield new Answer("Wherever people will listen. " + (held.isEmpty() ? "No town has given us its temple yet." : "They pray with us in " + list(held) + ".")
					+ (creed.tenet().intolerance() > 1 ? " And where they will not listen, there are other ways." : " Those who rule fear us, and I may not see the end of this road."), replies);
			}
			default -> new Answer(calling(speaker.id()) + " " + creed.tenet().law() + " That is what " + nameOf(creed.id()) + " stands for.", replies);
		};
	}

	/** Why they began. */
	private String calling(int prophet) {
		HistoricalEvent began = beginningOf(prophet).orElse(null);
		if (began == null) return "A voice spoke to me.";
		String god = Names.sentences(Creed.whom(history(), began.fields().getInt("god_hfid"))), town = townName(History.id(began, History.SITE));
		return switch (History.text(began, Events.CAUSE)) {
			case "hunger" -> god + " came to me when there was no bread left in " + town + ".";
			case "beast" -> god + " spoke to me the night after the beast had come to " + town + ".";
			case "war" -> god + " spoke to me when the soldiers had gone, and " + town + " was quiet again.";
			case "schism" -> god + " never asked for what the priests in " + town + " ask for.";
			default -> god + " came to me in a dream, in " + town + ".";
		};
	}

	private String list(List<Integer> sites) {
		List<String> names = sites.stream().limit(3).map(this::townName).toList();
		return String.join(", ", names) + (sites.size() > 3 ? " and " + (sites.size() - 3) + " more towns" : "");
	}

	private Answer take(ServerPlayer player, HistoricalFigure speaker, int creed) {
		Creed chosen = faiths.creeds().get(creed);
		boolean theirs = chosen != null && !chosen.secret() && (faiths.prophet(speaker.id()).filter(p -> p.creed() == creed).isPresent() || history().gods().faithOf(speaker) == creed);
		if (!theirs) return new Answer("That is not mine to give.", null);
		if (call(player, Calling.take(creed)).isEmpty()) return new Answer("You are one of us already.", null);
		Society.befriend(player, speaker.id(), 10, "You pray as I do.");
		give(player, chosen);
		return new Answer("Then you are one of us. " + chosen.tenet().law() + " Take this banner, so that others know you. Tell people about it wherever you go.", null);
	}

	private void give(ServerPlayer player, Creed creed) {
		ItemStack banner = banner(creed);
		if (!player.addItem(banner)) player.spawnAtLocation(level, banner);
	}

	ItemStack banner(Creed creed) {
		ItemStack banner = new ItemStack(Blocks.BANNER.pick(colorOf(creed)));
		banner.set(DataComponents.CUSTOM_NAME, Component.literal("Banner of " + nameOf(creed.id())).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)));
		return banner;
	}

	/** One can tell from afar what a faith asks for. */
	static DyeColor colorOf(Creed creed) {
		return switch (creed.tenet()) {
			case SWORD -> DyeColor.RED;
			case BREAD -> DyeColor.YELLOW;
			case ROAD -> DyeColor.LIGHT_BLUE;
			case HEARTH -> DyeColor.WHITE;
			case VEIL -> DyeColor.BLACK;
		};
	}

	/** From 0 to 1. */
	private static double persuasion(ServerPlayer player) { return PlayerSkills.of(player).bonus(Skill.PERSUADER) / Skill.PERSUADER.bonus(SkillLevels.LEGENDARY); }

	/** A player tells somebody about their faith. */
	private Answer persuade(ServerPlayer player, HistoricalFigure speaker, int home) {
		Creed mine = of(player).filter(c -> !c.secret()).orElse(null);
		int own = history().gods().faithOf(speaker);
		if (mine == null || home < 0) return new Answer("You do not sound as if you believed it yourself.", null);
		if (mine.id() == own) return new Answer("You need not tell me. I pray as you do.", null);
		if (!first(player, "talk:" + speaker.id(), LISTENS)) return new Answer("You told me already. Let me think about it for a few days.", List.of(NEVER_MIND));
		EverydaySkills.toldTale(player);
		Creed theirs = faiths.creeds().get(own);
		double odds = 0.35 + 0.35 * persuasion(player) + Math.clamp(Society.regardOf(player, speaker.id()).score() / 200.0, -0.2, 0.25) + (living.shortageAt(home).isPresent() ? 0.15 : 0)
			- (theirs == null ? -0.15 : theirs.tenet() == Tenet.HEARTH ? 0.15 : 0);
		if (speaker.id() % 7 == 0) odds /= 2;
		if (level.getRandom().nextDouble() >= odds) {
			boolean angry = theirs != null && theirs.tenet().intolerance() > 1 && level.getRandom().nextBoolean();
			if (angry) Society.befriend(player, speaker.id(), -8, "You spoke against my god.");
			return new Answer(angry ? "Say that again, and you will leave this town faster than you came." : theirs == null ? "I have lived without gods for this long. I will not start now."
				: "My parents prayed as I do, and theirs before them. Keep your words for others.", List.of(NEVER_MIND));
		}
		int by = 2 + level.getRandom().nextInt(3) + (int) Math.round(3 * persuasion(player));
		call(player, Calling.preach(mine.id(), home, by));
		Society.befriend(player, speaker.id(), 5, "You told me about " + nameOf(mine.id()) + ".");
		if (mine.tenet() == Tenet.ROAD) please(player, mine);
		return new Answer("I never thought of it that way. I will talk to my family about it. (" + faiths.known(home).of(mine.id()) + " of 100 in " + townName(home) + " follow " + nameOf(mine.id()) + " now)", List.of(NEVER_MIND));
	}

	private Answer dispute(ServerPlayer player, HistoricalFigure speaker, Faiths.Prophet prophet, Creed creed, List<TalkView.Reply> replies) {
		if (!first(player, "dispute:" + speaker.id(), 1)) return new Answer("You had your say today. Now let the others think.", replies);
		EverydaySkills.toldTale(player);
		if (level.getRandom().nextDouble() < 0.3 + 0.5 * persuasion(player)) {
			call(player, Calling.preach(creed.id(), prophet.site(), -6 - level.getRandom().nextInt(5)));
			Society.befriend(player, speaker.id(), -10, "You made a fool of me.");
			return new Answer("I... I have no answer to that. Not today. (Some of those who listened walk away. " + faiths.known(prophet.site()).of(creed.id()) + " of 100 here still follow)", replies);
		}
		return new Answer("Hear how they talk who have never listened! (The others laugh. They are not laughing about the prophet)", replies);
	}

	// --- Rulers ------------------------------------------------------------------------------------------------------

	/** The town of this ruler's people where most believe something else, or -1. Anyone else has no say in it. */
	private int troubled(int home, HistoricalFigure speaker) {
		int civ = civilizationOf(home), state = faiths.states().getOrDefault(civ, -1);
		Entity people = living.story().world().entity(civ);
		if (state == -1 || people == null || people.assignments().isEmpty() || people.assignments().getFirst().figureId() != speaker.id()) return -1;
		return faiths.towns().keySet().stream().filter(site -> civilizationOf(site) == civ && !faiths.spared().contains(site) && others(site, state) >= MINORITY)
			.max(Comparator.comparingInt((Integer site) -> others(site, state)).thenComparingInt(site -> -site)).orElse(-1);
	}

	/** How many of a hundred there follow the largest faith that is not the ruler's. */
	private int others(int site, int state) { return faiths.known(site).shares().entrySet().stream().filter(e -> e.getKey() != state).mapToInt(Map.Entry::getValue).max().orElse(0); }

	private int civilizationOf(int site) { return history().site(site).map(s -> Standing.peopleOf(level, s.ownerId() >= 0 ? s.ownerId() : s.civId())).orElse(-1); }

	private Answer plead(ServerPlayer player, HistoricalFigure ruler, int home) {
		int town = troubled(home, ruler);
		if (town == -1) return new Answer("There is nobody here who has to fear me.", null);
		if (Standing.of(player, civilizationOf(home)) < TRUSTED) return new Answer("Who are you to tell me whom to trust? Do something for my people, and I may listen.", List.of(NEVER_MIND));
		if (!first(player, "plea:" + civilizationOf(home), LISTENS)) return new Answer("We have spoken about this. Give me time.", List.of(NEVER_MIND));
		EverydaySkills.toldTale(player);
		if (level.getRandom().nextDouble() >= 0.5 + 0.4 * persuasion(player)) return new Answer("Today they pray to somebody else. Tomorrow they pay their taxes to somebody else. No.", List.of(NEVER_MIND));
		call(player, Calling.spare(town));
		return new Answer("Very well. As long as they keep the peace in " + townName(town) + ", nobody will lay a hand on them. You have my word, for three years.", null);
	}

	// --- Cults -------------------------------------------------------------------------------------------------------

	private Answer conspire(ServerPlayer player, HistoricalFigure speaker, Faiths.Cult cult, String id) {
		String beast = Creed.whom(history(), cult.patron());
		boolean joined = of(player).filter(c -> c.id() == cult.creed()).isPresent();
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!joined) replies.add(new TalkView.Reply(JOIN, "Let me stand with you."));
		if (!known(player).containsKey("hush:" + cult.creed())) replies.add(new TalkView.Reply(HUSH, "What is my silence worth?"));
		replies.add(NEVER_MIND);
		if (id.equals(HUSH) && first(player, "hush:" + cult.creed(), Long.MAX_VALUE)) {
			Money.give(player, Coins.silver(Prices.HUSH));
			return new Answer("This much. And nothing more, ever.", null);
		}
		return new Answer(joined ? "Quiet. Not here. We meet when the lamps are out." : "Keep your voice down. Do you know why " + townName(cult.site()) + " still stands? Because " + beast
			+ " is not hungry. We see to that. Nobody else has the stomach for it.", replies);
	}

	private Answer join(ServerPlayer player, HistoricalFigure speaker, Faiths.Cult cult) {
		if (call(player, Calling.take(cult.creed())).isEmpty()) return new Answer("You are one of us already.", null);
		Society.befriend(player, speaker.id(), 15, "You know, and you keep quiet.");
		return new Answer("Then you are one of us, one of " + nameOf(cult.creed()) + ". " + Names.sentences(Creed.whom(history(), cult.patron())) + " will let you pass on its land. If you ever tell anyone, it will not.", null);
	}

	private Answer warn(ServerPlayer player, HistoricalFigure speaker, Faiths.Cult cult, String id) {
		String beast = Creed.whom(history(), cult.patron());
		if (!id.equals(TOLD)) {
			return new Answer("What about them? You look as if you had seen a ghost.", List.of(new TalkView.Reply(TOLD, "They feed a beast, so that it spares you."), NEVER_MIND));
		}
		String town = townName(cult.site());
		int holder = civilizationOf(cult.site());
		List<HistoricalEvent> events = call(player, Calling.expose(cult.site()));
		HistoricalEvent found = events.stream().filter(e -> e.isType(Events.CULT_FOUND)).findFirst().orElse(null);
		if (found == null) return new Answer("They have stopped, I hear.", null);
		if (History.text(found, "won").equals("true")) return new Answer("Do you think we do not know? Half the town goes to that fire. You had better leave.", null);
		Standing.change(player, holder, GRATEFUL);
		Society.befriend(player, speaker.id(), 15, "You told us the truth.");
		HistoricalFigure patron = living.story().world().figure(cult.patron());
		if (patron != null && patron.isAlive() && level.getRandom().nextBoolean() && !living.raids().isUnderWay()) {
			living.raids().expect(new Raid(cult.site(), -1, holder, patron.id(), 1), REVENGE);
			if (living.raids().isUnderWay()) say(player, Names.sentences(beast) + " will not be fed any more. It will come to " + town + " for what it was promised.", ChatFormatting.RED);
		}
		return new Answer("So that is where they went at night. All those who disappeared... Come, everyone! Wake up! (The town will never forget what you did)", null);
	}

	private String nameOf(int figure, String otherwise) { return living.story().world().figure(figure) == null ? otherwise : history().figureName(figure); }

	// --- Hearsay -----------------------------------------------------------------------------------------------------

	/** What some people have on their mind. */
	Optional<String> gossip(ServerPlayer player, HistoricalFigure speaker, int home) {
		int mood = (int) Math.floorMod(day() + speaker.id(), 3L);
		Faiths.Cult cult = faiths.cultIn(home).orElse(null);
		if (cult != null && !isMember(speaker, cult) && mood == 0) {
			return Optional.of(rites.direction(cult.site()).map(where -> "I do not sleep well. Last night I saw a blue light outside the town, to the " + where + ". In the morning nobody wanted to talk about it.")
				.orElse("Some people here go out at night, and nobody says where to. I do not ask."));
		}
		Faiths.Prophet prophet = faiths.prophetIn(home).orElse(null);
		if (prophet != null && prophet.figure() != speaker.id() && mood == 1) {
			Following town = faiths.known(home);
			boolean follows = history().gods().faithOf(speaker) == prophet.creed();
			return Optional.of(follows ? "Have you heard " + nameOf(prophet.figure(), "the prophet") + "? Go to the square in the morning or in the evening. It will change your life, as it changed mine."
				: "That " + nameOf(prophet.figure(), "prophet") + " is on the square again, talking about " + nameOf(prophet.creed()) + ". " + (town.of(prophet.creed()) > 30 ? "Half the town listens." : "Nobody with work to do has time for that."));
		}
		if (mood == 2 && level.getRandom().nextInt(3) == 0) {
			Creed own = faiths.creeds().get(history().gods().faithOf(speaker));
			Faiths.HolyWar war = own == null ? null : faiths.wars().stream().filter(w -> w.creed() == own.id() && w.aggressor() == civilizationOf(home)).findFirst().orElse(null);
			if (war != null) return Optional.of("Our soldiers fight for " + nameOf(own.id()) + " against " + history().entityName(war.defender()) + ". It is the only war worth fighting.");
		}
		return Optional.empty();
	}

	/** A prophet in a town not far from here, whom this player has not heard of. */
	Optional<String> hearsay(ServerPlayer player, int home) {
		Site town = history().site(home).orElse(null);
		if (town == null) return Optional.empty();
		return faiths.prophets().stream().filter(p -> p.site() != home && history().site(p.site()).filter(s -> Ambitions.distance(s, town) <= HEARSAY).isPresent() && living.story().place(p.site()).isPresent())
			.sorted(Comparator.comparingInt(p -> Ambitions.distance(history().site(p.site()).orElseThrow(), town))).filter(p -> first(player, "rumor:" + p.figure() + ":" + p.site(), Long.MAX_VALUE)).findFirst().map(p -> {
				EverydaySkills.heardSomethingNew(player);
				StoryLevel.PlacedSite place = living.story().place(p.site()).orElseThrow();
				beginningOf(p.figure()).ifPresent(e -> know(player, e));
				return Names.sentences(nameOf(p.figure(), "someone") + " preaches " + nameOf(p.creed()) + " in " + townName(p.site()) + ", and people come from all around to listen. It is "
					+ Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ()) + ".");
			});
	}

	// --- What comes of it --------------------------------------------------------------------------------------------

	/** Writes it into history. The player was there, so they know of it. */
	private List<HistoricalEvent> call(ServerPlayer player, Calling calling) {
		List<HistoricalEvent> events = living.preach(Legends.nameOf(player), calling);
		Teller teller = new Teller(history());
		for (HistoricalEvent e : events) {
			if (Events.isHidden(e)) continue;
			boolean known = StoryData.of(level).journal(player.getUUID()).knownEvents().contains(e.id());
			// Everything else was just said.
			if (!known && (e.isType(Events.TURNED) || e.isType(Events.CULT_FOUND) || e.isType(Events.DIED) || e.isType(Events.FAITH_FOUNDED))) teller.tell(e).ifPresent(line -> say(player, line, ChatFormatting.GOLD));
			know(player, e);
		}
		return events;
	}

	private static void say(ServerPlayer player, String words, ChatFormatting color) { player.sendSystemMessage(Component.literal(words).withStyle(color)); }

	/** The god sees who does what the faith asks for. */
	private void please(ServerPlayer player, Creed creed) {
		if (!first(player, "deed", 1)) return;
		Faith.please(player, creed.god(), PLEASED);
		say(player, "You did what " + nameOf(creed.id()) + " asks for. " + Names.sentences(godOf(creed)) + " saw it.", ChatFormatting.LIGHT_PURPLE);
	}

	/** Something was written into history. */
	void concluded(List<HistoricalEvent> events) {
		if (level.players().isEmpty()) return;
		Teller teller = new Teller(history());
		for (ServerPlayer player : List.copyOf(level.players())) {
			Creed mine = of(player).orElse(null);
			if (mine == null) continue;
			String name = Legends.nameOf(player);
			if (events.stream().anyMatch(e -> isAskedFor(mine.tenet(), e, name))) please(player, mine);
			Set<Integer> known = StoryData.of(level).journal(player.getUUID()).knownEvents();
			events.stream().filter(e -> !Events.isHidden(e) && e.fields().getInt(Events.CREED) == mine.id() && !e.fields().has(Events.PLAYER) && !known.contains(e.id())).limit(NEWS)
				.forEach(e -> teller.tell(e).ifPresent(line -> {
					say(player, "Word of " + nameOf(mine.id()) + " reaches you. " + line, ChatFormatting.LIGHT_PURPLE);
					know(player, e);
				}));
		}
	}

	private static boolean isAskedFor(Tenet tenet, HistoricalEvent e, String player) {
		boolean did = player.equals(e.fields().get(Events.PLAYER));
		boolean fought = List.of("helper", Events.WITH_ATTACKERS, Events.WITH_DEFENDERS).stream().anyMatch(key -> player.equals(e.fields().get(key)));
		return switch (tenet) {
			case SWORD -> fought || did && e.isType(Events.DIED);
			case BREAD -> did && (e.isType(Events.RELIEVED) || e.isType(Events.CARAVAN_GUARDED));
			case ROAD -> did && e.isType(Events.CARAVAN_GUARDED);
			case HEARTH -> fought && e.fields().has("held") || did && (e.isType("artifact stored") || e.isType(Events.RECLAIMED));
			case VEIL -> false;
		};
	}

	/** For the screen during play. */
	List<HudView.Condition> cares(ServerPlayer player) {
		return living.story().placeAt(player.getBlockX(), player.getBlockZ()).flatMap(place -> rites.preacher(place.site().id()))
			.map(prophet -> List.of(new HudView.Condition("A prophet speaks", Names.title(nameOf(prophet.figure(), "Someone")) + " is on the square", HudView.Mood.NOTABLE))).orElse(List.of());
	}

	/** For the journal, about one place. */
	List<String> describe(int site) {
		Following town = faiths.known(site);
		if (town.shares().isEmpty() || !living.population().containsKey(site)) return List.of();
		List<String> lines = new ArrayList<>(List.of("Of a hundred people, " + shares(town, 3) + "."));
		faiths.prophetIn(site).ifPresent(p -> lines.add(Names.sentences(nameOf(p.figure(), "a prophet") + " preaches here.")));
		faiths.creeds().values().stream().filter(c -> c.seat() == site).findFirst().ifPresent(c -> lines.add("Holy to those who follow " + nameOf(c.id()) + "."));
		return lines;
	}

	private String shares(Following town, int most) {
		return String.join(", ", town.shares().entrySet().stream().sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed()).limit(most).map(e -> e.getValue() + " follow " + nameOf(e.getKey())).toList());
	}

	// --- The page ----------------------------------------------------------------------------------------------------

	/** Something that the player clicked on their page, or typed. */
	void act(ServerPlayer player, String action) {
		if (action.equals(LEAVE) && of(player).isPresent()) {
			String name = nameOf(of(player).orElseThrow().id());
			if (!call(player, Calling.leave()).isEmpty()) say(player, "You turn away from " + name + ".", ChatFormatting.GRAY);
			return;
		}
		if (!action.startsWith(FOUND)) return;
		String[] parts = action.substring(FOUND.length()).split(":");
		int god = Fields.parseInt(parts[0]), town = townToFoundIn(player);
		Tenet tenet = parts.length < 2 ? null : Arrays.stream(Tenet.values()).filter(t -> t != Tenet.VEIL && t.name().equals(parts[1])).findFirst().orElse(null);
		if (tenet == null || town == -1 || !mayFound(player) || !Faith.isChosen(player, god)) {
			say(player, "That cannot be done now.", ChatFormatting.GRAY);
			return;
		}
		if (!call(player, Calling.found(god, town, tenet)).isEmpty()) of(player).ifPresent(creed -> give(player, creed));
	}

	/** Such as "prophet of the order of ash". Empty for anyone else. */
	Optional<String> calling(HistoricalFigure speaker) { return faiths.prophet(speaker.id()).map(p -> "prophet of " + nameOf(p.creed())); }

	private boolean mayFound(ServerPlayer player) { return faiths.creeds().values().stream().noneMatch(c -> c.hero().equals(Legends.nameOf(player))); }

	/** The town that the player is in, or -1 if nobody there would listen. */
	private int townToFoundIn(ServerPlayer player) {
		return living.story().placeAt(player.getBlockX(), player.getBlockZ()).map(p -> p.site().id()).filter(site -> living.population().getOrDefault(site, 0) > 0 && faiths.towns().containsKey(site)).orElse(-1);
	}

	RealmView view(ServerPlayer player) {
		List<Row> rows = new ArrayList<>(), world = new ArrayList<>();
		if (living.canGoOn() && mayFound(player)) founding(player, rows);
		rows.add(Row.of(Look.HEADING, "Your faith"));
		if (!living.canGoOn()) {
			rows.add(Row.of(Look.PLAIN, "This export does not say who holds each town, so faiths do not change here."));
			return new RealmView(rows, world);
		}
		of(player).ifPresentOrElse(creed -> mine(player, creed, rows), () -> {
			rows.add(Row.of(Look.PLAIN, "You follow no faith."));
			rows.add(Row.of(Look.FAINT, "Ask people who they pray to, or listen to a prophet, and say that you want to follow. Or bring offerings to an altar, until its god lets you found a faith."));
		});
		living.story().placeAt(player.getBlockX(), player.getBlockZ()).ifPresent(place -> {
			Following here = faiths.known(place.site().id());
			if (here.shares().isEmpty()) return;
			rows.add(Row.of(Look.HEADING, "In " + Names.title(place.site().name())));
			here.shares().entrySet().stream().sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed()).limit(4)
				.forEach(e -> rows.add(Row.of(e.getKey() == here.temple() ? Look.PLAIN : Look.FAINT, e.getValue() + " of 100: " + nameOf(e.getKey()) + (e.getKey() == here.temple() ? ", in the temple" : ""))));
			int nobody = 100 - here.shares().values().stream().mapToInt(i -> i).sum();
			if (nobody >= 10) rows.add(Row.of(Look.FAINT, nobody + " of 100 pray to nobody."));
		});
		world(player, world);
		return new RealmView(List.copyOf(rows), List.copyOf(world));
	}

	private void mine(ServerPlayer player, Creed creed, List<Row> rows) {
		rows.add(Row.of(Look.PLAIN, Names.sentences(nameOf(creed.id()) + (creed.hero().equals(Legends.nameOf(player)) ? ", which you founded" : ""))));
		rows.add(Row.of(Look.FAINT, "The way of " + creed.tenet().word() + ", for " + godOf(creed) + ". " + creed.tenet().law()));
		if (creed.secret()) rows.add(Row.of(Look.BAD, "Nobody may know."));
		else {
			List<Integer> held = faiths.held(creed.id());
			rows.add(Row.of(held.isEmpty() ? Look.PLAIN : Look.GOOD, held.isEmpty() ? "No town has given it the temple yet." : "It has the temple in " + list(held) + "."));
			if (creed.seat() != -1) rows.add(Row.of(Look.FAINT, "Its holy town is " + townName(creed.seat()) + "."));
			rows.add(Row.of(Look.FAINT, "To win people over, ask them who they pray to, and tell them about yours."));
		}
		rows.add(new Row(Look.PLAIN, "", List.of(new Button("Turn away from it", LEAVE, "You follow no faith then.", true, true))));
	}

	private void founding(ServerPlayer player, List<Row> rows) {
		List<HistoricalFigure> gods = Faith.choosing(player, living.story());
		if (gods.isEmpty()) return;
		rows.add(Row.of(Look.HEADING, "A faith of your own"));
		boolean here = townToFoundIn(player) != -1;
		for (HistoricalFigure god : gods.subList(0, Math.min(2, gods.size()))) {
			List<Button> ways = Arrays.stream(Tenet.values()).filter(t -> t != Tenet.VEIL).map(t -> new Button(Names.title(t.word()), FOUND + god.id() + ":" + t.name(),
				here ? t.law() : "Go to a town where people live first.", here, true)).toList();
			rows.add(new Row(Look.PLAIN, Names.title(god.name()) + " has chosen you. Found a faith on the way of", ways));
		}
	}

	/** What this player knows of the faiths elsewhere. */
	private void world(ServerPlayer player, List<Row> rows) {
		StoryData.Journal journal = StoryData.of(level).journal(player.getUUID());
		rows.add(Row.of(Look.HEADING, "Prophets"));
		List<Faiths.Prophet> prophets = faiths.prophets().stream().filter(p -> journal.visitedSites().contains(p.site()) || beginningOf(p.figure()).filter(e -> journal.knownEvents().contains(e.id())).isPresent()).toList();
		if (prophets.isEmpty()) rows.add(Row.of(Look.FAINT, "You have heard of none. Ask people for rumors."));
		for (Faiths.Prophet p : prophets) {
			rows.add(Row.of(Look.PLAIN, Names.sentences(nameOf(p.figure(), "someone") + ", for " + nameOf(p.creed()))));
			living.story().place(p.site()).ifPresent(place -> rows.add(Row.of(Look.FAINT, "In " + townName(p.site()) + ", " + Compass.describe(place.centerX() - player.getBlockX(), place.centerZ() - player.getBlockZ()))));
		}
		List<Faiths.HolyWar> wars = faiths.wars();
		if (!wars.isEmpty()) {
			rows.add(Row.of(Look.HEADING, "Holy wars"));
			wars.stream().limit(3).forEach(w -> rows.add(Row.of(Look.BAD, Names.sentences(history().entityName(w.aggressor()) + " against " + history().entityName(w.defender()) + ", for " + nameOf(w.creed())))));
		}
		rows.add(Row.of(Look.HEADING, "Faiths you know"));
		Map<Integer, Integer> temples = new TreeMap<>();
		journal.visitedSites().forEach(site -> { if (living.population().containsKey(site) && faiths.known(site).temple() != -1) temples.merge(faiths.known(site).temple(), 1, Integer::sum); });
		if (temples.isEmpty()) rows.add(Row.of(Look.FAINT, "Visit towns to learn what people believe there."));
		temples.entrySet().stream().filter(e -> faiths.creeds().containsKey(e.getKey())).sorted(Map.Entry.<Integer, Integer>comparingByValue().reversed()).limit(SHOWN).forEach(e -> rows.add(Row.of(Look.PLAIN,
			Names.sentences(nameOf(e.getKey())) + ", " + (e.getValue() == 1 ? "1 temple" : e.getValue() + " temples") + ", the way of " + faiths.creeds().get(e.getKey()).tenet().word())));
	}

	/** Whose temple stands where, as far as this player knows. */
	Borders map(ServerPlayer player) {
		List<Integer> order = faiths.creeds().keySet().stream().sorted().toList();
		return living.story().territory().drawnBy(StoryData.of(level).journal(player.getUUID()).visitedSites(), site -> {
			int creed = living.population().containsKey(site) ? faiths.known(site).temple() : -1;
			return creed == -1 || !faiths.creeds().containsKey(creed) ? Optional.empty() : Optional.of(new Borders.Realm(Names.sentences(nameOf(creed)), Territory.ink(order.indexOf(creed))));
		});
	}

	/** For the commands. Has something happen in the town that the player is in or next to, and says what. */
	String tryOut(ServerPlayer player, String what) {
		if (what.equals("war")) {
			return tell(living.holyWar(), "No ruler wants a holy war right now.");
		}
		StoryLevel.PlacedSite place = living.story().places().stream().filter(p -> living.population().getOrDefault(p.site().id(), 0) > 0 && faiths.towns().containsKey(p.site().id()))
			.min(Comparator.comparingInt(p -> p.distance(player.getBlockX(), player.getBlockZ()))).orElse(null);
		if (place == null) return "Nobody lives here who believes in anything.";
		int site = place.site().id();
		return switch (what) {
			case "prophet" -> tell(living.stirFaith(site, false), "Nobody here hears a god.");
			case "cult" -> living.stirFaith(site, true).isEmpty() ? "No beast is close enough to be feared." : "Something has begun near here that nobody talks about. Try /df faith rite.";
			case "sermon" -> {
				if (faiths.prophetIn(site).isEmpty()) yield "There is no prophet in " + townName(site) + ". Try /df faith prophet.";
				rites.callSermon(site);
				yield "Go to the square of " + townName(site) + ".";
			}
			default -> {
				if (faiths.cultIn(site).isEmpty()) yield "There is no cult in " + townName(site) + ". Try /df faith cult.";
				rites.callRite(site);
				yield "Look for a blue fire outside " + townName(site) + ", to the " + rites.direction(site).orElse("north") + ".";
			}
		};
	}

	private String tell(List<HistoricalEvent> events, String otherwise) {
		Teller teller = new Teller(history());
		return events.stream().filter(e -> !Events.isHidden(e) && e.fields().has(Events.CREED)).findFirst().flatMap(teller::tell).orElse(otherwise);
	}

	/** The same in the chat, for players whose game lacks the page. */
	void print(ServerPlayer player) { Reigns.print(player, view(player), "/df faith "); }
}
