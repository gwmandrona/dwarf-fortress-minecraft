package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** What rulers demand, and who suffers when they do not get it. */
final class Nobles {
	private static final String ASK = "civic.demand";
	private static final String PROMISE = "civic.promise";
	private static final String GIVE = "civic.give";
	private static final String BLAMED = "civic.blamed";
	private static final String BAIL = "civic.bail";
	private static final String PLEAD = "civic.plead";

	private static final int DEMAND_MET = 6;
	private static final int PROMISE_BROKEN = -6;
	private static final int SOMEONE_SPARED = 4;

	/** Demands each player was told of on entering a town. Hearing one again after a restart does no harm. */
	private static final Set<String> CRIED = new HashSet<>();

	private Nobles() {
	}

	private static long today(ServerLevel level) {
		return Faith.day(level);
	}

	/** Null if this ruler wants nothing now, or has it already. */
	static Demand open(ServerLevel level, HistoricalFigure ruler) {
		Demand demand = Demand.on(ruler.id(), ruler.race(), today(level));
		return demand == null || CivicData.of(level).isMet(demand) ? null : demand;
	}

	private record Blame(Demand mandate, HistoricalFigure accused) {
	}

	private static Optional<Blame> blame(Town town, HistoricalFigure ruler) {
		Demand mandate = Demand.lapsed(ruler.id(), ruler.race(), today(town.level()));
		List<HistoricalFigure> subjects = town.subjects();
		return mandate == null || CivicData.of(town.level()).isMet(mandate) || subjects.isEmpty() ? Optional.empty()
			: Optional.of(new Blame(mandate, subjects.get(mandate.blames(subjects.size()))));
	}

	static List<TalkView.Reply> replies(ServerPlayer player, Town town, HistoricalFigure speaker) {
		if (!town.rulers().contains(speaker)) {
			return List.of();
		}
		List<TalkView.Reply> replies = new ArrayList<>();
		Demand demand = open(town.level(), speaker);
		if (demand != null) {
			replies.add(has(player, demand) ? new TalkView.Reply(GIVE, "I have brought " + Purse.describe(demand) + ".")
				: new TalkView.Reply(ASK, "What do you demand?"));
		}
		blame(town, speaker).ifPresent(blame -> replies.add(new TalkView.Reply(BLAMED, "What will become of " + Names.title(blame.accused().name()) + "?")));
		return replies;
	}

	private static boolean has(ServerPlayer player, Demand demand) {
		return Purse.count(player, Purse.item(demand.item())) >= demand.count();
	}

	/** Null if this is not about demands. */
	static Answer answer(ServerPlayer player, Town town, HistoricalFigure speaker, String id) {
		return switch (id) {
			case ASK, PROMISE, GIVE -> demand(player, town, speaker, id);
			case BLAMED, BAIL, PLEAD -> blamed(player, town, speaker, id);
			default -> null;
		};
	}

	private static Answer demand(ServerPlayer player, Town town, HistoricalFigure speaker, String id) {
		Demand demand = town.rulers().contains(speaker) ? open(town.level(), speaker) : null;
		if (demand == null) {
			return Answer.of("I have all I need.");
		}
		CivicData data = CivicData.of(town.level());
		CivicData.Affairs affairs = CivicData.of(player);
		String things = Purse.describe(demand), when = demand.timeLeft(today(town.level()));
		if (id.equals(GIVE) && Purse.take(player, Purse.item(demand.item()), demand.count())) {
			data.meet(demand);
			affairs.promised().remove(demand.key());
			Money.give(player, Coins.silver(demand.reward()));
			Standing.earn(player, town.civ(), DEMAND_MET);
			EverydaySkills.keptPromise(player);
			return Answer.of(demand.luxury() ? "At last, someone with taste. This is for your trouble."
				: "Good. The town will put it to use, and nobody has to suffer for it.");
		}
		if (id.equals(PROMISE)) {
			affairs.promised().add(demand.key());
			data.setDirty();
			return Answer.of("I will hold you to it. Bring me " + things + " " + when + ".");
		}
		String words = demand.luxury() ? "My rooms are a disgrace. I want " + things + ", and I want them " + when + "."
			: "I have ordered " + things + " for the town, " + when + ". If they do not come, someone will answer for it.";
		return affairs.promised().contains(demand.key()) ? Answer.of("You gave me your word. I am waiting for " + things + ", " + when + ".")
			: new Answer(words + " I pay " + Coins.silverWords(demand.reward()) + ".", List.of(new TalkView.Reply(PROMISE, "You will have them.")));
	}

