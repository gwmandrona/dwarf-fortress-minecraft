package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.guild.Chapter;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.guild.GuildTalk;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/** In every house of a guild somebody opens the door, hands out work, and passes on what the masters say. */
public final class GuildKeepers {
	private static final String TAG = "dfworlds.guild_keeper.";
	/** Until the house stands, they can be found here. */
	private static final List<Use> PLACES = List.of(Use.TAVERN, Use.MARKET, Use.HALL);
	private static final int REACH = 64, SEARCH_DAYS = 1;

	private GuildKeepers() {}

	/** Null for everybody else. */
	public static Craft craftOf(Entity entity) {
		if (!(entity instanceof Villager)) return null;
		for (Craft craft : Craft.values()) if (entity.entityTags().contains(TAG + craft.name())) return craft;
		return null;
	}

	public static boolean isKeeper(Entity entity) { return craftOf(entity) != null; }

	/** Traders, apothecaries, rune carvers and cooks have other numbers. */
	private static int key(Town town, Craft craft) { return -3_000_000 - craft.ordinal() * 1_000_000 - town.id(); }

	/** Called every second for each town with players in it. */
	static void visit(Town town) {
		for (Craft craft : Craft.values()) visit(town, craft, GuildModule.chapterAt(town.level(), town.id(), craft));
	}

	private static void visit(Town town, Craft craft, Chapter chapter) {
		ServerLevel level = town.level();
		StoryLevel.PlacedSite place = town.place();
		int reach = place.plan().radius() + REACH;
		AABB around = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		List<Villager> here = level.getEntitiesOfClass(Villager.class, around, v -> v.isAlive() && craftOf(v) == craft);
		if (chapter == null) {
			here.forEach(Entity::discard);
			return;
		}
		BlockPos house = GuildModule.houseAt(town.story(), town.id(), craft).map(GuildModule::keeperSpot).orElse(null);
		if (!here.isEmpty()) {
			Villager keeper = here.getFirst();
			here.subList(1, here.size()).forEach(Entity::discard);
			if (house != null && !house.equals(keeper.getHomePosition()) && level.isPositionEntityTicking(house)) keeper.setHomeTo(house, 4);
			if (keeper.hasHome()) Taverns.stayNear(keeper, keeper.getHomePosition(), 3);
			return;
		}
		CivicData data = CivicData.of(level);
		long day = Faith.day(level);
		Long before = data.traderCame(key(town, craft));
		if (before != null && day - before < SEARCH_DAYS) return;
		BlockPos post = house == null ? Bankers.post(town, PLACES, 18 + 3 * craft.ordinal(), 10 + 2 * craft.ordinal()) : level.isPositionEntityTicking(house) ? house : null;
		if (post != null && spawn(town, craft, post) != null) data.traderComes(key(town, craft), day);
	}

	public static Villager spawn(Town town, Craft craft, BlockPos post) {
		Villager keeper = Taverns.employ(town, post, craft.isSecret() ? "Storekeeper" : "Keeper of " + craft.houseTitle(), TAG + craft.name());
		if (keeper != null) keeper.setHomeTo(post, 4);
		return keeper;
	}

	static void approach(ServerPlayer player, Villager keeper) {
		Town town = Taverns.townOf(player, keeper);
		Chapter chapter = town == null ? null : GuildModule.chapterAt(town.level(), town.id(), craftOf(keeper));
		if (chapter == null) return;
		Listening.begin(player, keeper, true);
		say(player, town, keeper, chapter, GuildTalk.open(player, chapter, town.id()));
	}

	/** The id comes from the client, so nothing about it is certain. */
	static void reply(ServerPlayer player, Villager keeper, String id) {
		Town town = Taverns.townOf(player, keeper);
		Chapter chapter = town == null ? null : GuildModule.chapterAt(town.level(), town.id(), craftOf(keeper));
		Answer answer = chapter == null ? null : GuildTalk.answer(player, chapter, town.id(), id);
		if (answer == null) return;
		// What they did may have changed the guild.
		Chapter now = GuildModule.chapterAt(town.level(), town.id(), chapter.guild().craft());
		say(player, town, keeper, now == null ? chapter : now, answer);
	}

	private static void say(ServerPlayer player, Town town, Villager keeper, Chapter chapter, Answer answer) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			player.sendSystemMessage(Component.literal(answer.words()));
			return;
		}
		List<TalkView.Reply> all = new ArrayList<>(answer.replies() == null ? GuildTalk.usual(player, chapter, town.id()) : answer.replies());
		all.add(new TalkView.Reply(TalkView.FAREWELL, "Farewell."));
		boolean knows = GuildModule.knows(player, chapter);
		String title = knows ? chapter.guild().name() + " in " + town.name() : "keeps an old storehouse in " + town.name();
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(keeper.getId(), keeper.getName().getString(), title, answer.words(), all)));
	}
}
