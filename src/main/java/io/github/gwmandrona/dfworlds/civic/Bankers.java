package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.building.TradeFloor;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Mint;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Every town has somebody who keeps coins for others. What one of them took in, any of them pays out. */
final class Bankers {
	private static final String TAG = "dfworlds.banker";
	private static final String ALL = "bank.all", HALF = "bank.half", TAKE = "bank.take.", TAKE_ALL = "bank.empty", GEMS = "bank.gems", POUCH = "bank.pouch", FILL = "bank.fill.",
		BACK = "bank.back";
	/** Where to find them in a town without a trading hall, the best place first. */
	private static final List<Use> PLACES = List.of(Use.HALL, Use.MARKET, Use.TAVERN);
	private static final int SEARCH_DAYS = 1;
	private static final int REACH = 64;
	private static final int GOLD = Coins.Coin.GOLD.worth();
	private static final List<Integer> POUCHES = List.of(Coins.silver(1), Coins.silver(5), GOLD, 5 * GOLD, 20 * GOLD);

	private Bankers() {
	}

	static boolean isBanker(Entity entity) {
		return entity instanceof Villager && entity.entityTags().contains(TAG);
	}

	/** Beside the door inside a building, or west of the middle of the square. Null if there is no room, or as long as the best place is too far away. */
	static BlockPos post(Town town) {
		StoryLevel.PlacedPlot hall = Traders.hallOf(town);
		return hall == null ? post(town, PLACES, 3, 0) : Traders.behindCounter(town, hall, TradeFloor.banker());
	}

	/**
	 * @param south how far from the middle of the square, if there is no such building
	 * @param taken so many spots are left free for others
	 */
	static BlockPos post(Town town, List<Use> places, int south, int taken) {
		for (Use use : places) {
			for (StoryLevel.PlacedPlot plot : town.story().plotsOf(town.id())) {
				if (plot.plot().use() != use) {
					continue;
				}
				if (!town.level().isPositionEntityTicking(plot.at(0, 1, 0))) {
					// There may be one already, whom nobody can see from here.
					return null;
				}
				int left = taken;
				int half = plot.plot().width() / 2 - 1, front = plot.plot().depth() / 2 - 1;
				for (int back = 1; back < front; back++) {
					for (int side = half; side > 1; side--) {
						for (int x : new int[] {side, -side}) {
							BlockPos pos = plot.at(x, 1, front - back);
							if (hasRoom(town.level(), pos) && left-- == 0) {
								return pos;
							}
						}
					}
				}
			}
		}
		StoryLevel.PlacedSite place = town.place();
		for (int step = 3; step < 9; step++) {
			int x = place.centerX() + step, z = place.centerZ() + south;
			BlockPos pos = new BlockPos(x, town.story().dry().at(x, z) + 1, z);
			if (town.level().isPositionEntityTicking(pos) && hasRoom(town.level(), pos)) {
				return pos;
			}
		}
		return null;
	}

	static boolean hasRoom(ServerLevel level, BlockPos pos) {
		BlockState floor = level.getBlockState(pos.below());
		return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir() && floor.isFaceSturdy(level, pos.below(), Direction.UP);
	}

	/** Called every second for each town with players in it. */
	static void visit(Town town) {
		if (town.race().equals("GOBLIN") && Traders.hallOf(town) == null) {
			return;
		}
		ServerLevel level = town.level();
		StoryLevel.PlacedSite place = town.place();
		int reach = place.plan().radius() + REACH;
		AABB around = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		List<Villager> bankers = level.getEntitiesOfClass(Villager.class, around, v -> v.isAlive() && isBanker(v));
		if (!bankers.isEmpty()) {
			Villager banker = bankers.getFirst();
			BlockPos post = banker.getHomePosition();
			// A hall may have been built since they came.
			if (!banker.hasHome() || Traders.hallOf(town) != null && !Traders.hallOf(town).contains(post.getX(), post.getY(), post.getZ())) {
				post = post(town);
				if (post == null) {
					return;
				}
				banker.setHomeTo(post, 4);
			}
			Taverns.stayNear(banker, post, 2);
			return;
		}
		CivicData data = CivicData.of(level);
		long day = Faith.day(level);
		Long before = data.bankerCame(town.id());
		BlockPos post = before != null && day - before < SEARCH_DAYS ? null : post(town);
		if (post != null && spawn(town, post) != null) {
			data.bankerComes(town.id(), day);
		}
	}

	static Villager spawn(Town town, BlockPos post) {
		Villager banker = Taverns.employ(town, post, "Banker", TAG);
		if (banker != null) {
			banker.setHomeTo(post, 4);
		}
		return banker;
	}

	/** A player speaks to a banker. */
	static void approach(ServerPlayer player, Villager banker) {
		Town town = Taverns.townOf(player, banker);
		if (town == null) {
			return;
		}
		Listening.begin(player, banker, true);
		if (Standing.isEnemy(player, town.civ())) {
			say(player, town, banker, "I do no business with the enemies of my people.", List.of());
		} else {
			say(player, town, banker, "Coins you leave with me are safe, whatever happens to you. Any banker will give them back. " + state(player), replies(player));
		}
	}

