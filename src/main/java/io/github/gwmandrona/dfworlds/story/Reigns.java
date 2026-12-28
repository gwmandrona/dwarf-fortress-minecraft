package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Rulers;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.living.*;
import io.github.gwmandrona.dfworlds.living.Order.Kind;
import io.github.gwmandrona.dfworlds.living.Reign.Holding;
import io.github.gwmandrona.dfworlds.living.Reign.Rate;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.HudView;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import io.github.gwmandrona.dfworlds.ui.RealmView;
import io.github.gwmandrona.dfworlds.ui.RealmView.Button;
import io.github.gwmandrona.dfworlds.ui.RealmView.Look;
import io.github.gwmandrona.dfworlds.ui.RealmView.Row;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.*;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Players who rise to power: what they say to rulers, the page from which they rule, and the news that reaches them there. What comes
 * of it is decided in the history by {@code Lords}.
 */
public final class Reigns {
	/** Starts the id of every reply about it. */
	static final String REPLY = "reign.";
	private static final String ASK = REPLY + "ask", SWEAR = REPLY + "swear", LAND = REPLY + "land", GRANT = REPLY + "grant:", TAKE = REPLY + "take:", HEIR = REPLY + "heir",
		DOWN = REPLY + "down", CROWN = REPLY + "crown:", BACK = REPLY + "back", GIFT = REPLY + "gift";
	/** On the page, besides orders. */
	private static final String EMPTY = "empty", FILL = "fill";
	private static final int DEPOSIT = 50, WITHDRAWAL = 100;
	/** What a people thinks of whoever does this. */
	private static final int DESERTED = -20, DRIVEN_OUT = -30, ACCLAIMED = 20, ATTACKED = -40, WARMONGER = -5, RECONCILED = 20;
	/** What the one who had to step down thinks. */
	private static final int DEPOSED = -80, SUPPORTER = 15;
	private static final int OFFERS = 3, KNOWN_RULERS = 3;
	private static final TalkView.Reply NEVER_MIND = new TalkView.Reply(PersonalTalk.BACK, "Let us talk of something else.");
	/** Orders that need no more than a click. For the others, somebody has to be asked. */
	private static final Set<Kind> BY_DECREE = Set.of(Kind.TAX, Kind.FEAST, Kind.WALL, Kind.RELIEF, Kind.HOUSES, Kind.WAR, Kind.MARCH, Kind.PEACE, Kind.YIELD, Kind.RENOUNCE, Kind.ABDICATE);

	private final LivingWorld living;
	private final ServerLevel level;
	private final ReignData data;
	private Map<String, Estate> estates = Map.of();
	private Map<Integer, String> claims = Map.of();
	/** Peoples whose slayer has not heard yet what that means. */
	private final Set<Integer> untold = new TreeSet<>();

	Reigns(LivingWorld living, ServerLevel level, ReignData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	static void init() {
		RealmPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(RealmPayloads.Ask.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			if (!CreatureModule.isDfLevel(player.level())) return;
			StoryModule.livingOf(player.level()).ifPresent(living -> {
				// What they did a moment ago may have changed everything.
				living.catchUp();
				if (!ask.action().isEmpty()) living.reigns().act(player, ask.action());
				ServerPlayNetworking.send(player, new RealmPayloads.Show(living.reigns().view(player)));
			});
		});
	}

	/** History went on. */
	void changed(List<Estate> now, Map<Integer, String> throneless) {
		Map<String, Estate> byName = new HashMap<>();
		now.forEach(estate -> byName.put(estate.reign().hero(), estate));
		estates = byName;
		throneless.keySet().stream().filter(civ -> !claims.containsKey(civ)).forEach(untold::add);
		claims = throneless;
		untold.retainAll(claims.keySet());
	}

	Optional<Estate> of(ServerPlayer player) { return estates.isEmpty() ? Optional.empty() : Optional.ofNullable(estates.get(Legends.nameOf(player))); }
	int coffers(ServerPlayer player) { return data.coffers(Legends.nameOf(player)); }
	boolean serves(ServerPlayer player, int civ) { return of(player).filter(e -> e.reign().civ() == civ).isPresent(); }

	private History history() { return living.story().history(); }
	private Entity people(int civ) { return living.story().world().entity(civ); }
	private String peopleName(int civ) { return history().entityName(civ); }
	private String townName(int site) { return site < 0 ? "the realm" : history().siteName(site); }
	private String title(Reign reign) { return reign.title(people(reign.civ())); }

	/** The title that a player would have as a ruler, once for each form of it. */
	private String crownTitle(int civ, boolean feminine) { return Reign.title(people(civ), true, 0, feminine); }

	private int renown(ServerPlayer player) { return Legend.of(history(), living.since(), Legends.nameOf(player)).renown(); }

	/** Whoever holds the highest office of a people, or null. */
	private HistoricalFigure rulerOf(int civ) {
		Entity people = people(civ);
		HistoricalFigure ruler = people == null || people.assignments().isEmpty() ? null : living.story().world().figure(people.assignments().getFirst().figureId());
		return ruler == null || !ruler.isAlive() || StoryData.of(level).isGone(ruler.id()) ? null : ruler;
	}

	/** Whoever speaks for a town. */
	private Optional<HistoricalFigure> leaderOf(int site) {
		StoryLevel story = living.story();
		List<HistoricalFigure> here = story.residents().of(site).stream().filter(f -> !StoryData.of(level).isGone(f.id())).toList();
		return Rulers.judge(here, story.residents(), story.year());
	}

