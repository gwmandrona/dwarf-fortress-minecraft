package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Prices;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;

/** Someone who asks for help with something hard. */
public final class BountyScenes {
	private BountyScenes() {
	}

	/** The one of this test. Once it is done, nobody asks for it any more. */
	private static Quest asked;

	private static Quest quest(ServerPlayer player) {
		if (asked != null) {
			return asked;
		}
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		asked = story.questMaker().open(StoryData.of(level).deeds()).stream().filter(q -> q.renown() >= Prices.CHOICE_RENOWN && q.targetSiteId() >= 0
			&& story.place(q.giverSiteId()).filter(p -> !p.plan().underground()).isPresent()).findFirst().orElseThrow();
		return asked;
	}

	public static void visitGiver(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		StoryLevel.PlacedSite town = story.place(quest(player).giverSiteId()).orElseThrow();
		int x = town.centerX() + 6, z = town.centerZ() + 6;
		player.teleportTo(player.level(), x + 0.5, story.dry().at(x, z) + 1, z + 0.5, Set.of(), 180, 5, true);
	}

	private static Villager giver(ServerPlayer player) {
		int id = quest(player).giverId();
		return player.level().getEntities(EntityTypes.VILLAGER, v -> Inhabitants.figureId(v) == id).stream().findFirst().orElse(null);
	}

	/** False until they are there. */
	public static boolean bringGiver(ServerPlayer player) {
		Villager giver = giver(player);
		if (giver != null) {
			giver.teleportTo(player.getX(), player.getY(), player.getZ() - 2.5);
		}
		return giver != null;
	}

	public static void talkToGiver(ServerPlayer player) {
		UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, giver(player), null);
	}

	/** As if the deed were done. */
	public static void finish(ServerPlayer player) {
		StoryData data = StoryData.of(player.level());
		Quest quest = quest(player);
		data.journal(player.getUUID()).accepted().add(quest.key());
		data.add(quest.deed(StoryModule.storyOf(player.level()).orElseThrow().year(), Legends.nameOf(player)));
	}
}
