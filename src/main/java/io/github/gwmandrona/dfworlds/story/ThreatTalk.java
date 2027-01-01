package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Answer;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.doom.Defiance;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.doom.Goods;
import io.github.gwmandrona.dfworlds.doom.Truth;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What people in towns say about the great threat of their world, and what they do about it. */
final class ThreatTalk {
	static final String REPLY = "doom.";
	static final String ASK = REPLY + "ask";
	private static final String LORE = REPLY + "lore", HOLDS = REPLY + "holds", READY = REPLY + "ready", GIVE = REPLY + "give", PACT = REPLY + "pact", TOKEN = REPLY + "token", MAKE = REPLY + "make", MARCH = REPLY + "march", GO = REPLY + "go";

	private ThreatTalk() {}

	/** The way into all of this, in place of an old story. */
	static List<TalkView.Reply> with(Threat threat, List<TalkView.Reply> replies, String story, String faith) {
		if (threat == null || threat.doom() == null) return replies;
		String instead = replies.stream().anyMatch(r -> r.id().equals(story)) ? story : replies.stream().anyMatch(r -> r.id().equals(faith)) ? faith : null;
		if (instead == null) return replies;
		return replies.stream().map(r -> r.id().equals(instead) ? new TalkView.Reply(ASK, "What do you know of " + threat.doom().title() + "?") : r).toList();
	}

	/** What they say to one of these replies, or null if it has lost its meaning. */
	static Answer answer(Threat threat, ServerPlayer player, HistoricalFigure speaker, int home, String id) {
		Doom doom = threat.doom();
		if (doom == null) return new Answer("That is over, and may it stay so.", null);
		int civ = threat.living().holders().getOrDefault(home, -1);
		return switch (id) {
			case ASK -> new Answer(opening(threat, doom), menu(threat, player, speaker, home, civ));
			case LORE -> new Answer(lore(threat, player, doom, home), menu(threat, player, speaker, home, civ));
			case HOLDS -> new Answer(holds(threat, player, doom), menu(threat, player, speaker, home, civ));
			case READY -> new Answer("If it comes, we will need " + Goods.tell(Goods.forTown(doom.id(), home)) + ". With that, we can hold.",
				hasAll(player, Goods.forTown(doom.id(), home)) ? List.of(new TalkView.Reply(GIVE, "I have all of it here. Take it."), back()) : List.of(back()));
			case GIVE -> give(threat, player, speaker, home, civ);
			case PACT -> pact(threat, player, speaker, home, civ);
			case TOKEN -> new Answer(tokenWords(doom), hasAll(player, Goods.forToken(doom.origin())) ? List.of(new TalkView.Reply(MAKE, "I have it here. Please make it."), back()) : List.of(back()));
			case MAKE -> make(threat, player, speaker, home, civ);
			case MARCH -> new Answer("You want us all to march on its seat, now? It may end this, and it may break us. As things stand, I would say it goes well " + chance(doom) + ".",
				mayMarch(threat, doom) && doom.allies().contains(civ) && isLeader(threat, speaker) ? List.of(new TalkView.Reply(GO, "Then sound the horns."), back()) : List.of(back()));
			case GO -> {
				if (!mayMarch(threat, doom) || !doom.allies().contains(civ) || !isLeader(threat, speaker) || !threat.defy(player, Defiance.of(Defiance.Kind.MARCH))) yield new Answer("Not now.", null);
				yield new Answer("So be it. It will be decided within a season. If you reach its seat before us, we will not be far behind you.", null);
			}
			default -> null;
		};
	}

	private static TalkView.Reply back() { return new TalkView.Reply(ASK, "Let us talk about the rest."); }

	private static String opening(Threat threat, Doom doom) {
		String sign = doom.origin().omens().get((int) (threat.level().getGameTime() / 24000 % doom.origin().omens().size()));
		return switch (doom.stage()) {
			case 1 -> sign + " People have begun to call it " + doom.title() + ".";
			case 2 -> sign + " And something builds out there, where nobody lives. " + Names.sentences(doom.title()) + " is real.";
			default -> Names.sentences(doom.title()) + " is " + threat.foeName() + ", " + doom.origin().about() + ". " + Threat.outlook(doom);
		};
	}

