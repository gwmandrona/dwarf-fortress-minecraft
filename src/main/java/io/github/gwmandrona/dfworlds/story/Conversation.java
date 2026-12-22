package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What a named person says to a player: thanks for a promise kept, a plea for help, or a story. */
final class Conversation {
	private static final int QUEST_STANDING = 10;

	private final ServerLevel level;
	private final StoryLevel story;
	private final ServerPlayer player;
	private final StoryData data;
	private final StoryData.Journal journal;

	Conversation(ServerLevel level, StoryLevel story, ServerPlayer player) {
		this.level = level;
		this.story = story;
		this.player = player;
		data = StoryData.of(level);
		journal = data.journal(player.getUUID());
	}

	void talk(HistoricalFigure speaker) {
		int home = story.history().homeOf(speaker).map(s -> s.id()).orElse(-1);
		if (Standing.isEnemy(player, civilizationOf(home))) {
			say(speaker, "I have nothing to say to an enemy of my people.");
			return;
		}
		for (String key : java.util.List.copyOf(journal.accepted())) {
			Quest quest = story.quest(key).orElse(null);
			// Anyone from the same town can pass on the thanks, in case the one who asked has died.
			if (quest != null && quest.giverSiteId() == home && tryFinish(quest, speaker)) return;
		}
		Optional<Quest> offer = story.questMaker().open(data.deeds()).stream()
			.filter(q -> q.giverId() == speaker.id() && q.targetSiteId() >= 0).findFirst();
		if (offer.isEmpty()) {
			say(speaker, smallTalk(speaker, home));
		} else if (journal.accepted().contains(offer.get().key())) {
			say(speaker, "Is it done? " + direction(offer.get()));
		} else {
			say(speaker, offer.get().plea());
			player.sendSystemMessage(Component.literal("[Promise to help]").withStyle(style -> style.withColor(ChatFormatting.GREEN)
				.withClickEvent(new ClickEvent.RunCommand("/df accept " + offer.get().key()))));
		}
	}

	private boolean tryFinish(Quest quest, HistoricalFigure speaker) {
		Deed.Kind needed = quest.kind() == Quest.Kind.RECOVER_ARTIFACT ? Deed.Kind.RETURNED : Deed.Kind.SLEW;
		boolean done = data.deeds().stream().anyMatch(d -> d.kind() == needed && d.subjectId() == quest.targetId()
			&& d.player().equals(player.getGameProfile().name()));
		if (!done && quest.kind() == Quest.Kind.RECOVER_ARTIFACT) {
			ItemStack relic = heldRelic(quest.targetId());
			if (relic.isEmpty()) return false;
			relic.shrink(1);
			data.add(quest.deed(story.year(level.getGameTime()), player.getGameProfile().name()));
			done = true;
		}
		if (!done) return false;
		journal.accepted().remove(quest.key());
		journal.finished().add(quest.key());
		data.setDirty();
		Standing.change(player, civilizationOf(quest.giverSiteId()), QUEST_STANDING);
		player.giveExperiencePoints(quest.renown() * 4);
		ItemStack reward = new ItemStack(Items.EMERALD, Math.min(64, quest.renown() / 4));
		if (!player.addItem(reward)) player.spawnAtLocation(level, reward);
		say(speaker, "It is done, then. They will carve your name beside the old ones, " + player.getGameProfile().name() + ".");
		return true;
	}

	/** The people of a site: whoever holds it now, else whoever founded it. */
	private int civilizationOf(int siteId) {
		return story.history().site(siteId).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1);
	}

	private ItemStack heldRelic(int artifactId) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (Relics.idOf(stack) == artifactId) return stack;
		}
		return ItemStack.EMPTY;
	}

	void accept(String key) {
		Optional<Quest> open = story.questMaker().open(data.deeds()).stream().filter(q -> q.key().equals(key)).findFirst();
		if (open.isEmpty()) {
			player.sendSystemMessage(Component.literal("Nobody needs that done any more."));
		} else if (journal.accepted().add(key)) {
			data.setDirty();
			player.sendSystemMessage(Component.literal(open.get().title() + ". " + direction(open.get())).withStyle(ChatFormatting.GOLD));
		}
	}

	/** Talk of the town's past, a different memory each day. */
	private String smallTalk(HistoricalFigure speaker, int home) {
		var memories = story.history().site(home).map(s -> new Teller(story.history()).memories(s, 12)).orElse(java.util.List.of());
		if (memories.isEmpty()) return "Quiet days, stranger. May they last.";
		var event = memories.get((int) Math.floorMod(level.getGameTime() / 24_000 + speaker.id(), (long) memories.size()));
		if (journal.knownEvents().add(event.id())) data.setDirty();
		return "They still tell it here. " + new Teller(story.history()).tell(event).orElseThrow();
	}

	/** Distance and compass direction to a quest's place, from where the player stands. */
	String direction(Quest quest) {
		return story.place(quest.targetSiteId()).map(place -> {
			int dx = place.centerX() - player.getBlockX(), dz = place.centerZ() - player.getBlockZ();
			return Names.sentences(story.history().siteName(quest.targetSiteId())) + " is " + Compass.describe(dx, dz) + ".";
		}).orElse("");
	}

	private void say(HistoricalFigure speaker, String words) {
		player.sendSystemMessage(Component.literal(Names.title(speaker.name()) + ": ").withStyle(ChatFormatting.YELLOW)
			.append(Component.literal(words).withStyle(ChatFormatting.WHITE)));
	}
}