	/** The player who rules a people, or an empty string. */
	private String monarchOf(int civ) {
		return estates.values().stream().map(Estate::reign).filter(r -> r.crowned() && r.civ() == civ).map(Reign::hero).findFirst().orElse("");
	}

	private int civilizationOf(int site) {
		return history().site(site).map(s -> Standing.peopleOf(level, s.ownerId() >= 0 ? s.ownerId() : s.civId())).orElse(-1);
	}

	// --- What players say to those in power --------------------------------------------------------------------------

	/** What the player can say to this person about power, if they have any. */
	Optional<TalkView.Reply> reply(ServerPlayer player, HistoricalFigure speaker) {
		if (!living.canGoOn()) return Optional.empty();
		int home = history().homeOf(speaker).map(Site::id).orElse(-1), civ = civilizationOf(home);
		Reign mine = of(player).map(Estate::reign).orElse(null);
		if (civ < 0 || people(civ) == null || mine != null && mine.crowned()) return Optional.empty();
		if (isRuler(speaker, civ)) return Optional.of(new TalkView.Reply(ASK, mine != null && mine.civ() == civ ? "I would speak about my place here." : "I want to serve you."));
		boolean asks = mine != null && mine.civ() == civ && !mine.fiefs().isEmpty() && !mine.fiefs().containsKey(home) && !mine.backers().contains(home);
		return asks && leaderOf(home).filter(speaker::equals).isPresent() ? Optional.of(new TalkView.Reply(ASK, "What do you think of our ruler?")) : Optional.empty();
	}

	private boolean isRuler(HistoricalFigure speaker, int civ) {
		HistoricalFigure ruler = rulerOf(civ);
		return ruler != null && ruler.id() == speaker.id();
	}

	/** Null if this person has nothing to say about it. The id comes from the client, so nothing about it is certain. */
	Answer answer(ServerPlayer player, HistoricalFigure speaker, int home, String id) {
		if (reply(player, speaker).isEmpty()) return null;
		int civ = civilizationOf(home);
		return isRuler(speaker, civ) ? audience(player, speaker, civ, id) : intrigue(player, speaker, civ, home, id);
	}

	private Answer audience(ServerPlayer player, HistoricalFigure ruler, int civ, String id) {
		Estate estate = of(player).orElse(null);
		int standing = Standing.of(player, civ);
		if (estate == null) {
			if (standing < Favor.SERVICE) return new Answer("I take only those into my service whom my people trust. Help them, and come back.", null);
			if (!id.equals(SWEAR)) {
				return new Answer("My people speak well of you. Swear to serve me, and you are a thane from this day on. Those who serve well are given land, and nobody can serve two rulers.",
					List.of(new TalkView.Reply(SWEAR, "I swear it."), NEVER_MIND));
			}
			order(player, Order.of(Kind.SWEAR, civ));
			Society.befriend(player, ruler.id(), 10, "You swore to serve me.");
			return new Answer("Then rise, Thane " + Legends.nameOf(player) + ". Do great deeds, and ask me for land when people speak of them.", null);
		}
		Reign reign = estate.reign();
		if (reign.civ() != civ) return new Answer("You serve " + peopleName(reign.civ()) + ". Nobody can serve two rulers. Leave them first, if that is what you want.", null);
		if (id.equals(LAND)) return land(player, estate, standing);
		if (id.startsWith(GRANT) || id.startsWith(TAKE)) return grant(player, estate, standing, id);
		if (id.equals(HEIR)) return heir(player, estate, ruler, standing);
		if (id.equals(DOWN) || id.startsWith(CROWN)) return stepDown(player, estate, ruler, id);
		List<TalkView.Reply> replies = new ArrayList<>();
		if (reign.fiefs().size() < Reign.MOST_FIEFS) replies.add(new TalkView.Reply(LAND, reign.fiefs().isEmpty() ? "Give me land to hold." : "Give me more land."));
		if (!reign.heir()) replies.add(new TalkView.Reply(HEIR, "Who will rule after you?"));
		if (!reign.fiefs().isEmpty()) replies.add(new TalkView.Reply(DOWN, "Step down. The throne is mine."));
		replies.add(NEVER_MIND);
		return new Answer("What is it, " + Names.title(title(reign)) + "?" + (reign.heir() ? " Have patience. It will all be yours one day." : ""), replies);
	}

	private Answer land(ServerPlayer player, Estate estate, int standing) {
		String against = Favor.againstLand(estate.reign().fiefs().size(), standing, renown(player));
		if (!against.isEmpty()) return new Answer(against, List.of(NEVER_MIND));
		if (estate.free().isEmpty()) return new Answer("There is no town left that I could give you.", List.of(NEVER_MIND));
		List<TalkView.Reply> replies = new ArrayList<>();
		for (int town : estate.free().subList(0, Math.min(OFFERS, estate.free().size()))) {
			replies.add(new TalkView.Reply(GRANT + town, "Give me " + townName(town) + ". (" + living.population().getOrDefault(town, 0) + " people)"));
		}
		replies.add(NEVER_MIND);
		return new Answer("You have earned it. Which town shall be yours? Its people will pay you taxes, and look to you when they are in need.", replies);
	}

