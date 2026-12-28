package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.loot.Find;
import io.github.gwmandrona.dfworlds.loot.Finder;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What a quest pays: coins, and for a hard one also the pick of a few things. The player knows both before they promise anything. */
final class Bounty {
	/** Leads the id of a reply that picks something. Then comes its place in the list, a dot, and the quest. */
	private static final String PICK = "bounty.";

	private Bounty() {}

	private static boolean hasChoice(int renown) { return renown >= Prices.CHOICE_RENOWN; }

	static List<Find> choices(String key, int renown) { return hasChoice(renown) ? Finder.choices(key, renown >= Prices.STORIED_RENOWN) : List.of(); }

	/** What somebody says of it who asks for help. */
	static String promise(Quest quest) {
		String coins = "I will pay you " + Coins.silverWords(Prices.quest(quest.renown()));
		List<String> things = choices(quest.key(), quest.renown()).stream().map(Find::describe).toList();
		return things.isEmpty() ? coins + "." : coins + ", and you may pick one of these: " + String.join("; ", things.subList(0, things.size() - 1)) + "; or " + things.getLast() + ".";
	}

	/** The same in short, for the journal. */
	static String inShort(Quest quest) {
		return "Pay: " + Coins.silverWords(Prices.quest(quest.renown())) + (hasChoice(quest.renown()) ? ", and your pick of three things." : ".");
	}

	/** Pays the coins. True if the player may pick something as well, which they are owed from now on. */
	static boolean pay(ServerPlayer player, StoryData.Journal journal, Quest quest) {
		Money.give(player, Coins.silver(Prices.quest(quest.renown())));
		if (!hasChoice(quest.renown())) return false;
		journal.owed().put(quest.key(), new StoryData.Owed(quest.giverSiteId(), quest.renown()));
		return true;
	}

	/** The quest whose reward the player has not picked yet in this town, or null. */
	static String owedIn(StoryData.Journal journal, int home) {
		return journal.owed().entrySet().stream().filter(e -> e.getValue().site() == home).map(Map.Entry::getKey).findFirst().orElse(null);
	}

	static List<TalkView.Reply> replies(StoryData.Journal journal, String key) {
		List<Find> choices = choices(key, journal.owed().get(key).renown());
		List<TalkView.Reply> replies = new ArrayList<>();
		for (int i = 0; i < choices.size(); i++) replies.add(new TalkView.Reply(PICK + i + "." + key, Names.sentences(choices.get(i).describe())));
		return replies;
	}

	static boolean isPick(String id) { return id.startsWith(PICK); }

	/** Hands over what the player picked, and gives its name. Null if they are owed nothing like that here. The id comes from the client. */
	static String pick(ServerPlayer player, StoryData.Journal journal, int home, String id) {
		String[] parts = id.substring(PICK.length()).split("\\.", 2);
		StoryData.Owed owed = parts.length < 2 ? null : journal.owed().get(parts[1]);
		if (owed == null || owed.site() != home || !parts[0].matches("\\d")) return null;
		List<Find> choices = choices(parts[1], owed.renown());
		int index = Integer.parseInt(parts[0]);
		if (index >= choices.size()) return null;
		journal.owed().remove(parts[1]);
		Find find = choices.get(index);
		ItemStack stack = Loot.stack(player.level(), player.blockPosition(), find, new Random(parts[1].hashCode()));
		if (!player.addItem(stack)) player.spawnAtLocation(player.level(), stack);
		return find.name().isEmpty() ? find.kind() : find.name();
	}
}
