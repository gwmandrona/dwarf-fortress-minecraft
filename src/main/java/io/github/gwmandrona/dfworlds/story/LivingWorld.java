package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.living.Ambition;
import io.github.gwmandrona.dfworlds.living.Ambitions;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.News;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * One level whose history goes on while it is played. A season is worked out on another thread, then swapped in, so the
 * game never waits for it. Use it only from the server's own thread.
 */
final class LivingWorld {
	/** Everything within this many blocks of a player's town counts as the player being there. */
	private static final int PRESENCE = 64;
	private static final int HEADLINES = 2;
	private static final String[] SEASONS = {"Spring", "Summer", "Autumn", "Winter"};

	private record Turn(List<HistoricalEvent> events, StoryLevel story, Ambitions ambitions, List<HistoricalEvent> since, int seasons) {}

	private final ServerLevel level;
	private final LivingData data;
	private final Upkeep upkeep;
	/** Null if history cannot go on. While {@link #next} is running, only that touches it. */
	private Chronicler chronicler;
	private CompletableFuture<Turn> next;
	private int countedDeeds;

	private StoryLevel story;
	private Ambitions ambitions;
	private List<HistoricalEvent> since;
	private int seasons;

	LivingWorld(ServerLevel level, StoryLevel exported) {
		this.level = level;
		data = LivingData.of(level);
		upkeep = new Upkeep(this, data);
		story = exported;
		ambitions = new Ambitions(exported.history());
		since = List.of();
		if (!exported.history().ownersKnown()) {
			DfWorldsMod.LOGGER.warn("This export does not say who holds each town, so its history stands still. Export it with DFHack to change that.");
			return;
		}
		chronicler = new Chronicler(exported.world(), data.log(), level.getSeed());
		if (!data.log().isEmpty()) show(turn(chronicler, exported, List.of(), data.quests()));
	}

	StoryLevel story() { return story; }
	Upkeep upkeep() { return upkeep; }
	/** Everything worth telling that happened since the export, oldest first. */
	List<HistoricalEvent> since() { return since; }
	int seasons() { return seasons; }
	Ambition ambitionOf(HistoricalFigure figure) { return ambitions.of(figure); }

	String date() {
		return SEASONS[seasons % 4] + " of the year " + story.year();
	}

	void tick(int ticks) {
		if (next != null) {
			if (next.isDone()) finish();
			return;
		}
		int minutes = level.getGameRules().get(HistoryRules.SEASON_MINUTES);
		if (chronicler == null || minutes == 0 || level.players().isEmpty()) return;
		if (data.addTicks(ticks) >= minutes * 1200) begin();
	}

	/** For the command, and for tests. Waits until it is done. */
	void passNow(int count) {
		if (next != null) finish();
		for (int i = 0; i < count && chronicler != null; i++) {
			begin();
			finish();
		}
	}

	private void begin() {
		StoryData told = StoryData.of(level);
		// Quests change only when a season passes, so this is the moment to write down the ones players know.
		told.remembered().forEach(key -> story.quest(key).ifPresent(data::keep));
		Shield shield = shield(told);
		countedDeeds = told.deeds().size();
		List<Deed> deeds = List.copyOf(told.deeds().subList(Math.min(data.deeds(), countedDeeds), countedDeeds));
		Map<String, Quest> promised = Map.copyOf(data.quests());
		Chronicler writer = chronicler;
		StoryLevel before = story;
		next = CompletableFuture.supplyAsync(() -> turn(writer, before, writer.pass(shield, deeds), promised));
	}

	private static Turn turn(Chronicler writer, StoryLevel before, List<HistoricalEvent> events, Map<String, Quest> promised) {
		return new Turn(events, before.after(writer.history(), promised), writer.ambitions(), List.copyOf(writer.present().told()), writer.present().seasons());
	}

	private void finish() {
		CompletableFuture<Turn> done = next;
		next = null;
		Turn turn;
		try {
			turn = done.join();
		} catch (RuntimeException e) {
			// It may have stopped halfway. The saved log is still whole, so the next start of the world tries again.
			DfWorldsMod.LOGGER.error("History could not go on, and stands still until this world is loaded again", e);
			chronicler = null;
			return;
		}
		data.turn(turn.events(), countedDeeds);
		show(turn);
		level.players().forEach(player -> announce(player, turn.events()));
	}

	private void show(Turn turn) {
		story = turn.story();
		ambitions = turn.ambitions();
		since = turn.since();
		seasons = turn.seasons();
		CreatureModule.worldChanged(level, story.world());
	}

	/** Tells the date, and the biggest news from places the player has been to. */
	private void announce(ServerPlayer player, List<HistoricalEvent> events) {
		player.sendSystemMessage(Component.literal(date() + ".").withStyle(ChatFormatting.GRAY));
		StoryData told = StoryData.of(level);
		StoryData.Journal journal = told.journal(player.getUUID());
		Teller teller = new Teller(story.history());
		events.stream().filter(e -> !e.fields().has(Events.PLAYER) && News.isBig(story.history(), e))
			.filter(e -> journal.visitedSites().contains(History.id(e, History.SITE)) && teller.tell(e).isPresent()).limit(HEADLINES).forEach(e -> {
				player.sendSystemMessage(Component.literal("Word reaches you. " + teller.tell(e).orElseThrow()).withStyle(ChatFormatting.GOLD));
				journal.knownEvents().add(e.id());
				told.setDirty();
			});
	}

	private Shield shield(StoryData told) {
		Set<Integer> sites = new HashSet<>(), figures = new HashSet<>(), artifacts = new HashSet<>(data.treasures());
		for (StoryLevel.PlacedSite place : story.places()) {
			int site = place.site().id();
			if (level.players().stream().noneMatch(p -> place.distance(p.getBlockX(), p.getBlockZ()) <= place.plan().radius() + PRESENCE)) continue;
			sites.add(site);
			story.history().livingAt(site).forEach(f -> figures.add(f.id()));
		}
		for (Deed deed : told.deeds()) {
			if (deed.kind() == Deed.Kind.RECLAIMED) sites.add(deed.subjectId());
			if (deed.kind() == Deed.Kind.RETURNED) artifacts.add(deed.subjectId());
		}
		for (String key : told.promised()) {
			Quest quest = story.quest(key).orElse(null);
			if (quest == null) continue;
			sites.add(quest.giverSiteId());
			sites.add(quest.targetSiteId());
			if (quest.kind() == Quest.Kind.RECOVER_ARTIFACT) {
				artifacts.add(quest.targetId());
				story.history().artifact(quest.targetId()).map(Artifact::holderId).ifPresent(figures::add);
			} else {
				figures.add(quest.targetId());
			}
		}
		return new Shield(sites, figures, artifacts);
	}
}