	private static Answer blamed(ServerPlayer player, Town town, HistoricalFigure speaker, String id) {
		Blame blame = town.rulers().contains(speaker) ? blame(town, speaker).orElse(null) : null;
		if (blame == null) {
			return Answer.of("That is over and done with.");
		}
		CivicData data = CivicData.of(town.level());
		String name = Names.title(blame.accused().name());
		if (id.equals(BAIL)) {
			if (!Purse.pay(player, blame.mandate().bail())) {
				return plight(data, blame, name, "You cannot pay that. ");
			}
			return spare(player, town, data, blame, "Paid in full. " + name + " can go home, and owes you more than money.");
		}
		if (id.equals(PLEAD) && !data.isRefused(blame.mandate())) {
			double chance = 0.25 + PlayerSkills.of(player).bonus(Skill.PERSUADER) + Standing.of(player, town.civ()) / 200.0;
			if (player.getRandom().nextDouble() < chance) {
				return spare(player, town, data, blame, "Perhaps I was hasty. " + name + " can go home.");
			}
			data.refuse(blame.mandate());
			return plight(data, blame, name, "No. An order is an order. ");
		}
		return plight(data, blame, name, "");
	}

	private static Answer plight(CivicData data, Blame blame, String name, String before) {
		List<TalkView.Reply> replies = new ArrayList<>();
		replies.add(new TalkView.Reply(BAIL, "Let them go. (" + Coins.silverWords(blame.mandate().bail()) + ")"));
		if (!data.isRefused(blame.mandate())) {
			replies.add(new TalkView.Reply(PLEAD, "It was not their fault. Show mercy."));
		}
		return new Answer(before + "I ordered " + Purse.describe(blame.mandate()) + ", and none came. " + name + " will take the hammer for it.", replies);
	}

	private static Answer spare(ServerPlayer player, Town town, CivicData data, Blame blame, String words) {
		data.meet(blame.mandate());
		Standing.earn(player, town.civ(), SOMEONE_SPARED);
		return Answer.of(words);
	}

	/** Tells a player who enters a town what its rulers want. */
	static void cry(ServerPlayer player, Town town) {
		for (HistoricalFigure ruler : town.rulers()) {
			Demand demand = open(town.level(), ruler);
			if (demand != null && CRIED.add(player.getUUID() + " " + demand.key()) && !Standing.isEnemy(player, town.civ())) {
				player.sendSystemMessage(Component.literal("Word in the streets: " + town.nameOf(ruler) + " demands " + Purse.describe(demand) + ".")
					.withStyle(ChatFormatting.GRAY));
			}
		}
	}

	static void forget(UUID player) {
		CRIED.removeIf(cried -> cried.startsWith(player.toString()));
	}

	/** Ends promises whose time is up, or whose ruler is no longer there to be pleased. */
	static void collect(ServerPlayer player, StoryLevel story) {
		CivicData.Affairs affairs = CivicData.of(player);
		for (String key : List.copyOf(affairs.promised())) {
			HistoricalFigure ruler = story.world().figure(Demand.rulerOf(key));
			Demand demand = ruler == null ? null : Demand.of(key, ruler.race());
			boolean gone = demand == null || !ruler.isAlive() || StoryData.of(player.level()).isGone(ruler.id());
			boolean met = !gone && CivicData.of(player.level()).isMet(demand);
			if (!gone && !met && today(player.level()) < demand.until()) {
				continue;
			}
			affairs.promised().remove(key);
			CivicData.of(player.level()).setDirty();
			if (gone || met) {
				player.sendSystemMessage(Component.literal((ruler == null ? "A ruler" : Names.title(ruler.name()))
					+ " no longer waits for what you promised.").withStyle(ChatFormatting.GRAY));
				continue;
			}
			player.sendSystemMessage(Component.literal("You promised " + Purse.describe(demand) + " to " + Names.title(ruler.name())
				+ ", and did not bring them in time.").withStyle(ChatFormatting.RED));
			homeOf(player.level(), story, ruler).ifPresent(town -> Standing.change(player, town.civ(), PROMISE_BROKEN));
		}
	}

	static Optional<Town> homeOf(ServerLevel level, StoryLevel story, HistoricalFigure ruler) {
		return story.history().homeOf(ruler).flatMap(site -> Town.of(level, story, site.id()));
	}

	/** For the journal. */
	static List<String> describe(Town town) {
		return town.rulers().stream().flatMap(ruler -> Optional.ofNullable(open(town.level(), ruler)).stream()
			.map(demand -> town.nameOf(ruler) + " demands " + Purse.describe(demand) + " " + demand.timeLeft(today(town.level())) + ".")).toList();
	}
}