	private Answer grant(ServerPlayer player, Estate estate, int standing, String id) {
		String[] parts = id.substring(id.indexOf(':') + 1).split(":");
		int town = Fields.parseInt(parts[0]), fiefs = estate.reign().fiefs().size();
		if (!estate.free().contains(town) || !Favor.againstLand(fiefs, standing, renown(player)).isEmpty()) return land(player, estate, standing);
		if (id.startsWith(GRANT)) {
			return new Answer(Names.sentences(townName(town)) + ", then. How shall they call you?", List.of(
				new TalkView.Reply(TAKE + town + ":" + Order.FEMININE, "Call me " + Reign.title(people(estate.reign().civ()), false, fiefs + 1, true) + "."),
				new TalkView.Reply(TAKE + town + ":" + Order.MASCULINE, "Call me " + Reign.title(people(estate.reign().civ()), false, fiefs + 1, false) + "."), NEVER_MIND));
		}
		boolean feminine = parts.length > 1 && parts[1].equals(Order.FEMININE);
		if (order(player, new Order(Kind.GRANT, town, feminine ? Order.FEMININE : Order.MASCULINE)).isEmpty()) return new Answer("That town is not mine to give any more.", null);
		return new Answer("So be it, " + Names.title(title(of(player).orElseThrow().reign())) + " " + Legends.nameOf(player) + ". Rule " + townName(town)
			+ " well. You find your land in your journal, under Realm.", null);
	}

	private Answer heir(ServerPlayer player, Estate estate, HistoricalFigure ruler, int standing) {
		boolean child = ruler.figureLinks().stream().filter(l -> l.type().equals("child")).map(l -> living.story().world().figure(l.figureId())).anyMatch(f -> f != null && f.isAlive());
		if (estate.reign().fiefs().size() < Favor.HEIR_FIEFS || standing < Favor.HEIR) {
			return new Answer((child ? "My own blood. " : "I have not decided. ") + "Whoever sits here must have ruled more than one town, and the people must love them.", List.of(NEVER_MIND));
		}
		if (child && standing < Favor.OWN_CHILD) return new Answer("I have a child of my own. It would take more than you have done for me to put you before them.", List.of(NEVER_MIND));
		order(player, Order.of(Kind.HEIR, -1));
		return new Answer("You. I have thought about it for a long time, and there is nobody better. When I am gone, the throne is yours.", null);
	}

	private Answer stepDown(ServerPlayer player, Estate estate, HistoricalFigure ruler, String id) {
		int civ = estate.reign().civ();
		if (estate.backing() < estate.needed()) {
			return new Answer("You and whose army? " + count(estate.backing(), "town stands", "towns stand") + " behind you, and it takes " + estate.needed() + " to frighten me.", List.of(NEVER_MIND));
		}
		if (id.equals(DOWN)) {
			return new Answer("So it has come to this. My own towns, behind my back. If I give you the crown, I will not forget it, and neither will our neighbours.", crowns(civ));
		}
		boolean feminine = id.equals(CROWN + Order.FEMININE);
		if (order(player, new Order(Kind.CROWN, civ, feminine ? Order.FEMININE : Order.MASCULINE)).isEmpty()) return new Answer("Not while I live.", null);
		Society.befriend(player, ruler.id(), DEPOSED, "You took my throne.");
		return new Answer("Then take it, " + Names.title(crownTitle(civ, feminine)) + " " + Legends.nameOf(player) + ". May it weigh on you as it did on me.", List.of());
	}

	private List<TalkView.Reply> crowns(int civ) {
		List<TalkView.Reply> replies = new ArrayList<>();
		String her = crownTitle(civ, true), his = crownTitle(civ, false);
		if (!her.equals(his)) replies.add(new TalkView.Reply(CROWN + Order.FEMININE, "Give it to me. I am " + her + " now."));
		replies.add(new TalkView.Reply(CROWN + Order.MASCULINE, "Give it to me. I am " + his + " now."));
		replies.add(NEVER_MIND);
		return replies;
	}

	/** Whoever leads a town, behind their ruler's back. */
	private Answer intrigue(ServerPlayer player, HistoricalFigure leader, int civ, int town, String id) {
		int standing = Standing.of(player, civ), credit = Legend.of(history(), living.since(), Legends.nameOf(player)).credit().getOrDefault(town, 0);
		double persuasion = PlayerSkills.of(player).bonus(Skill.PERSUADER) / Skill.PERSUADER.bonus(SkillLevels.LEGENDARY);
		HistoricalFigure ruler = rulerOf(civ);
		String name = ruler == null ? "whoever comes next" : Names.title(ruler.name());
		boolean pays = id.equals(GIFT) && Favor.support(credit, standing, persuasion, true) >= Favor.BACKING && Money.take(player, Coins.silver(Favor.GIFT_COST));
		int support = Favor.support(credit, standing, persuasion, pays);
		if (!id.equals(BACK) && !id.equals(GIFT)) {
			return new Answer(support >= Favor.BACKING ? "Between us? I have seen better. I have seen you, for one." : "I serve " + name + ", as my people do. Why do you ask?",
				List.of(new TalkView.Reply(BACK, "Would you stand behind me?"), NEVER_MIND));
		}
		if (support >= Favor.BACKING) {
			order(player, Order.of(Kind.BACK, town));
			Society.befriend(player, leader.id(), SUPPORTER, "We want the same thing.");
			Estate estate = of(player).orElseThrow();
			return new Answer("When the day comes, " + townName(town) + " stands behind you. " + (estate.backing() >= estate.needed() ? "I hear that others do, too. Go to " + name + ", and say it."
				: "That makes " + estate.backing() + " of the " + estate.needed() + " towns you will need."), null);
		}
		if (Favor.support(credit, standing, persuasion, true) >= Favor.BACKING) {
			return new Answer((id.equals(GIFT) ? "You do not have that much. " : "") + "That is dangerous talk, and I have a family to feed. " + Coins.silverWords(Favor.GIFT_COST) + " would help me sleep.",
				List.of(new TalkView.Reply(GIFT, "Here. (" + Coins.silverWords(Favor.GIFT_COST) + ")"), NEVER_MIND));
		}
		return new Answer(credit <= 0 ? "Why should I? You have done nothing for " + townName(town) + ". Fight for it, or help it when it is in need." : "Not yet. We are grateful to you, but this could cost us our heads. Do more for my people.",
			List.of(NEVER_MIND));
	}

