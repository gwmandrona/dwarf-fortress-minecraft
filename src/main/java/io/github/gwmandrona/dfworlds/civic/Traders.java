package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.society.Alarm;
import io.github.gwmandrona.dfworlds.building.TradeFloor;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.story.Drawings;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import io.github.gwmandrona.dfworlds.trade.Deals;
import io.github.gwmandrona.dfworlds.trade.Notice;
import io.github.gwmandrona.dfworlds.trade.NoticeBoard;
import io.github.gwmandrona.dfworlds.trade.Place;
import io.github.gwmandrona.dfworlds.trade.Stall;
import io.github.gwmandrona.dfworlds.trade.TradePayloads;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.AABB;

/** The people behind the counters of a trading hall, and the one trader of a place that has none. Also hangs up the notices there. */
final class Traders {
	private static final String TAG = "dfworlds.trader", STALL = "dfworlds.stall.";
	private static final List<Use> PLACES = List.of(Use.MARKET, Use.TAVERN, Use.HALL);
	private static final int SEARCH_DAYS = 1;
	private static final int REACH = 64;
	/** Between two looks at whether the notices are still true. */
	private static final int NEWS_SECONDS = 5;
	private static final double TALKING = 10;
	/** Number of the one trader of a small place, after those of the stalls. */
	private static final int GENERAL = Stall.ALL.size(), POSTS = GENERAL + 1;
	/** Traders come from far away, so each stall can be told by the clothes behind it. In the order of the stalls. */
	private static final List<ResourceKey<VillagerType>> CLOTHES = List.of(VillagerType.PLAINS, VillagerType.SAVANNA, VillagerType.SNOW, VillagerType.TAIGA, VillagerType.JUNGLE,
		VillagerType.DESERT, VillagerType.PLAINS);
	/** Letters that fit on one line of a sign. */
	private static final int LINE = 15;

	private Traders() {
	}

