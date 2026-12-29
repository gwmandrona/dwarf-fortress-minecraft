package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.civic.Town;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/** A player at one of their tasks, right now. */
record Shift(ServerPlayer player, Town town, Post post, Assignment task) {
	ServerLevel level() {
		return player.level();
	}

	StoryLevel story() {
		return town.story();
	}

	/** Puts down how far they have come, and gives the same again as it is now. */
	Shift save(Assignment now) {
		Post changed = post.with(now);
		JobData.of(level()).put(player.getUUID(), changed);
		return new Shift(player, town, changed, now);
	}

	/** What happened, in the chat. */
	void tell(String words) {
		player.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.GOLD));
	}

	/** Something short that is not worth keeping. */
	void hint(String words) {
		player.sendOverlayMessage(Component.literal(words));
	}

	/** From the centre of the town, along the longer axis. */
	int distance() {
		return town.place().distance(player.getBlockX(), player.getBlockZ());
	}

	String nameOf(int figure) {
		return Names.title(story().history().figureName(figure));
	}

	/** Those of these people who can be seen and spoken to now. */
	List<? extends Villager> bodies() {
		StoryLevel.PlacedSite place = town.place();
		return level().getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && !v.isBaby() && Inhabitants.figureId(v) >= 0 && place.contains(v.getBlockX(), v.getBlockZ()));
	}

	/** Null if it is not in a part of the world that is running, or no more. */
	Entity entity(String id) {
		return id == null ? null : level().getEntity(UUID.fromString(id));
	}
}