	/** What people say to those they pay taxes to. */
	Optional<String> gossip(ServerPlayer player, HistoricalFigure speaker, int home) {
		Estate estate = of(player).orElse(null);
		if (estate == null || (Society.day(level) + speaker.id()) % 2 != 0) return Optional.empty();
		Reign reign = estate.reign();
		boolean own = reign.fiefs().containsKey(home);
		if (!own && !(reign.crowned() && civilizationOf(home) == reign.civ())) return Optional.empty();
		Holding holding = own ? reign.fiefs().get(home) : reign.realm();
		String you = Names.title(title(reign));
		if (living.shortageAt(home).isPresent()) return Optional.of("We have not enough of what we need, " + you + ". Could you not do something about it?");
		return Optional.of(holding.loyalty() < Holding.UNREST ? (holding.rate().loyalty() < 0 ? "Your tax collectors took what we had put aside for winter. People are talking, " + you + "."
			: "I say nothing, " + you + ". Others say a lot.") : holding.loyalty() < 50 ? "It could be worse, " + you + ". It could be better, too."
			: holding.loyalty() < 75 ? "You are welcome among us, " + you + "." : "We drink to your health every evening, " + you + ".");
	}

	// --- Orders ------------------------------------------------------------------------------------------------------

	/** What was settled in a talk. The player was there, so they know of it. Gives what happened, which is nothing if it makes no sense any more. */
	private List<HistoricalEvent> order(ServerPlayer player, Order order) {
		List<HistoricalEvent> events = carryOut(player, order);
		events.stream().filter(e -> !Events.isHidden(e)).forEach(e -> know(player, e));
		return events;
	}

	/** Writes it into history, and sees to what follows from it here. */
	private List<HistoricalEvent> carryOut(ServerPlayer player, Order order) {
		int civ = of(player).map(e -> e.reign().civ()).orElse(order.target());
		List<HistoricalEvent> events = living.rule(Legends.nameOf(player), order);
		if (events.stream().noneMatch(e -> Legends.nameOf(player).equals(e.fields().get(Events.PLAYER)))) return List.of();
		for (HistoricalEvent event : events) {
			switch (event.type()) {
				case Events.CROWNED -> Standing.change(player, civ, ACCLAIMED);
				case Events.SERVICE_OVER -> Standing.change(player, civ, DESERTED);
				case Events.WAR -> {
					int enemy = event.fields().getInt("defender_ent_id");
					Standing.change(player, enemy, ATTACKED);
					// Nobody likes a neighbour who starts wars.
					living.story().world().entities().stream().filter(e -> e.type().equals("civilization") && e.id() != civ && e.id() != enemy && living.story().world().sites().stream()
						.anyMatch(s -> s.civId() == e.id())).forEach(e -> Standing.change(player, e.id(), WARMONGER));
				}
				case Events.PEACE -> Standing.change(player, event.fields().getInt("source"), RECONCILED);
				case Events.MARCHED -> living.armies().lead(event.id(), player);
				default -> { }
			}
		}
		return events;
	}

	/** Something that the player clicked on their page, or typed. */
	void act(ServerPlayer player, String action) {
		if (action.equals(EMPTY) || action.equals(FILL)) {
			handle(player, action.equals(FILL));
			return;
		}
		Order order = Order.read(action).orElse(null);
		if (order != null && order.kind() == Kind.CROWN && Legends.nameOf(player).equals(claims.get(order.target()))) {
			sitDown(player, order);
			return;
		}
		if (order == null || !BY_DECREE.contains(order.kind()) || of(player).isEmpty()) {
			tell(player, "There is nothing like that to order. Type /df realm to see what you can do.", ChatFormatting.GRAY);
			return;
		}
		int cost = order.kind().cost(), coffers = coffers(player);
		if (coffers < cost) {
			tell(player, "That takes " + Coins.silverWords(cost) + ", and there is " + Coins.silverWords(coffers) + " in your coffers.", ChatFormatting.RED);
			return;
		}
		List<HistoricalEvent> events = carryOut(player, order);
		if (events.isEmpty()) {
			tell(player, "That cannot be done now.", ChatFormatting.GRAY);
			return;
		}
		if (cost > 0) data.add(Legends.nameOf(player), -cost);
		Teller teller = new Teller(history());
		events.stream().filter(e -> !isKnown(player, e)).forEach(e -> teller.tell(e).ifPresent(line -> {
			tell(player, line, ChatFormatting.GOLD);
			know(player, e);
		}));
	}

	private void sitDown(ServerPlayer player, Order order) {
		if (order(player, order).isEmpty()) {
			tell(player, "You serve another people. Leave them first.", ChatFormatting.GRAY);
			return;
		}
		// Goblins respect nothing more.
		Standing.change(player, order.target(), Math.max(0, 70 - Standing.of(player, order.target())));
		tell(player, "Nobody dares to say a word. You rule " + peopleName(order.target()) + " now.", ChatFormatting.GOLD);
	}

