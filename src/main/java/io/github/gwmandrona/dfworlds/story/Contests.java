package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.season.Festival;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The foot race and the throwing contest, for players who take part in one right now. */
final class Contests {
	static final int THROWS = 8;
	private static final int THANKS = 5;
	/** A race goes around the outer streets of a town on a grid, or three times around the square of any other. */
	private static final int LONG_WAY = 24, SHORT_WAY = 8, LAPS = 3;
	/** Blocks in a second. Players sprint at 5.6, and walk at 4.3. */
	private static final double RIVAL_SPEED = 4.9;
	private static final double AT_CORNER = 5;
	/** Ticks for the last throw to land, and for a whole contest. */
	private static final int LANDING = 60, LONGEST = 2400;

	private static final class Entry {
		final int site;
		final Festival festival;
		final boolean race;
		/** Ticks since the start, or -1 while a runner is not at the start yet. */
		int ticks = -1;
		int corner, thrown, points, sinceThrow, waited;
		final int[] lit = new int[3];

		Entry(int site, Festival festival, boolean race) {
			this.site = site;
			this.festival = festival;
			this.race = race;
		}
	}

	private final LivingWorld living;
	private final ServerLevel level;
	private final FestivalData data;
	private final Map<UUID, Entry> entries = new HashMap<>();

	Contests(LivingWorld living, ServerLevel level, FestivalData data) {
		this.living = living;
		this.level = level;
		this.data = data;
	}

	boolean isBusy(ServerPlayer player) { return entries.containsKey(player.getUUID()); }

	/** True while someone throws in this town. Two at once could not tell their hits apart. */
	boolean isTaken(int site) { return entries.values().stream().anyMatch(e -> !e.race && e.site == site); }

	void enter(ServerPlayer player, Festival festival, boolean race) {
		entries.put(player.getUUID(), new Entry(festival.siteId(), festival, race));
		if (race) return;
		ItemStack balls = new ItemStack(Items.SNOWBALL, THROWS);
		balls.set(DataComponents.ITEM_NAME, Component.literal("Throwing ball"));
		Purse.give(player, balls);
	}

	// --- The race ----------------------------------------------------------------------------------------------------------

	private static int away(StoryLevel.PlacedSite place) { return place.plan().radius() >= LONG_WAY + 4 && place.plan().ways() == null ? LONG_WAY : SHORT_WAY; }

	static int corners(StoryLevel.PlacedSite place) { return away(place) == LONG_WAY ? 5 : 4 * LAPS + 1; }

	/** The first and the last one are south of the square. */
	static BlockPos corner(StoryLevel story, StoryLevel.PlacedSite place, int index) {
		int away = away(place), last = corners(place);
		if (index == 0 || index == last) return Spoils.ground(story, place, 0, away);
		int[][] square = {{1, 1}, {1, -1}, {-1, -1}, {-1, 1}};
		int[] at = square[(index - 1) % 4];
		return Spoils.ground(story, place, at[0] * away, at[1] * away);
	}

	/** Seconds that the fastest runner in town takes. */
	static int rivalTime(StoryLevel.PlacedSite place) {
		return (int) Math.ceil(8 * away(place) * (away(place) == LONG_WAY ? 1 : LAPS) / RIVAL_SPEED);
	}

	/** Points of the best thrower in town, out of 15 for each throw. */
	static int rivalPoints(Festival festival) { return 40 + Math.floorMod(festival.key().hashCode(), 21); }

	// --- While they last -----------------------------------------------------------------------------------------------------

	/** Call in every tick. */
	void tick() {
		for (Iterator<Map.Entry<UUID, Entry>> i = entries.entrySet().iterator(); i.hasNext();) {
			Map.Entry<UUID, Entry> each = i.next();
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(each.getKey());
			Entry entry = each.getValue();
			StoryLevel.PlacedSite place = living.story().place(entry.site).orElse(null);
			if (player == null || player.level() != level || place == null || !player.isAlive()) {
				i.remove();
				continue;
			}
			boolean over = ++entry.waited > LONGEST || place.distance(player.getBlockX(), player.getBlockZ()) > place.plan().radius() + 32;
			if (over) {
				player.sendSystemMessage(Component.literal("The contest goes on without you.").withStyle(ChatFormatting.GRAY));
				i.remove();
			} else if (entry.race ? run(player, place, entry) : aim(player, place, entry)) {
				i.remove();
			}
		}
	}

