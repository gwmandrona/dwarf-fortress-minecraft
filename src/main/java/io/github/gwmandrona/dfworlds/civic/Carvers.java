package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.rune.RuneLessons;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Every town has somebody who still knows some of the old runes: they teach them for silver, sell rubbings of stones, and read what others carved. */
final class Carvers {
	private static final String TAG = "dfworlds.rune_carver";
	private static final String TEACH = "runes.teach", LOOK = "runes.look", RULE = "runes.rule", RUBBING = "runes.rubbing";
	/** Where to find them, the best place first. */
	private static final List<Use> PLACES = List.of(Use.HALL, Use.LIBRARY, Use.MARKET, Use.TAVERN, Use.TEMPLE);
	private static final int SEARCH_DAYS = 1, REACH = 64;

	private Carvers() {}

	static boolean isCarver(Entity entity) { return entity instanceof Villager && entity.entityTags().contains(TAG); }

	/** Traders have the numbers from 0 on, and apothecaries those below. */
	private static int key(Town town) { return -1_000_000 - town.id(); }

	/** Called every second for each town with players in it. */
	static void visit(Town town) {
		if (town.race().equals("GOBLIN")) return;
		ServerLevel level = town.level();
		StoryLevel.PlacedSite place = town.place();
		int reach = place.plan().radius() + REACH;
		AABB around = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		List<Villager> here = level.getEntitiesOfClass(Villager.class, around, v -> v.isAlive() && isCarver(v));
		if (!here.isEmpty()) {
			if (here.getFirst().hasHome()) Taverns.stayNear(here.getFirst(), here.getFirst().getHomePosition(), 3);
			return;
		}
		CivicData data = CivicData.of(level);
		long day = Faith.day(level);
		Long before = data.traderCame(key(town));
		BlockPos post = before != null && day - before < SEARCH_DAYS ? null : Bankers.post(town, PLACES, 12, 6);
		if (post != null && spawn(town, post) != null) data.traderComes(key(town), day);
	}

	static Villager spawn(Town town, BlockPos post) {
		Villager one = Taverns.employ(town, post, "Rune carver", TAG);
		if (one != null) one.setHomeTo(post, 4);
		return one;
	}

	static void approach(ServerPlayer player, Villager carver) {
		Town town = Taverns.townOf(player, carver);
		if (town == null) return;
		Listening.begin(player, carver, true);
		if (Standing.isEnemy(player, town.civ())) say(player, town, carver, "My chisel is not for the enemies of my people.", List.of());
		else say(player, town, carver, RuneLessons.greeting(player), replies(player));
	}

	static List<TalkView.Reply> replies(ServerPlayer player) {
		List<TalkView.Reply> replies = new ArrayList<>();
		ItemStack held = player.getMainHandItem();
		if (RuneLessons.isRiddle(player, held)) replies.add(new TalkView.Reply(LOOK, "Read me what is on this " + held.getHoverName().getString() + ". (" + Coins.silverWords(RuneLessons.priceOf(player, held)) + ")"));
		if (!RuneLessons.knowsAll(player)) replies.add(new TalkView.Reply(TEACH, "Teach me a rune. (" + Coins.silverWords(RuneLessons.RUNE) + ")"));
		if (!RuneLessons.knowsRule(player)) replies.add(new TalkView.Reply(RULE, "In what order do I carve them? (" + Coins.silverWords(RuneLessons.RULE) + ")"));
		replies.add(new TalkView.Reply(RUBBING, "Sell me a rubbing of an old stone. (" + Coins.silverWords(RuneLessons.RUBBING) + ")"));
		return replies;
	}

	/** The id comes from the client, so nothing about it is certain. */
	static void reply(ServerPlayer player, Villager carver, String id) {
		Town town = Taverns.townOf(player, carver);
		if (town == null || Standing.isEnemy(player, town.civ())) return;
		String words = answer(player, id);
		if (words != null) say(player, town, carver, words, replies(player));
	}

	/** Does what the player asked for. Null if that makes no sense. */
	static String answer(ServerPlayer player, String id) {
		return switch (id) {
			case TEACH -> {
				if (RuneLessons.knowsAll(player)) yield null;
				if (!Money.take(player, Coins.silver(RuneLessons.RUNE))) yield "My master did not teach me for nothing either. Come back when you can pay it.";
				yield RuneLessons.teach(player, new Random(player.getRandom().nextLong()));
			}
			case RULE -> {
				if (RuneLessons.knowsRule(player)) yield null;
				if (!Money.take(player, Coins.silver(RuneLessons.RULE))) yield "That is the heart of the craft. Come back when you can pay it.";
				yield RuneLessons.teachRule(player);
			}
			case LOOK -> {
				ItemStack held = player.getMainHandItem();
				if (!RuneLessons.isRiddle(player, held)) yield null;
				if (!Money.take(player, Coins.silver(RuneLessons.priceOf(player, held)))) yield "Old hands wrote this. Come back when you can pay for reading it.";
				yield RuneLessons.explain(player, held);
			}
			case RUBBING -> {
				if (!Money.take(player, Coins.silver(RuneLessons.RUBBING))) yield "I walked a long way for these. Come back when you can pay it.";
				Purse.give(player, RuneLessons.rubbing(player));
				yield "Lay it beside your other notes. One stone alone tells little.";
			}
			default -> null;
		};
	}

	private static void say(ServerPlayer player, Town town, Villager carver, String words, List<TalkView.Reply> replies) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			player.sendSystemMessage(Component.literal(words));
			return;
		}
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.add(new TalkView.Reply(TalkView.FAREWELL, "Farewell."));
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(carver.getId(), "Rune carver", "rune carver of " + Names.title(town.place().site().name()), words, all)));
	}
}