	/** Moves money between the coffers and the player. */
	private void handle(ServerPlayer player, boolean fill) {
		if (!hasTreasurer(player)) {
			tell(player, "Your coffers are in your own towns.", ChatFormatting.GRAY);
			return;
		}
		String name = Legends.nameOf(player);
		int amount = fill ? carried(player) : Math.min(WITHDRAWAL, data.coffers(name));
		if (amount <= 0 || fill && !Money.take(player, Coins.silver(amount))) return;
		data.add(name, fill ? amount : -amount);
		if (!fill) Money.give(player, Coins.silver(amount));
	}

	/** As much silver as goes into the coffers at once. */
	private static int carried(ServerPlayer player) { return Math.min(DEPOSIT, Money.of(player) / Coins.silver(1)); }

	/** Whoever lost everything finds their money anywhere. */
	private boolean hasTreasurer(ServerPlayer player) {
		return of(player).map(estate -> living.story().placeAt(player.getBlockX(), player.getBlockZ()).filter(place -> estate.towns().stream().anyMatch(t -> t.site() == place.site().id())).isPresent()
			|| estate.towns().isEmpty()).orElse(true);
	}

	// --- News --------------------------------------------------------------------------------------------------------

	/** Something was written into history. Rulers hear of what touches them, wherever they are. */
	void concluded(List<HistoricalEvent> events) {
		if (events.stream().allMatch(e -> e.isType(Events.MOVED))) return;
		Teller teller = new Teller(history());
		for (HistoricalEvent e : events) {
			String hero = e.fields().has(Events.PLAYER) ? e.fields().get(Events.PLAYER) : "";
			switch (e.type()) {
				case Events.TAXED -> {
					int paid = e.fields().getInt("land") + e.fields().getInt("crown");
					data.add(hero, paid);
					named(hero).ifPresent(p -> tell(p, "Your tax collectors bring " + Coins.silverWords(paid) + ". There is " + Coins.silverWords(data.coffers(hero)) + " in your coffers.", ChatFormatting.GREEN));
				}
				case Events.LAND_LOST, Events.DETHRONED, Events.SERVICE_OVER -> {
					String cause = e.fields().get(Events.CAUSE);
					if ("died".equals(cause) || "retired".equals(cause)) data.forget(hero);
					if ("revolt".equals(cause)) named(hero).ifPresent(p -> {
						inform(p, e, teller, ChatFormatting.RED);
						Standing.change(p, e.fields().getInt("civ_id"), DRIVEN_OUT);
					});
				}
				case Events.UNREST -> named(e.fields().get("lord")).ifPresent(p -> {
					inform(p, e, teller, ChatFormatting.RED);
					tell(p, "Lower the taxes or do something for them, or they will drive you out.", ChatFormatting.GRAY);
				});
				case Events.PEACE_OFFERED -> named(hero).ifPresent(p -> inform(p, e, teller, ChatFormatting.GOLD));
				case Events.CROWNED -> {
					if ("heir".equals(e.fields().get("how"))) named(hero).ifPresent(p -> {
						inform(p, e, teller, ChatFormatting.GOLD);
						Standing.change(p, e.fields().getInt("civ_id"), ACCLAIMED);
					});
				}
				case Events.WAR, Events.MARCHED, Events.BATTLE, Events.TURNED_BACK, Events.ATTACKED, Events.PLUNDERED, Events.SEIZED, "destroyed site" -> {
					if (hero.isEmpty()) concerned(e).forEach(p -> inform(p, e, teller, ChatFormatting.GOLD));
				}
				default -> { }
			}
		}
		untold.removeIf(civ -> named(claims.get(civ)).map(p -> {
			tell(p, "You slew the ruler of " + peopleName(civ) + ". Goblins follow whoever is strongest: their throne is yours if you want it. Open your journal and click Realm, or type /df realm.", ChatFormatting.GOLD);
			return true;
		}).isPresent());
	}

	/** Players whose realm or land an event of war is about. */
	private List<ServerPlayer> concerned(HistoricalEvent e) {
		Set<Integer> sides = new HashSet<>(List.of(e.fields().getInt("attacker_civ_id"), e.fields().getInt("defender_civ_id"), e.fields().getInt("aggressor_ent_id"), e.fields().getInt("defender_ent_id")));
		int site = e.fields().getInt("site_id");
		return List.copyOf(level.players()).stream().filter(p -> of(p).map(Estate::reign).filter(r -> r.crowned() && sides.contains(r.civ()) || r.fiefs().containsKey(site)).isPresent()).toList();
	}

	private Optional<ServerPlayer> named(String hero) { return level.players().stream().filter(p -> Legends.nameOf(p).equals(hero)).findFirst(); }

	private boolean isKnown(ServerPlayer player, HistoricalEvent event) { return StoryData.of(level).journal(player.getUUID()).knownEvents().contains(event.id()); }

	private void know(ServerPlayer player, HistoricalEvent event) {
		StoryData.of(level).journal(player.getUUID()).knownEvents().add(event.id());
		StoryData.of(level).setDirty();
	}

	private void inform(ServerPlayer player, HistoricalEvent event, Teller teller, ChatFormatting color) {
		if (isKnown(player, event)) return;
		teller.tell(event).ifPresent(line -> tell(player, "A messenger finds you. " + line, color));
		know(player, event);
	}

	private static void tell(ServerPlayer player, String words, ChatFormatting color) { player.sendSystemMessage(Component.literal(words).withStyle(color)); }