	/** True once it is over. */
	private boolean run(ServerPlayer player, StoryLevel.PlacedSite place, Entry entry) {
		BlockPos goal = corner(living.story(), place, entry.corner);
		if (level.getGameTime() % 4 == 0) {
			for (int y = 0; y < 6; y++) level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, true, true, goal.getX() + 0.5, goal.getY() + y * 0.7, goal.getZ() + 0.5, 2, 0.4, 0.2, 0.4, 0);
		}
		if (entry.ticks >= 0) entry.ticks++;
		if (entry.ticks >= 0 && (player.isPassenger() || player.isFallFlying() || player.getAbilities().flying)) {
			player.sendSystemMessage(Component.literal("Only your own feet count in a foot race.").withStyle(ChatFormatting.GRAY));
			return true;
		}
		int rival = rivalTime(place), last = corners(place);
		boolean there = Math.hypot(player.getX() - goal.getX() - 0.5, player.getZ() - goal.getZ() - 0.5) < (entry.corner == 0 ? 2.5 : AT_CORNER) && Math.abs(player.getY() - goal.getY()) < 8;
		if (there && entry.corner == last) {
			double seconds = Math.round(entry.ticks / 2.0) / 10.0;
			finish(player, entry, seconds <= rival, "You ran it in " + seconds + " seconds. The best runner here took " + rival + ".");
			return true;
		}
		if (there) {
			if (entry.corner == 0) entry.ticks = 0;
			entry.corner++;
			ping(player, entry.corner == 1 ? 2 : 1.2F);
			if (entry.corner == 1) player.sendSystemMessage(Component.literal("Go!").withStyle(ChatFormatting.GOLD));
		}
		if (level.getGameTime() % 5 == 0) {
			player.sendOverlayMessage(Component.literal(entry.ticks < 0 ? "Go to the start, south of the square: " + way(player, goal)
				: (entry.corner == last ? "To the finish: " : "Corner " + entry.corner + " of " + (last - 1) + ": ") + way(player, goal) + ". " + entry.ticks / 20 + " of " + rival + " seconds"));
		}
		return false;
	}

	private static String way(ServerPlayer player, BlockPos goal) {
		return Compass.nearby(goal.getX() - player.getBlockX(), goal.getZ() - player.getBlockZ());
	}

	/** A player threw something in this tick. */
	void threw(ServerPlayer player, ItemStack thrown) {
		Entry entry = entries.get(player.getUUID());
		if (entry == null || entry.race || !thrown.is(Items.SNOWBALL) || entry.thrown >= THROWS) return;
		StoryLevel.PlacedSite place = living.story().place(entry.site).orElse(null);
		if (place == null) return;
		if (isTooClose(player, place)) {
			player.sendSystemMessage(Component.literal("That one does not count. Stand at least " + Fairground.THROW + " blocks away.").withStyle(ChatFormatting.GRAY));
		}
		entry.thrown++;
		entry.sinceThrow = 0;
	}

	private boolean isTooClose(ServerPlayer player, StoryLevel.PlacedSite place) {
		return Fairground.targets(living.story(), place).stream().anyMatch(t -> Math.hypot(player.getX() - t.getX() - 0.5, player.getZ() - t.getZ() - 0.5) < Fairground.THROW);
	}

	private boolean aim(ServerPlayer player, StoryLevel.PlacedSite place, Entry entry) {
		List<BlockPos> targets = Fairground.targets(living.story(), place);
		for (int i = 0; i < targets.size(); i++) {
			var target = level.getBlockState(targets.get(i));
			int power = target.is(Blocks.TARGET) ? target.getValue(BlockStateProperties.POWER) : 0;
			// A target glows for a moment after it is hit, the stronger the closer to its middle.
			if (power > 0 && power != entry.lit[i] && entry.thrown > 0 && !isTooClose(player, place)) {
				entry.points += power;
				ping(player, 0.8F + power / 15F);
				player.sendSystemMessage(Component.literal(power >= 13 ? "Right in the middle! " + power + " points." : power + " points.").withStyle(ChatFormatting.GOLD));
			}
			entry.lit[i] = power;
		}
		entry.sinceThrow++;
		int rival = rivalPoints(entry.festival);
		if (entry.thrown >= THROWS && entry.sinceThrow > LANDING) {
			finish(player, entry, entry.points > rival, "You made " + entry.points + " points. The best thrower here made " + rival + ".");
			return true;
		}
		if (level.getGameTime() % 5 == 0) {
			player.sendOverlayMessage(Component.literal("Hit the targets " + way(player, targets.get(1)) + ". " + (THROWS - entry.thrown) + " throws left, " + entry.points + " of " + (rival + 1) + " points"));
		}
		return false;
	}

	private void ping(ServerPlayer player, float pitch) {
		level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.8F, pitch);
	}

	private void finish(ServerPlayer player, Entry entry, boolean won, String words) {
		String what = entry.race ? "race" : "throwing";
		if (!won) {
			player.sendSystemMessage(Component.literal(words + " Ask anyone if you want to try again.").withStyle(ChatFormatting.GRAY));
			return;
		}
		player.sendSystemMessage(Component.literal(words + " You won!").withStyle(ChatFormatting.GOLD));
		level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1);
		level.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 1.5, player.getZ(), 40, 0.6, 0.8, 0.6, 0.1);
		// The prize is given once, however often somebody wins.
		if (!data.first(player.getUUID(), entry.festival.key(), what)) return;
		ItemStack banner = new ItemStack(Items.BANNER.pick(Spoils.colorOf(living.story(), living.story().place(entry.site).orElseThrow().site().ownerId())));
		banner.set(DataComponents.CUSTOM_NAME, Component.literal((entry.race ? "First in the foot race" : "Best throw") + ", " + entry.festival.within() + " of " + entry.festival.year())
			.withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GOLD)));
		Purse.give(player, banner);
		Money.give(player, Coins.silver(Prices.CONTEST));
		Standing.earn(player, living.story().place(entry.site).orElseThrow().site().ownerId(), THANKS);
	}
}
