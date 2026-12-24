package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.cavern.TribeData.Fate;
import io.github.gwmandrona.dfworlds.cavern.TribeData.Tie;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** What the animal peoples have to say. Until they trust someone, that is not much. */
final class TribeTalk {
	private static final String TRADE = "tribe.trade", GIFT = "tribe.gift", PLACE = "tribe.place", TROUBLE = "tribe.trouble", HUNT = "tribe.hunt", BACK = "tribe.back";
	private static final TalkView.Reply FAREWELL = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");
	private static final int NEIGHBORS = 400;

	private final ServerPlayer player;
	private final ServerLevel level;
	private final Mob speaker;
	private final Tribe tribe;
	private final DfTerrain terrain;
	private final Fate fate;
	private final Tie tie;

	TribeTalk(ServerPlayer player, Mob speaker, Tribe tribe, DfTerrain terrain) {
		this.player = player;
		this.speaker = speaker;
		this.tribe = tribe;
		this.terrain = terrain;
		level = player.level();
		fate = TribeData.of(level).fate(tribe.key());
		tie = Tribes.tie(level, tribe, player);
	}

	void begin() {
		if (!trusts()) {
			say(tribe.people().gesture() + ". It does not seem to know your words." + (Tribes.worthOf(player.getMainHandItem(), tribe.people()) > 0
				? " It looks at what you are holding." : " A gift might help."), usual());
		} else if (owesThanks()) {
			thank();
		} else if (tie.trust >= Trust.FRIEND) {
			say("Friend of the " + tribe.name() + "! Sit by our fire. What is ours, you may see.", usual());
		} else {
			say("Sky-walker. You bring good things, you may stay. What you want?", usual());
		}
	}

	void reply(String id) {
		switch (id) {
			case GIFT -> give();
			case BACK -> say("Good. What else?", usual());
			case TRADE -> {
				if (trusts()) trade();
			}
			case PLACE -> {
				if (trusts()) say(place(), usual());
			}
			case TROUBLE -> {
				if (trusts() && fate.hunt == null) {
					String beast = CavernBeast.terrorOf(tribe.layer()).title().toLowerCase(Locale.ROOT);
					say("A " + beast + " hunts near our fire. It takes the young ones. Our spears are too few. Kill it, and we will not forget.",
						List.of(new TalkView.Reply(HUNT, "I will kill it."), new TalkView.Reply(BACK, "That is not my fight.")));
				}
			}
			case HUNT -> {
				if (trusts() && fate.hunt == null) {
					say(Tribes.sendAfterTerror(player, terrain, tribe) ? "Brave! I scratch the place on your map. Bring light, and do not stand still."
						: "Ah. The young ones say it has gone away. Good.", usual());
				}
			}
			default -> { }
		}
	}

	private boolean trusts() {
		return tie.trust >= Trust.TRADES;
	}

	private List<TalkView.Reply> usual() {
		List<TalkView.Reply> replies = new ArrayList<>();
		ItemStack held = player.getMainHandItem();
		if (trusts()) {
			replies.add(new TalkView.Reply(TRADE, "Show me what you have."));
			replies.add(new TalkView.Reply(PLACE, "What should I know about this place?"));
			if (fate.hunt == null) {
				replies.add(new TalkView.Reply(TROUBLE, "Does anything trouble you?"));
			}
		}
		if (Tribes.worthOf(held, tribe.people()) > 0) {
			replies.add(new TalkView.Reply(GIFT, "(Give 1 " + held.getHoverName().getString() + ")"));
		}
		replies.add(trusts() ? FAREWELL : new TalkView.Reply(TalkView.FAREWELL, "(Step back)"));
		return replies;
	}

	// --- Gifts and thanks --------------------------------------------------------------------------------------------