	/** For the screen during play: what cannot wait. */
	List<HudView.Condition> cares(ServerPlayer player) {
		Estate estate = of(player).orElse(null);
		if (estate == null) return List.of();
		Reign reign = estate.reign();
		List<HudView.Condition> cares = new ArrayList<>();
		living.campaigns().stream().filter(c -> reign.crowned() ? c.defenderId() == reign.civ() : reign.fiefs().containsKey(c.targetId())).findFirst()
			.ifPresent(c -> cares.add(new HudView.Condition("Your land is under threat", "An army marches on " + townName(c.targetId()), HudView.Mood.BAD)));
		Stream.concat(reign.crowned() ? Stream.of(Map.entry(-1, reign.realm())) : Stream.of(), reign.fiefs().entrySet().stream()).filter(h -> h.getValue().loyalty() < Holding.UNREST)
			.min(Comparator.comparingInt(h -> h.getValue().loyalty())).ifPresent(h -> cares.add(new HudView.Condition("Unrest", Names.sentences(townName(h.getKey())) + " is " + h.getValue().mood(), HudView.Mood.BAD)));
		estate.foes().stream().filter(Estate.Foe::offers).findFirst()
			.ifPresent(foe -> cares.add(new HudView.Condition("Envoys wait for you", Names.sentences(peopleName(foe.civ())) + " want peace", HudView.Mood.NOTABLE)));
		return cares;
	}

	String holds(ServerPlayer player, int site) {
		return of(player).map(e -> e.reign().fiefs().containsKey(site) ? "Your own town" : e.reign().crowned() && e.towns().stream().anyMatch(t -> t.site() == site) ? "Your realm" : "").orElse("");
	}

	// --- The page ----------------------------------------------------------------------------------------------------

	RealmView view(ServerPlayer player) {
		List<Row> rows = new ArrayList<>(), towns = new ArrayList<>();
		if (!living.canGoOn()) {
			rows.add(Row.of(Look.HEADING, "Your realm"));
			rows.add(Row.of(Look.PLAIN, "This export does not say who holds each town, so nobody can rise to power here."));
			return new RealmView(rows, towns);
		}
		Estate estate = of(player).orElse(null);
		claims.forEach((civ, slayer) -> {
			if (!slayer.equals(Legends.nameOf(player))) return;
			rows.add(Row.of(Look.HEADING, "An empty throne"));
			rows.add(new Row(Look.PLAIN, "You slew the ruler of " + peopleName(civ) + ". They will follow you, if you do not wait too long.", claim(civ, estate)));
		});
		if (estate == null) beginning(player, rows, towns);
		else {
			about(player, estate, rows);
			if (estate.reign().crowned()) realm(estate, rows);
			else hopes(estate, rows);
			estate.towns().forEach(town -> town(player, estate, town, towns));
			if (estate.towns().isEmpty()) {
				towns.add(Row.of(Look.HEADING, "Land"));
				towns.add(Row.of(Look.PLAIN, "You hold no town yet. Do deeds that people speak of, and ask your ruler for land."));
				towns.add(Row.of(Look.FAINT, "A town pays you taxes every season. In return, its people expect help when they are in need."));
			}
		}
		return new RealmView(List.copyOf(rows), List.copyOf(towns));
	}

	private List<Button> claim(int civ, Estate estate) {
		boolean free = estate == null || estate.reign().civ() == civ;
		String her = crownTitle(civ, true), his = crownTitle(civ, false), hint = free ? "You rule them from now on." : "Leave the service of " + peopleName(estate.reign().civ()) + " first.";
		List<Button> buttons = new ArrayList<>();
		if (!her.equals(his)) buttons.add(new Button("Be their " + her, new Order(Kind.CROWN, civ, Order.FEMININE).write(), hint, free, false));
		buttons.add(new Button("Be their " + his, new Order(Kind.CROWN, civ, Order.MASCULINE).write(), hint, free, false));
		return buttons;
	}

	/** For those who are nobody yet: how to become somebody. */
	private void beginning(ServerPlayer player, List<Row> rows, List<Row> towns) {
		rows.add(Row.of(Look.HEADING, "Your realm"));
		rows.add(Row.of(Look.PLAIN, "You serve nobody, and nobody serves you."));
		rows.add(Row.of(Look.FAINT, "Earn the respect of a people, and tell their ruler that you want to serve them. You become a thane, then a lord with towns of your own."));
		rows.add(Row.of(Look.FAINT, "The leaders of enough towns can put you on the throne. A ruler who trusts you can name you as their heir. And goblins follow whoever slays their ruler."));
		purse(player, rows);
		towns.add(Row.of(Look.HEADING, "Rulers"));
		record Known(int civ, HistoricalFigure ruler, int standing) {}
		Set<Integer> civs = new TreeSet<>();
		living.story().world().sites().forEach(s -> { if (living.population().containsKey(s.id())) civs.add(civilizationOf(s.id())); });
		List<Known> known = civs.stream().filter(civ -> rulerOf(civ) != null && !Beasts.isBeast(rulerOf(civ))).map(civ -> new Known(civ, rulerOf(civ), Standing.of(player, civ)))
			.sorted(Comparator.comparingInt((Known k) -> -k.standing())).limit(KNOWN_RULERS).toList();
		if (known.isEmpty()) towns.add(Row.of(Look.FAINT, "You know of nobody who rules here."));
		for (Known each : known) {
			towns.add(Row.of(Look.PLAIN, Rulers.name(history(), each.ruler()) + ", who rules " + peopleName(each.civ())));
			towns.add(Row.of(each.standing() >= Favor.SERVICE ? Look.GOOD : Look.FAINT, each.standing() >= Favor.SERVICE ? "Would take you into service" + home(each.ruler())
				: "Does not trust you enough yet"));
		}
	}

