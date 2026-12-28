package io.github.gwmandrona.dfworlds.coin;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.story.Legends;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * What a player owns in coins. The purse takes no room among their things: coins go into it as soon as the player holds
 * them. All amounts are in copper.
 */
public final class Money {
	private static final AttachmentType<Integer> PURSE = AttachmentRegistry.create(Mint.id("purse"),
		builder -> builder.persistent(Codec.INT).copyOnDeath().syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.targetOnly()));
	/** Belongs to the player and not to the character, so whoever they play next inherits it. */
	private static final AttachmentType<Integer> BANK = AttachmentRegistry.create(Mint.id("bank"), builder -> builder.persistent(Codec.INT).copyOnDeath());

	/** A trader's list, which holds coins from the purse for as long as a trade is laid out. */
	public interface Counter {
		void dfworlds$clear(ServerPlayer player);
	}

	private Money() {
	}

	static void init() {
		// Only makes sure that the class, and with it both attachments, is known before any player is loaded.
	}

	/** In the purse. Works on both sides. */
	public static int of(Player player) {
		if (player instanceof ServerPlayer owner) {
			gather(owner);
		}
		return player.getAttachedOrElse(PURSE, 0);
	}

	private static void set(ServerPlayer player, int copper) {
		if (copper <= 0) {
			player.removeAttached(PURSE);
		} else {
			player.setAttached(PURSE, copper);
		}
	}

	public static boolean has(ServerPlayer player, int copper) {
		return of(player) >= copper;
	}

	/** Takes all of it or nothing. */
	public static boolean take(ServerPlayer player, int copper) {
		int before = of(player);
		if (before < copper) {
			return false;
		}
		set(player, before - copper);
		return true;
	}

	public static void give(ServerPlayer player, int copper) {
		if (copper <= 0) {
			return;
		}
		set(player, Coins.add(player.getAttachedOrElse(PURSE, 0), copper));
		player.level().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.15F, 1.7F);
	}

	/** Puts loose coins among the player's things into the purse. */
	static void gather(ServerPlayer player) {
		Inventory things = player.getInventory();
		int found = 0;
		for (int slot = 0; slot < things.getContainerSize(); slot++) {
			ItemStack stack = things.getItem(slot);
			if (Mint.isLoose(stack)) {
				found = Coins.add(found, Mint.worth(stack));
				things.setItem(slot, ItemStack.EMPTY);
			}
		}
		give(player, found);
	}

	/** Takes coins from the ground. False for anything else. */
	public static boolean pickUp(ServerPlayer player, ItemEntity lying) {
		ItemStack stack = lying.getItem();
		if (player.isCreative() || player.isSpectator() || !player.isAlive() || lying.hasPickUpDelay() || !Mint.isLoose(stack)) {
			return false;
		}
		player.take(lying, stack.getCount());
		give(player, Mint.worth(stack));
		lying.discard();
		return true;
	}

	// --- Losing it ---------------------------------------------------------------------------------------------------

	/** Everything in the purse as one item, or an empty stack. The purse is empty afterwards. */
	public static ItemStack takeAll(ServerPlayer player) {
		if (player.containerMenu instanceof MerchantMenu menu) {
			((Counter) menu).dfworlds$clear(player);
		}
		int all = of(player);
		set(player, 0);
		return all == 0 ? ItemStack.EMPTY : Mint.lostPurse(all, Legends.nameOf(player));
	}

	/** The purse falls where its owner died, and lies there until somebody picks it up. */
	public static void drop(ServerPlayer player) {
		if (player.isSpectator() || player.level().getGameRules().get(GameRules.KEEP_INVENTORY)) {
			return;
		}
		ItemStack purse = takeAll(player);
		if (purse.isEmpty()) {
			return;
		}
		// Not out of the world with whoever fell out of it.
		double y = Math.max(player.getY(), player.level().getMinY() + 1);
		ItemEntity lying = new ItemEntity(player.level(), player.getX(), y + 0.3, player.getZ(), purse);
		lying.setDefaultPickUpDelay();
		lying.setUnlimitedLifetime();
		lying.setNoGravity(player.getY() < player.level().getMinY());
		lying.setGlowingTag(true);
		lying.setCustomName(purse.getHoverName());
		lying.setCustomNameVisible(true);
		player.level().addFreshEntity(lying);
	}

	// --- The bank ----------------------------------------------------------------------------------------------------

	public static int saved(ServerPlayer player) {
		return player.getAttachedOrElse(BANK, 0);
	}

	/** Moves as much as there is, up to this amount. @return what was moved */
	public static int deposit(ServerPlayer player, int copper) {
		int moved = Math.min(Math.clamp(copper, 0, of(player)), Integer.MAX_VALUE - saved(player));
		set(player, of(player) - moved);
		player.setAttached(BANK, saved(player) + moved);
		return moved;
	}

	/** Moves as much as there is, up to this amount. @return what was moved */
	public static int withdraw(ServerPlayer player, int copper) {
		int moved = Math.clamp(copper, 0, Math.min(saved(player), Integer.MAX_VALUE - of(player)));
		player.setAttached(BANK, saved(player) - moved);
		give(player, moved);
		return moved;
	}

	/** Coins in the fewest stacks, for a chest. */
	public static List<ItemStack> stacks(int copper, String people) {
		return Coins.count(copper).stream().flatMap(pile -> {
			List<ItemStack> all = new ArrayList<>();
			for (int left = pile.count(); left > 0; left -= Coins.STACK) {
				all.add(Mint.coins(new Coins.Pile(pile.coin(), Math.min(left, Coins.STACK)), people));
			}
			return all.stream();
		}).toList();
	}
}