	private void give() {
		ItemStack held = player.getMainHandItem();
		int worth = Tribes.worthOf(held, tribe.people());
		if (worth <= 0) {
			begin();
			return;
		}
		long today = level.getGameTime() / Tribes.DAY;
		if (tie.giftDay != today) {
			tie.giftDay = today;
			tie.gifts = 0;
		}
		int gain = Trust.gift(worth, tie.gifts);
		if (gain <= 0) {
			say(trusts() ? "Enough! Our hands are full today. Come back when the fire has burned down." : tribe.people().gesture() + ". It has had enough for today.", usual());
			return;
		}
		tie.gifts++;
		held.consume(1, player);
		sound(SoundEvents.ITEM_PICKUP);
		boolean before = trusts();
		Tribes.change(player, tribe, gain);
		if (!before && trusts()) {
			say("Good. Good! You are not like the others from above. We talk now.", usual());
		} else if (!trusts()) {
			say(tribe.people().gesture() + "." + (worth == 3 ? " It holds your gift up for all to see." : worth == 2 ? " It turns your gift over and over." : " It sniffs at your gift, and keeps it."), usual());
		} else {
			say(worth == 3 ? "For us? This is a great gift!" : "We thank you.", usual());
		}
	}

	private boolean owesThanks() {
		return fate.hunt != null && fate.hunt.done && !fate.hunt.paid && fate.hunt.hunter.equals(player.getUUID());
	}

	private void thank() {
		fate.hunt.paid = true;
		TribeData.of(level).setDirty();
		ItemStack thanks = switch (tribe.layer()) {
			case 0 -> new ItemStack(CampBuilder.item("emerald"), 5);
			case 1 -> new ItemStack(CampBuilder.item("diamond"), 2);
			default -> new ItemStack(CampBuilder.item("dfworlds:raw_adamantine"), 2);
		};
		String what = thanks.getCount() + " " + thanks.getHoverName().getString();
		if (!player.addItem(thanks)) player.spawnAtLocation(level, thanks);
		say("You killed it! The young ones sleep again. This we kept for one like you. (" + what + ")", usual());
	}

	// --- What they know ----------------------------------------------------------------------------------------------

	private String place() {
		List<String> known = new ArrayList<>();
		int[] down = terrain.wayDown(tribe.layer(), tribe.x(), tribe.z());
		if (down != null) {
			known.add("There is a way down, " + where(down[0], down[1]) + ". It is darker there.");
		} else if (tribe.layer() == 2) {
			known.add("Below us is only fire. Some say there is something below the fire. We do not dig.");
		}
		Tribes.nearest(level, terrain, tribe.layer(), tribe.x(), tribe.z(), NEIGHBORS, tribe).ifPresent(other -> known.add(other.people().plural() + " have their fire "
			+ where(other.x(), other.z()) + "." + switch (other.temper()) {
				case FRIENDLY -> " They are good to strangers.";
				case WARY -> " They do not trust anyone.";
				case FIERCE -> " They kill who comes empty-handed.";
			}));
		known.add(switch (tribe.layer()) {
			case 0 -> "In the dark spots, look for webs. Who sees many webs should go back.";
			case 1 -> "The tall ones with long arms do nothing, if you do not look in their eyes.";
			default -> "The heads that fly come in a swarm. Put your back to a wall.";
		});
		known.add("The purple caps are good to eat. Put one in dark, wet ground, and there will be more.");
		int turn = (int) (level.getGameTime() / 40 % known.size());
		return known.get(turn) + (known.size() > 1 ? " Ask again, there is more." : "");
	}

	private String where(int x, int z) {
		return Compass.describe(x - player.getBlockX(), z - player.getBlockZ());
	}

	// --- Trade -------------------------------------------------------------------------------------------------------

	private void trade() {
		Listening.end(player);
		Shop shop = new Shop();
		shop.setTradingPlayer(player);
		Component title = Component.literal(tribe.people().singular() + " of the " + tribe.name());
		player.openMenu(new SimpleMenuProvider((id, inventory, customer) -> new Counter(id, inventory, shop), title))
			.ifPresent(id -> player.sendMerchantOffers(id, shop.getOffers(), 1, 0, false, false));
	}