	private String home(HistoricalFigure figure) { return history().homeOf(figure).map(s -> ", in " + townName(s.id())).orElse(""); }

	private void purse(ServerPlayer player, List<Row> rows) {
		int coffers = coffers(player);
		if (coffers == 0 && of(player).isEmpty()) return;
		boolean here = hasTreasurer(player);
		String away = "Go to one of your towns.";
		int carried = carried(player);
		rows.add(new Row(Look.PLAIN, "Coffers: " + Coins.silverWords(coffers), List.of(
			new Button("Take", EMPTY, here ? "Take up to " + Coins.silverWords(WITHDRAWAL) + "." : away, here && coffers > 0, false),
			new Button(carried == 0 ? "Put in" : "Put in " + carried + " silver", FILL, here ? "From your purse." : away, here && carried > 0, false))));
	}

	private void about(ServerPlayer player, Estate estate, List<Row> rows) {
		Reign reign = estate.reign();
		rows.add(Row.of(Look.HEADING, Names.title(title(reign)) + " " + Legends.nameOf(player)));
		rows.add(Row.of(Look.FAINT, (reign.crowned() ? "Ruler of " : "In the service of ") + peopleName(reign.civ())));
		purse(player, rows);
		int due = estate.landTax() + estate.crownTax();
		if (!estate.towns().isEmpty()) rows.add(Row.of(Look.FAINT, "Taxes next season: " + Coins.silverWords(due)));
	}

	private void hopes(Estate estate, List<Row> rows) {
		Reign reign = estate.reign();
		rows.add(Row.of(Look.HEADING, "The throne"));
		HistoricalFigure ruler = rulerOf(reign.civ());
		String monarch = monarchOf(reign.civ());
		rows.add(Row.of(Look.PLAIN, !monarch.isEmpty() ? monarch + " sits on it." : ruler == null ? "Nobody sits on it now." : Rulers.name(history(), ruler) + " sits on it" + home(ruler) + "."));
		if (reign.heir()) rows.add(Row.of(Look.GOOD, "It will be yours after them."));
		boolean enough = estate.backing() >= estate.needed() && !reign.fiefs().isEmpty();
		if (monarch.isEmpty()) {
			rows.add(Row.of(enough ? Look.GOOD : Look.PLAIN, count(estate.backing(), "town stands", "towns stand") + " behind you, of the " + estate.needed() + " it takes."));
			rows.add(Row.of(Look.FAINT, enough ? "Go to your ruler, and tell them to step down." : reign.fiefs().isEmpty() ? "Only somebody with land can hope for more."
				: "Your own towns do. Ask the leaders of others what they think of your ruler."));
		}
		rows.add(new Row(Look.PLAIN, "", List.of(new Button("Leave their service", Order.of(Kind.RENOUNCE, -1).write(), "You lose your title and your land, and they will not like it.", true, true))));
	}

	private void realm(Estate estate, List<Row> rows) {
		Reign reign = estate.reign();
		rows.add(Row.of(Look.HEADING, "The realm"));
		holding(-1, reign.realm(), rows, List.of());
		rows.add(Row.of(Look.HEADING, "War and peace"));
		if (estate.foes().isEmpty()) rows.add(Row.of(Look.FAINT, "You are at peace with everyone."));
		for (Estate.Foe foe : estate.foes()) {
			rows.add(new Row(foe.offers() ? Look.GOOD : Look.BAD, foe.offers() ? Names.sentences(peopleName(foe.civ())) + " ask for peace" : "At war with " + peopleName(foe.civ()),
				List.of(new Button(foe.offers() ? "Make peace" : "Ask for peace", Order.of(Kind.PEACE, foe.civ()).write(),
					foe.offers() ? "The war ends at once." : foe.asked() ? "You have asked them this season." : "They may agree. The weak and the weary do so sooner.", foe.offers() || !foe.asked(), false))));
			if (foe.marching()) rows.add(Row.of(Look.PLAIN, march(reign.civ(), foe.civ())));
			for (int target : foe.targets()) {
				rows.add(new Row(Look.FAINT, townName(target) + ", " + living.population().getOrDefault(target, 0) + " people", List.of(new Button("March (" + Kind.MARCH.cost() + ")",
					Order.of(Kind.MARCH, target).write(), "An army sets out against them, for " + Coins.silverWords(Kind.MARCH.cost()) + ". Go with it if you can.", true, false))));
			}
		}
		for (int civ : estate.others()) {
			rows.add(new Row(Look.PLAIN, Names.sentences(peopleName(civ)), List.of(new Button("Declare war", Order.of(Kind.WAR, civ).write(),
				"Your people like it little, and your other neighbours like it less.", true, true))));
		}
		rows.add(new Row(Look.PLAIN, "", List.of(new Button("Give up the throne", Order.of(Kind.ABDICATE, -1).write(), "You lose your title and all your land.", true, true))));
	}

	private String march(int ours, int theirs) {
		return living.campaigns().stream().filter(c -> c.isBetween(ours, theirs)).findFirst()
			.map(c -> (c.attackerId() == ours ? "Your army marches on " : "Their army marches on ") + townName(c.targetId()) + ".").orElse("An army is on its way.");
	}