	static void init() {
		ServerPlayNetworking.registerGlobalReceiver(TradePayloads.Act.TYPE, (act, context) -> act(context.player(), act));
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (!(player instanceof ServerPlayer reader) || hand != InteractionHand.MAIN_HAND || reader.isSecondaryUseActive() || !(reader.level().getBlockEntity(hit.getBlockPos()) instanceof SignBlockEntity)) {
				return InteractionResult.PASS;
			}
			Town town = townAt(reader.level(), hit.getBlockPos());
			StoryLevel.PlacedPlot hall = town == null ? null : hallOf(town);
			if (hall == null || !signsOf(hall).contains(hit.getBlockPos())) {
				return InteractionResult.PASS;
			}
			show(reader, town, -1, null, "");
			return InteractionResult.SUCCESS;
		});
	}

	static boolean isTrader(Entity entity) {
		return entity instanceof Villager && entity.entityTags().contains(TAG);
	}

	/** Null if this town has none. */
	static StoryLevel.PlacedPlot hallOf(Town town) {
		return town.story().plotsOf(town.id()).stream().filter(p -> p.plot().use() == Use.TRADE).findFirst().orElse(null);
	}

	/** Null as long as nobody could stand there or see them. @param at x and z, from the middle of the hall */
	static BlockPos behindCounter(Town town, StoryLevel.PlacedPlot hall, int[] at) {
		BlockPos pos = hall.at(at[0], 1, at[1]);
		return town.level().isPositionEntityTicking(pos) && Bankers.hasRoom(town.level(), pos) ? pos : null;
	}

	private static Town townAt(ServerLevel level, BlockPos pos) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		return story == null ? null : story.placeAt(pos.getX(), pos.getZ()).flatMap(place -> Town.of(level, story, place.site().id())).orElse(null);
	}

	// --- The traders themselves ------------------------------------------------------------------------------------------

	private static String tagOf(int post) {
		return STALL + (post == GENERAL ? "GENERAL" : Stall.ALL.get(post).name());
	}

	/** One of the stalls, or {@link #GENERAL}. */
	private static int postOf(Entity trader) {
		for (int post = 0; post < GENERAL; post++) {
			if (trader.entityTags().contains(tagOf(post))) {
				return post;
			}
		}
		return GENERAL;
	}

	/** For the record of who came when. */
	private static int key(Town town, int post) {
		return town.id() * POSTS + post;
	}

	/** Called every tick after a trader or banker has decided where to go. Others stroll through town, but these stay at their post. */
	static void guide(Villager keeper) {
		if (!keeper.hasHome() || keeper.isSleeping() || keeper.getBrain().isActive(Activity.PANIC) || Alarm.isAlarmed(keeper)) {
			return;
		}
		BlockPos post = keeper.getHomePosition();
		WalkTarget way = keeper.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
		if (way == null || way.getTarget().currentBlockPosition().closerThan(post, 2)) {
			return;
		}
		keeper.getNavigation().stop();
		keeper.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
	}

	/** Called every second for each town with players in it. */
	static void visit(Town town) {
		StoryLevel.PlacedPlot hall = hallOf(town);
		if (hall == null && town.race().equals("GOBLIN")) {
			return;
		}
		ServerLevel level = town.level();
		StoryLevel.PlacedSite place = town.place();
		int reach = place.plan().radius() + REACH;
		AABB around = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		List<Villager> here = new ArrayList<>(level.getEntitiesOfClass(Villager.class, around, v -> v.isAlive() && isTrader(v)));
		for (int post = hall == null ? GENERAL : 0; post < (hall == null ? POSTS : GENERAL); post++) {
			int wanted = post;
			Villager trader = here.stream().filter(v -> postOf(v) == wanted).findFirst().orElse(null);
			if (trader == null && hall != null) {
				// Whoever traded here before the hall was built gets the first stall.
				trader = here.stream().filter(v -> postOf(v) == GENERAL).findFirst().orElse(null);
				if (trader != null) {
					trader.removeTag(tagOf(GENERAL));
					trader.addTag(tagOf(post));
					trader.setCustomName(Component.literal(titleOf(post)));
					trader.clearHome();
				}
			}
			if (trader == null) {
				hire(town, hall, post);
			} else if (trader.hasHome()) {
				Taverns.stayNear(trader, trader.getHomePosition(), hall == null ? 2 : 1.5);
			} else {
				BlockPos pos = postOf(town, hall, post);
				if (pos != null) {
					trader.setHomeTo(pos, 2);
				}
			}
		}
		if (hall != null && level.getGameTime() / 20 % NEWS_SECONDS == 0) {
			hang(town, hall);
		}
	}

	private static String titleOf(int post) {
		return post == GENERAL ? Stall.GENERAL : Stall.ALL.get(post).trader();
	}

	private static BlockPos postOf(Town town, StoryLevel.PlacedPlot hall, int post) {
		return hall == null ? Bankers.post(town, PLACES, 6, 2) : behindCounter(town, hall, TradeFloor.trader(Stall.ALL.get(post)));
	}

	private static void hire(Town town, StoryLevel.PlacedPlot hall, int post) {
		CivicData data = CivicData.of(town.level());
		long day = Faith.day(town.level());
		Long before = data.traderCame(key(town, post));
		BlockPos pos = before != null && day - before < SEARCH_DAYS ? null : postOf(town, hall, post);
		if (pos != null && spawn(town, pos, post) != null) {
			data.traderComes(key(town, post), day);
		}
	}

	private static Villager spawn(Town town, BlockPos pos, int post) {
		Villager trader = Taverns.employ(town, pos, titleOf(post), TAG);
		if (trader != null) {
			trader.addTag(tagOf(post));
			trader.setVillagerData(trader.getVillagerData().withType(town.level().registryAccess(), CLOTHES.get(post)));
			trader.setHomeTo(pos, 2);
		}
		return trader;
	}

	// --- Trading ---------------------------------------------------------------------------------------------------------

	private static Place placeOf(Town town) {
		StoryLevel.PlacedPlot hall = hallOf(town);
		String name = Names.title(town.place().site().name());
		return new Place(town.level(), town.story(), town.id(), town.race(), hall == null ? "The trader of " + name : hall.plot().name(), hall != null);
	}

	static void approach(ServerPlayer player, Villager trader) {
		Town town = Taverns.townOf(player, trader);
		if (town == null) {
			return;
		}
		if (Standing.isEnemy(player, town.civ())) {
			player.sendOverlayMessage(Component.literal("I do no business with the enemies of my people."));
			return;
		}
		int post = postOf(trader);
		trader.getLookControl().setLookAt(player);
		show(player, town, trader.getId(), post == GENERAL ? null : Stall.ALL.get(post), "");
	}

	private static void show(ServerPlayer player, Town town, int trader, Stall stall, String answer) {
		if (ServerPlayNetworking.canSend(player, TradePayloads.Show.TYPE)) {
			ServerPlayNetworking.send(player, Deals.view(player, placeOf(town), trader, stall, answer));
		}
	}

	/** Nothing in it is certain, because it comes from the client. */
	private static void act(ServerPlayer player, TradePayloads.Act act) {
		if (!player.isAlive() || player.isSpectator()) {
			return;
		}
		Town town;
		Stall stall = null;
		if (act.trader() < 0) {
			// Whoever stands before the board can promise something, and nothing else.
			town = townAt(player.level(), player.blockPosition());
			StoryLevel.PlacedPlot hall = town == null ? null : hallOf(town);
			if (hall == null || act.deal() != TradePayloads.Deal.PROMISE || !hall.contains(player.getX(), player.getY(), player.getZ())) {
				return;
			}
		} else {
			Entity trader = player.level().getEntity(act.trader());
			if (!isTrader(trader) || !trader.isAlive() || trader.distanceTo(player) > TALKING) {
				return;
			}
			town = Taverns.townOf(player, (Villager) trader);
			int post = postOf(trader);
			stall = post == GENERAL ? null : Stall.ALL.get(post);
		}
		if (town == null || Standing.isEnemy(player, town.civ())) {
			return;
		}
		String answer = Deals.act(player, placeOf(town), act);
		show(player, town, act.trader(), stall, answer);
	}

	// --- The notice boards -----------------------------------------------------------------------------------------------

	/** Where the signs are, in the order in which people read them. */
	static List<BlockPos> signsOf(StoryLevel.PlacedPlot hall) {
		return TradeFloor.notices(Drawings.standing(hall.plot())).stream().map(at -> hall.at(at[0], at[1], at[2])).toList();
	}

	/** Writes on the signs what there is to do. */
	private static void hang(Town town, StoryLevel.PlacedPlot hall) {
		ServerLevel level = town.level();
		List<Notice> notices = null;
		List<BlockPos> signs = signsOf(hall);
		for (int i = 0; i < signs.size(); i++) {
			if (!level.isLoaded(signs.get(i)) || !(level.getBlockEntity(signs.get(i)) instanceof SignBlockEntity sign)) {
				continue;
			}
			if (notices == null) {
				notices = NoticeBoard.at(level, town.story(), town.id(), null);
			}
			List<String> lines = i < notices.size() ? linesOf(notices.get(i)) : List.of("", "", "", "");
			SignText before = sign.getText(SignTextSlot.FRONT);
			if (sign.isWaxed() && before.getMessages(false).stream().map(Component::getString).toList().equals(lines)) {
				continue;
			}
			SignText.Mutable text = before.asMutable().setColor(DyeColor.BLACK);
			for (int line = 0; line < lines.size(); line++) {
				text.setLine(line, Component.literal(lines.get(line)));
			}
			sign.setText(text.asImmutable(), SignTextSlot.FRONT);
			// Nobody else writes on these.
			sign.setWaxed(true);
			sign.setChanged();
			level.sendBlockUpdated(signs.get(i), sign.getBlockState(), sign.getBlockState(), 3);
		}
	}

	/** Three lines for what it is about, and one for the pay. */
	static List<String> linesOf(Notice notice) {
		List<String> lines = new ArrayList<>(List.of(""));
		for (String word : notice.title().split(" ")) {
			String last = lines.getLast();
			if (last.isEmpty() || last.length() + 1 + word.length() <= LINE) {
				lines.set(lines.size() - 1, (last + " " + word).strip());
			} else {
				lines.add(word);
			}
		}
		int room = notice.pay().isEmpty() ? 4 : 3;
		if (lines.size() > room) {
			lines = new ArrayList<>(lines.subList(0, room));
			lines.set(room - 1, lines.getLast() + "...");
		}
		while (lines.size() < 4) {
			lines.add("");
		}
		if (!notice.pay().isEmpty()) {
int more = notice.pay().indexOf(", and");
			String pay = (more < 0 ? notice.pay() : notice.pay().substring(0, more)).replace(" and ", " ");
			lines.set(3, pay.length() <= LINE + 3 ? pay : pay.substring(0, LINE));
		}
		return lines;
	}
}