	/** Minecraft expects whoever trades to be an entity, and plays a sound where it stands when a player shift-clicks. */
	private static final class Counter extends MerchantMenu {
		private final Shop shop;

		private Counter(int id, Inventory inventory, Shop shop) {
			super(id, inventory, shop);
			this.shop = shop;
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			shop.silent = true;
			try {
				return super.quickMoveStack(player, slot);
			} finally {
				shop.silent = false;
			}
		}
	}

	/** Trades that belong to the tribe, not to the one who offers them. */
	private final class Shop implements Merchant {
		private final List<Integer> shown = new ArrayList<>();
		private MerchantOffers offers = new MerchantOffers();
		private Player customer;
		/** Minecraft leaves the sound out for a merchant that is only a copy in a player's game. */
		private boolean silent;

		private Shop() {
			long today = level.getGameTime() / Tribes.DAY;
			List<Barter.Deal> deals = Barter.of(tribe);
			if (fate.stockDay != today || fate.sold.size() != deals.size()) {
				fate.stockDay = today;
				fate.sold = new ArrayList<>(Collections.nCopies(deals.size(), 0));
				TribeData.of(level).setDirty();
			}
			for (int i = 0; i < deals.size(); i++) {
				Barter.Deal deal = deals.get(i);
				if (!deal.friends() || tie.trust >= Trust.FRIEND) {
					shown.add(i);
					offers.add(new MerchantOffer(new ItemCost(CampBuilder.item(deal.wants()), deal.wantsCount()), Optional.empty(),
						new ItemStack(CampBuilder.item(deal.gives()), deal.givesCount()), fate.sold.get(i), deal.times(), 1, 0));
				}
			}
		}

		@Override
		public void setTradingPlayer(Player player) {
			customer = player;
		}

		@Override
		public Player getTradingPlayer() {
			return customer;
		}

		@Override
		public MerchantOffers getOffers() {
			return offers;
		}

		@Override
		public void overrideOffers(MerchantOffers replacement) {
			offers = replacement;
		}

		@Override
		public void notifyTrade(MerchantOffer offer) {
			offer.increaseUses();
			int deal = shown.get(offers.indexOf(offer));
			fate.sold.set(deal, fate.sold.get(deal) + 1);
			TribeData.of(level).setDirty();
			long today = level.getGameTime() / Tribes.DAY;
			if (tie.tradeDay != today) {
				tie.tradeDay = today;
				Tribes.change(player, tribe, Trust.TRADED);
			}
		}

		@Override
		public void notifyTradeUpdated(ItemStack stack) {
		}

		@Override
		public int getVillagerXp() {
			return 0;
		}

		@Override
		public void overrideXp(int xp) {
		}

		@Override
		public boolean showProgressBar() {
			return false;
		}

		@Override
		public SoundEvent getNotifyTradeSound() {
			return SoundEvents.ITEM_PICKUP;
		}

		@Override
		public boolean isClientSide() {
			return silent;
		}

		@Override
		public boolean stillValid(Player player) {
			return speaker.isAlive() && player.distanceTo(speaker) <= Listening.TALKING_DISTANCE && !Tribes.isEnemy(TribeTalk.this.player, tribe.key());
		}
	}

	private void sound(SoundEvent sound) {
		level.playSound(null, speaker.blockPosition(), sound, SoundSource.NEUTRAL, 1, 0.8F);
	}

	private void say(String words, List<TalkView.Reply> replies) {
		boolean hasScreen = ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE);
		Listening.begin(player, speaker, hasScreen);
		String name = speaker.getName().getString();
		if (hasScreen) {
			ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(speaker.getId(), name, "of " + tribe.title(), words, replies)));
		} else {
			player.sendSystemMessage(Component.literal(name + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words).withStyle(ChatFormatting.WHITE)));
		}
	}
}