	/** Taxes and mood, and whatever else can be ordered there. */
	private void holding(int site, Holding holding, List<Row> rows, List<Button> more) {
		Rate[] rates = Rate.values();
		int now = holding.rate().ordinal();
		Button less = rate("Less", site, rates[Math.max(0, now - 1)], now > 0), higher = rate("More", site, rates[Math.min(rates.length - 1, now + 1)], now < rates.length - 1);
		rows.add(new Row(Look.PLAIN, Names.sentences(holding.rate().word()) + " taxes", List.of(less, higher)));
		rows.add(new Row(holding.loyalty() < Holding.UNREST ? Look.BAD : holding.loyalty() >= 75 ? Look.GOOD : Look.FAINT, "Loyalty: " + holding.loyalty() + " (" + holding.mood() + ")", more));
	}

	private static Button rate(String label, int site, Rate rate, boolean possible) {
		String effect = switch (rate) {
			case NONE -> "No taxes at all. People will love you.";
			case LOW -> "Low taxes bring half as much, and people like it.";
			case USUAL -> "What everyone asks.";
			case HIGH -> "High taxes bring half as much again. People grumble.";
			case CRUSHING -> "Crushing taxes bring more than twice as much. It will not go well for long.";
		};
		return new Button(label, new Order(Kind.TAX, site, rate.name()).write(), possible ? effect : "It cannot go any further.", possible, false);
	}

	private void town(ServerPlayer player, Estate estate, Estate.Town town, List<Row> rows) {
		int coffers = coffers(player);
		rows.add(Row.of(Look.HEADING, Names.title(living.story().world().site(town.site()).name())));
		rows.add(Row.of(Look.FAINT, town.people() + " people" + (living.shortageAt(town.site()).map(s -> ", short of " + s.ware().word()).orElse(""))));
		List<Button> gifts = new ArrayList<>();
		gift(gifts, town, Kind.FEAST, "Feast", "Food and music for everyone. They will like you better.", coffers);
		gift(gifts, town, Kind.RELIEF, "Relief", "Buys what the town lacks, wherever it is to be had.", coffers);
		gift(gifts, town, Kind.HOUSES, "Houses", "Builders come, and newcomers after them.", coffers);
		gift(gifts, town, Kind.WALL, "Wall", "A wall around the town, against the next attack.", coffers);
		if (town.own()) {
			gifts.add(new Button("Give back", Order.of(Kind.YIELD, town.site()).write(), "Somebody else will hold this town.", true, true));
			holding(town.site(), estate.reign().fiefs().get(town.site()), rows, gifts);
		} else {
			rows.add(new Row(Look.PLAIN, "", gifts));
		}
	}

	/** Relief is only on offer where something is short, so that the page stays short too. */
	private static void gift(List<Button> gifts, Estate.Town town, Kind kind, String label, String what, int coffers) {
		String problem = town.problems().getOrDefault(kind, "");
		if (kind == Kind.RELIEF && !problem.isEmpty()) return;
		boolean poor = problem.isEmpty() && coffers < kind.cost();
		gifts.add(new Button(label + " (" + kind.cost() + " silver)", Order.of(kind, town.site()).write(), !problem.isEmpty() ? problem : poor ? "It takes " + Coins.silverWords(kind.cost()) + " from your coffers." : what,
			problem.isEmpty() && !poor, false));
	}

	private static String count(int number, String one, String many) { return (number == 0 ? "No" : number) + " " + (number == 1 ? one : many); }

	/** The same in the chat, for players whose game lacks the page. */
	void print(ServerPlayer player) { print(player, view(player), "/df realm "); }

	/** @param start what to put before the action of a button */
	static void print(ServerPlayer player, RealmView view, String start) {
		Stream.concat(view.rows().stream(), view.towns().stream()).forEach(row -> {
			MutableComponent line = Component.literal(row.text()).withStyle(switch (row.look()) {
				case HEADING -> ChatFormatting.GOLD;
				case PLAIN -> ChatFormatting.WHITE;
				case FAINT -> ChatFormatting.GRAY;
				case GOOD -> ChatFormatting.GREEN;
				case BAD -> ChatFormatting.RED;
			});
			for (Button button : row.buttons()) {
				if (!button.enabled()) continue;
				String command = start + button.action();
				line.append(Component.literal(" [" + button.label() + "]").withStyle(style -> style.withColor(ChatFormatting.AQUA).withHoverEvent(new HoverEvent.ShowText(Component.literal(button.hint())))
					// What cannot be undone has to be sent by hand.
					.withClickEvent(button.grave() ? new ClickEvent.SuggestCommand(command) : new ClickEvent.RunCommand(command))));
			}
			player.sendSystemMessage(line);
		});
	}

	/** For trying it out: gives the player the nearest town of the people they are with, or their throne. */
	boolean raise(ServerPlayer player, boolean throne) {
		int here = living.story().placeAt(player.getBlockX(), player.getBlockZ()).map(p -> p.site().id()).orElse(-1), civ = civilizationOf(here);
		if (civ < 0) return false;
		if (of(player).isEmpty()) order(player, Order.of(Kind.SWEAR, civ));
		Estate estate = of(player).filter(e -> e.reign().civ() == civ && !e.reign().crowned()).orElse(null);
		if (estate == null) return false;
		if (!throne || estate.reign().fiefs().isEmpty()) {
			int town = estate.free().contains(here) ? here : estate.free().isEmpty() ? -1 : estate.free().getFirst();
			if (order(player, new Order(Kind.GRANT, town, estate.reign().feminine() ? Order.FEMININE : Order.MASCULINE)).isEmpty() && !throne) return false;
		}
		if (!throne) return true;
		for (int town : of(player).orElseThrow().free()) {
			if (of(player).orElseThrow().backing() < estate.needed()) order(player, Order.of(Kind.BACK, town));
		}
		return !order(player, new Order(Kind.CROWN, civ, Order.MASCULINE)).isEmpty();
	}
}