	private static boolean isLeader(Threat threat, HistoricalFigure speaker) { return threat.story().residents().isLeader(speaker); }

	private static boolean mayMarch(Threat threat, Doom doom) {
		return doom.march() < 0 && doom.stage() >= 2 && doom.allies().size() >= Doom.alliesNeeded(peoples(threat));
	}

	static int peoples(Threat threat) { return new HashSet<>(threat.living().holders().values()).size(); }

	static String chance(Doom doom) {
		double odds = doom.odds();
		return odds < 0.3 ? "one time in four, at best" : odds < 0.5 ? "less often than not" : odds < 0.7 ? "more often than not" : "three times in four, or better";
	}

	private static List<TalkView.Reply> menu(Threat threat, ServerPlayer player, HistoricalFigure speaker, int home, int civ) {
		Doom doom = threat.doom();
		List<TalkView.Reply> all = new ArrayList<>();
		all.add(new TalkView.Reply(LORE, "What do people here remember?"));
		if (doom.stage() >= 2) all.add(new TalkView.Reply(HOLDS, "Where are its footholds?"));
		if (civ >= 0 && !doom.ready().contains(home)) all.add(new TalkView.Reply(READY, "What does this town need to hold out?"));
		if (civ >= 0 && isLeader(threat, speaker) && !doom.allies().contains(civ)) all.add(new TalkView.Reply(PACT, "Will your people fight it with me?"));
		if (home == doom.memory() && threat.knows(player, Truth.NAME) && threat.knows(player, Truth.CAUSE)) all.add(new TalkView.Reply(TOKEN, "Can it be laid to rest without a fight?"));
		if (doom.allies().contains(civ) && isLeader(threat, speaker) && mayMarch(threat, doom)) all.add(new TalkView.Reply(MARCH, "Let all who swore march on its seat."));
		return all;
	}

	private static String lore(Threat threat, ServerPlayer player, Doom doom, int home) {
		Truth here = doom.loreOf(home);
		if (here != null && threat.learn(player, here)) return threat.tell(here);
		// Someone else may know more.
		StoryLevel story = threat.story();
		for (Truth missing : Truth.values()) {
			if (threat.knows(player, missing)) continue;
			Optional<StoryLevel.PlacedSite> town = story.places().stream().filter(p -> threat.living().holders().containsKey(p.site().id()) && doom.loreOf(p.site().id()) == missing)
				.min(Comparator.comparingInt(p -> p.distance(player.getBlockX(), player.getBlockZ())));
			if (town.isEmpty()) continue;
			StoryLevel.PlacedSite there = town.get();
			threat.mark(player, "Ask in " + threat.townName(there.site().id()), new Doom.Spot(there.centerX(), there.centerZ()), MapMarker.Color.WHITE);
			return (here == null ? "Nothing that helps you. " : "I told you all we know. ") + question(missing) + " They may know in " + threat.townName(there.site().id()) + ", "
				+ Compass.describe(there.centerX() - player.getBlockX(), there.centerZ() - player.getBlockZ()) + ". I put it on your map. And its heralds carry pages with them.";
		}
		return "You know all there is to know. Now it is about what you do.";
	}

	private static String question(Truth truth) {
		return switch (truth) {
			case NAME -> "Who is it?";
			case CAUSE -> "Why did it come?";
			case SEAT -> "Where does it wait?";
			case BANE -> "What hurts it?";
		};
	}

	private static String holds(Threat threat, ServerPlayer player, Doom doom) {
		Doom.Hold nearest = doom.standing().stream().min(Comparator.comparingInt(h -> h.at().distance(player.getBlockX(), player.getBlockZ()))).orElse(null);
		if (nearest == null) return "None stand now, as far as anyone knows. It will raise more, if you let it.";
		threat.mark(player, nearest.id());
		Doom.Spot at = threat.spot(nearest.id());
		return "One is " + Compass.describe(at.x() - player.getBlockX(), at.z() - player.getBlockZ()) + ". I put it on your map. Kill those who guard it, then break the heart on its altar."
			+ (doom.standing().size() == 1 ? " It is the only one." : " There are " + doom.standing().size() + " of them, and each one shields " + doom.title() + ".");
	}

