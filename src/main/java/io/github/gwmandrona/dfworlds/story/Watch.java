package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.March;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Standing;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The guards of a town. They walk from one post to the next, by day and with a lantern by night, and stand there for a while. */
public final class Watch {
	private static final String TAG = NamedCreatures.WATCH_TAG;
	private static final Set<TownPlan.Use> POSTS = EnumSet.of(TownPlan.Use.GATE, TownPlan.Use.MARKET, TownPlan.Use.TRADE, TownPlan.Use.TAVERN, TownPlan.Use.TEMPLE, TownPlan.Use.HALL, TownPlan.Use.TOWER);
	private static final int BUILDINGS_PER_GUARD = 8, MOST = 4;
	private static final int DUSK = 12_000, DAWN = 23_500;
	/** Nobody appears out of thin air in front of a player. */
	private static final double IN_SIGHT = 24;

	private Watch() {}

	static void init() {
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer visitor) || !(entity instanceof Mob guard) || !guard.entityTags().contains(TAG) || guard.getTarget() != null || !CreatureModule.isDfLevel(visitor.level())) return InteractionResult.PASS;
			visitor.sendSystemMessage(Component.literal(guard.getName().getString() + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words(visitor, guard)).withStyle(ChatFormatting.WHITE)));
			guard.getLookControl().setLookAt(visitor, 30, 30);
			return InteractionResult.SUCCESS;
		});
	}

	private static String words(ServerPlayer player, Mob guard) {
		int standing = Standing.of(player, MobRoles.civilizationOf(guard));
		if (Standing.isEnemy(player, MobRoles.civilizationOf(guard))) return "You have some nerve. Leave while I still let you.";
		if (standing < -15) return "I have heard about you. One wrong move, and we will talk again.";
		if (standing >= 50) return "Good to have you here. I sleep better when you are in town.";
		return List.of("Keep your blade in its sheath, and we will get along.", "All quiet. I like it that way.", "If you see goblins, shout. Loudly.", "Strangers are welcome here, as long as they pay for what they take.")
			.get(player.getRandom().nextInt(4));
	}

	/** Call every few seconds for a town that a player is near. {@code here} is everyone in it. */
	static void update(ServerLevel level, StoryLevel story, StoryData told, StoryLevel.PlacedSite place, List<Mob> here) {
		int site = place.site().id();
		if (place.plan().fate().kind() != SiteFate.Kind.STANDING || told.founding(site).isPresent() || Outlaws.isCamp(place.site()) || Outlaws.isRefuge(place.site())) return;
		List<Mob> guards = here.stream().filter(m -> m.isAlive() && m.entityTags().contains(TAG)).toList();
		if (!StoryModule.isRaided(level)) post(level, story, told, place, guards.size());
		boolean dark = isDark(level);
		for (Mob guard : guards) {
			boolean lit = guard.getOffhandItem().is(Items.LANTERN);
			if (dark != lit) {
				guard.setItemSlot(EquipmentSlot.OFFHAND, dark ? new ItemStack(Items.LANTERN) : ItemStack.EMPTY);
				guard.setDropChance(EquipmentSlot.OFFHAND, 0);
			}
			if (guard.getTarget() != null || March.isMarching(guard) || level.getRandom().nextInt(3) > 0) continue;
			BlockPos next = next(level.getRandom(), story, place, guard.blockPosition());
			if (next != null) March.sendTo(guard, next);
		}
	}

	private static boolean isDark(ServerLevel level) {
		long time = Math.floorMod(level.getDefaultClockTime(), 24_000L);
		return time >= DUSK && time < DAWN;
	}

	/** Takes on new guards, but no more than one round of them a day. Losing them means something. */
	private static void post(ServerLevel level, StoryLevel story, StoryData told, StoryLevel.PlacedSite place, int have) {
		int owner = Goods.civilizationOf(story.history(), place.site());
		String race = Goods.peopleOf(story.history(), place.site());
		boolean civilized = story.history().entity(owner).filter(e -> e.type().equals("civilization")).isPresent();
		int wanted = Math.clamp(story.plotsOf(place.site().id()).size() / BUILDINGS_PER_GUARD, 1, MOST);
		if (have >= wanted || !civilized || race.equals("GOBLIN") || story.residents().of(place.site().id()).isEmpty()) return;
		if (!told.markWatched(place.site().id(), level.getGameTime() / 24_000)) return;
		for (int i = have; i < wanted; i++) {
			BlockPos at = next(level.getRandom(), story, place, null);
			for (int tries = 0; at != null && tries < 6 && level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), IN_SIGHT, false) != null; tries++) at = next(level.getRandom(), story, place, null);
			if (at == null || !level.isLoaded(at)) continue;
			while (!level.getBlockState(at).getCollisionShape(level, at).isEmpty() && at.getY() < level.getMaxY()) at = at.above();
			NamedCreatures.spawnWatchman(level, at, owner, race, Stores.STAFF_TAG);
		}
	}

	/** In front of one of the buildings that matter, and not where they are already. */
	private static BlockPos next(RandomSource random, StoryLevel story, StoryLevel.PlacedSite place, BlockPos from) {
		List<StoryLevel.PlacedPlot> all = story.plotsOf(place.site().id());
		List<StoryLevel.PlacedPlot> posts = all.stream().filter(p -> POSTS.contains(p.plot().use())).toList();
		if (posts.size() < 3) posts = all;
		if (posts.isEmpty()) return null;
		StoryLevel.PlacedPlot post = posts.get(random.nextInt(posts.size()));
		BlockPos at = post.at(random.nextInt(5) - 2, 1, post.plot().depth() / 2 + 3);
		return from != null && at.closerThan(from, 8) ? null : at;
	}
}