	/** Half of the purse, without small change if it can be. */
	private static int half(int purse) {
		int half = purse / 2, silver = Coins.Coin.SILVER.worth();
		return half < silver ? half : half / silver * silver;
	}

	private static String state(ServerPlayer player) {
		return "We keep " + Coins.words(Money.saved(player)) + " for you, and you carry " + Coins.words(Money.of(player)) + ".";
	}

	static List<TalkView.Reply> replies(ServerPlayer player) {
		int purse = Money.of(player), saved = Money.saved(player), gems = gems(player);
		List<TalkView.Reply> replies = new ArrayList<>();
		if (purse > 0) {
			replies.add(new TalkView.Reply(ALL, "Keep all of it. (" + Coins.words(purse) + ")"));
		}
		if (purse > 1) {
			replies.add(new TalkView.Reply(HALF, "Keep half of it. (" + Coins.words(half(purse)) + ")"));
		}
		for (int amount : List.of(GOLD, 10 * GOLD)) {
			if (saved > amount) {
				replies.add(new TalkView.Reply(TAKE + amount, "I need " + Coins.words(amount) + "."));
			}
		}
		if (saved > 0) {
			replies.add(new TalkView.Reply(TAKE_ALL, "I need everything. (" + Coins.words(saved) + ")"));
		}
		if (gems > 0) {
			replies.add(new TalkView.Reply(GEMS, "Buy my emeralds. (" + gems + " for " + Coins.words(gems * Prices.EMERALD_COPPER) + ")"));
		}
		if (purse >= POUCHES.getFirst()) {
			replies.add(new TalkView.Reply(POUCH, "Put some coins in a pouch for me."));
		}
		return replies;
	}

	/** Emeralds that a player carries. A block counts as nine. */
	private static int gems(ServerPlayer player) {
		return Purse.count(player, Items.EMERALD) + 9 * Purse.count(player, Items.EMERALD_BLOCK);
	}

	/** The id comes from the client, so nothing about it is certain. */
	static void reply(ServerPlayer player, Villager banker, String id) {
		Town town = Taverns.townOf(player, banker);
		if (town == null || Standing.isEnemy(player, town.civ())) {
			return;
		}
		if (id.equals(POUCH)) {
			List<TalkView.Reply> sizes = new ArrayList<>(POUCHES.stream().filter(p -> Money.has(player, p)).map(p -> new TalkView.Reply(FILL + p, "Fill it with " + Coins.words(p) + ".")).toList());
			sizes.add(new TalkView.Reply(BACK, "On second thought, no."));
			say(player, town, banker, "You can give it to a friend, or put it in a chest. How much?", sizes);
			return;
		}
		String words = answer(player, id);
		if (words != null) {
			say(player, town, banker, words + state(player), replies(player));
		}
	}

	/** Does what the player asked for. Null if that makes no sense. */
	static String answer(ServerPlayer player, String id) {
		if (id.equals(ALL) || id.equals(HALF)) {
			int moved = Money.deposit(player, id.equals(ALL) ? Money.of(player) : half(Money.of(player)));
			return moved == 0 ? "" : "I wrote down " + Coins.words(moved) + ". ";
		}
		if (id.equals(TAKE_ALL) || id.equals(TAKE + GOLD) || id.equals(TAKE + 10 * GOLD)) {
			int moved = Money.withdraw(player, id.equals(TAKE_ALL) ? Money.saved(player) : Integer.parseInt(id.substring(TAKE.length())));
			return moved == 0 ? "" : "Here are " + Coins.words(moved) + ". ";
		}
		if (id.equals(GEMS)) {
			int gems = gems(player);
			Purse.take(player, Items.EMERALD, Purse.count(player, Items.EMERALD));
			Purse.take(player, Items.EMERALD_BLOCK, Purse.count(player, Items.EMERALD_BLOCK));
			Money.give(player, gems * Prices.EMERALD_COPPER);
			return gems == 0 ? "" : "Fine stones. The jewelers will be glad. ";
		}
		if (id.startsWith(FILL)) {
			int amount = POUCHES.stream().filter(p -> id.equals(FILL + p)).findFirst().orElse(0);
			if (amount == 0 || !Money.take(player, amount)) {
				return null;
			}
			Purse.give(player, Mint.pouch(amount));
			return "There you are. ";
		}
		return id.equals(BACK) ? "" : null;
	}

	private static void say(ServerPlayer player, Town town, Villager banker, String words, List<TalkView.Reply> replies) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			player.sendSystemMessage(Component.literal(words));
			return;
		}
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.add(new TalkView.Reply(TalkView.FAREWELL, "Farewell."));
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(banker.getId(), "Banker", "banker of " + Names.title(town.place().site().name()), words, all)));
	}
}