	private static boolean hasAll(ServerPlayer player, List<Goods> goods) { return goods.stream().allMatch(g -> Purse.count(player, Purse.item(g.item())) >= g.count()); }

	private static boolean takeAll(ServerPlayer player, List<Goods> goods) {
		if (!hasAll(player, goods)) return false;
		goods.forEach(g -> Purse.take(player, Purse.item(g.item()), g.count()));
		return true;
	}

	private static Answer give(Threat threat, ServerPlayer player, HistoricalFigure speaker, int home, int civ) {
		Doom doom = threat.doom();
		if (civ < 0 || doom.ready().contains(home) || !takeAll(player, Goods.forTown(doom.id(), home))) return new Answer("That is not all of it.", menu(threat, player, speaker, home, civ));
		threat.defy(player, new Defiance(Defiance.Kind.READY, home));
		Standing.earn(player, civ, 8);
		Progress.did(player, Milestone.READIED_TOWN);
		return new Answer("Then let it come. We will bar the gates, and we will not forget who thought of us.", null);
	}

	/** A ruler wants to see that somebody means it. */
	private static Answer pact(Threat threat, ServerPlayer player, HistoricalFigure speaker, int home, int civ) {
		Doom doom = threat.doom();
		if (civ < 0 || !isLeader(threat, speaker) || doom.allies().contains(civ)) return null;
		String race = threat.story().history().entity(civ).map(Entity::race).orElse("");
		if (race.equalsIgnoreCase("GOBLIN") && doom.stage() < 4) return new Answer("Why would we? Let it eat the others first. Come back when it is at our own gates.", menu(threat, player, speaker, home, civ));
		String name = Legends.nameOf(player);
		boolean proven = threat.living().since().stream().anyMatch(e -> e.id() > doom.id() && (e.isType(Events.DOOM_RAZED) || e.isType(Events.DOOM_READY) || e.isType(Events.DOOM_REPELLED) || e.isType(Events.DOOM_PACT)) && name.equals(History.text(e, Events.PLAYER)));
		if (!proven && Standing.rank(player, civ).compareTo(Reputation.Rank.RESPECTED) < 0) {
			return new Answer("Words are cheap. Destroy one of its footholds, beat a herald or make one of our towns ready. Then ask me again.", menu(threat, player, speaker, home, civ));
		}
		threat.defy(player, new Defiance(Defiance.Kind.PACT, civ));
		Progress.did(player, Milestone.SWORN_ALLY);
		Doom now = threat.doom();
		int missing = now == null ? 0 : Doom.alliesNeeded(peoples(threat)) - now.allies().size();
		return new Answer("You have our word, and our axes. When you face it, some of us will be there. " + (missing > 0 ? "With " + (missing == 1 ? "one more people" : missing + " more peoples") + " beside us, we could even march on its seat ourselves." : "And there are enough of us now to march on its seat, if you want that."), null);
	}

	private static String tokenWords(Doom doom) {
		return "There is a way. It takes " + doom.origin().tokenAbout() + ": the " + doom.origin().token() + ". We can make it from " + Goods.tell(Goods.forToken(doom.origin())) + ". Lay it on the altar at its seat, and stay beside it until it is over.";
	}

	private static Answer make(Threat threat, ServerPlayer player, HistoricalFigure speaker, int home, int civ) {
		Doom doom = threat.doom();
		if (home != doom.memory() || !threat.knows(player, Truth.NAME) || !threat.knows(player, Truth.CAUSE) || !takeAll(player, Goods.forToken(doom.origin()))) return new Answer("That is not all of it.", menu(threat, player, speaker, home, civ));
		ItemStack token = DoomModule.token(doom);
		Purse.give(player, token);
		return new Answer("Here it is. Its host will do anything to keep you from that altar. Do not go alone.", null);
	}
}
