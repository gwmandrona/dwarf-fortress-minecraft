package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.ui.HudWatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;

/** How players learn history: by arriving, by reading engravings, and by looking back through a journal. */
final class Discovery {
	private static final int PAGE = 230;
	private static final Set<TownPlan.Use> NO_WALLS = Set.of(TownPlan.Use.DEN, TownPlan.Use.TENT, TownPlan.Use.FIRE);

	/** Where each player was at the last check, so a title shows once per visit. Not worth saving. */
	private final Map<UUID, Integer> lastSite = new HashMap<>();

	void checkArrival(ServerLevel level, StoryLevel story, ServerPlayer player) {
		StoryLevel.PlacedSite place = story.placeAround(player.blockPosition()).orElse(null);
		int id = place == null ? -1 : place.site().id();
		Integer before = lastSite.put(player.getUUID(), id);
		if (place == null || before != null && before == id) return;
		if (!HudWatch.announce(player, Names.title(place.site().name()), standing(level, story, place))) {
			player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(standing(level, story, place))));
			player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(Names.title(place.site().name())).withStyle(ChatFormatting.GOLD)));
		}
		StoryData data = StoryData.of(level);
		StoryData.Journal journal = data.journal(player.getUUID());
		if (journal.visitedSites().add(id)) data.setDirty();
		RumorMarks.arrived(player, journal, id);
		StoryModule.livingOf(level).ifPresent(living -> living.scarcity().learn(player, id));
	}

	/** How the place fares now, counting what players have done. */
	static String standing(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place) {
		return StoryData.of(level).founding(place.site().id())
			.map(d -> {
				StoryData data = StoryData.of(level);
				int site = place.site().id();
				Settlement size = data.has(Deed.Kind.BECAME_TOWN, site) ? Settlement.TOWN
					: data.has(Deed.Kind.BECAME_VILLAGE, site) ? Settlement.VILLAGE : Settlement.HAMLET;
				return "A " + size.title() + (d.kind() == Deed.Kind.FOUNDED ? ", founded by " : ", reclaimed by ") + d.player() + " in the year " + d.year() + ".";
			})
			.or(() -> StoryModule.livingOf(level).flatMap(living -> living.festivities().subtitle(place.site().id())))
			.or(() -> StoryModule.livingOf(level).flatMap(living -> living.scarcity().subtitle(place.site().id())))
			.or(() -> Delving.describe(level, story, place.site().id()))
			.orElseGet(() -> conqueror(story, place).orElseGet(() -> fortune(story, place).orElseGet(() ->
				SiteFate.isMysterious(place.site()) ? "It was here before history began." : place.plan().fate().describe(story.history()))));
	}

	private static Optional<String> fortune(StoryLevel story, StoryLevel.PlacedSite place) {
		return place.plan().fate().kind() == SiteFate.Kind.STANDING ? Fortunes.of(story.history(), place.site()) : Optional.empty();
	}

	/** Says who rules here if the town changed hands since the export. */
	private static Optional<String> conqueror(StoryLevel story, StoryLevel.PlacedSite place) {
		if (story.built().world().site(place.site().id()) == null) return Optional.empty();
		int before = story.built().world().site(place.site().id()).ownerId(), now = place.site().ownerId();
		return place.plan().fate().kind() == SiteFate.Kind.STANDING && before >= 0 && now != before
			? Optional.of("Now in the hands of " + story.history().entityName(now) + ".") : Optional.empty();
	}

	void forget(UUID player) {
		lastSite.remove(player);
	}

	/** Reads the engraving at this position, if there is one. */
	boolean read(ServerLevel level, StoryLevel story, ServerPlayer player, BlockPos pos) {
		for (StoryLevel.PlacedSite place : story.places()) {
			if (!place.contains(pos.getX(), pos.getZ())) continue;
			List<StoryLevel.PlacedPlot> plots = story.plotsOf(place.site().id());
			for (int i = 0; i < plots.size(); i++) {
				TownPlan.Plot plot = plots.get(i).plot();
				if (NO_WALLS.contains(plot.use()) || !plots.get(i).at(plot.width() / 2, 2, 0).equals(pos)) continue;
				if (!plot.name().isEmpty()) player.sendSystemMessage(Component.literal(plot.name()).withStyle(ChatFormatting.GOLD));
				List<HistoricalEvent> memories = new Teller(story.history()).memories(place.site(), plots.size());
				if (memories.isEmpty()) {
					player.sendSystemMessage(Component.literal("The engraving is worn smooth.").withStyle(ChatFormatting.GRAY));
					return true;
				}
				HistoricalEvent event = memories.get(i % memories.size());
				player.sendSystemMessage(Component.literal(new Teller(story.history()).tell(event).orElseThrow()).withStyle(ChatFormatting.ITALIC));
				StoryData data = StoryData.of(level);
				if (data.journal(player.getUUID()).knownEvents().add(event.id())) data.setDirty();
				return true;
			}
		}
		return false;
	}

	/** Everything the player has learned and done, as a book. */
	static ItemStack journal(ServerLevel level, StoryLevel story, ServerPlayer player) {
		StoryData data = StoryData.of(level);
		StoryData.Journal journal = data.journal(player.getUUID());
		Teller teller = new Teller(story.history());
		List<String> lines = new ArrayList<>();
		lines.add("Places I have seen:");
		journal.visitedSites().forEach(id -> lines.add("- " + Names.title(story.history().siteName(id))));
		lines.add("What I have learned:");
		journal.knownEvents().stream().map(story.world()::event).filter(java.util.Objects::nonNull)
			// What players did comes later in the book.
			.filter(e -> !e.fields().has(Events.PLAYER))
			.sorted(History.ORDER)
			.forEach(e -> teller.tell(e).ifPresent(lines::add));
		lines.add("What came after:");
		data.deeds().forEach(d -> lines.add(d.tell(story.history())));

		List<Filterable<Component>> pages = new ArrayList<>();
		StringBuilder page = new StringBuilder();
		for (String line : lines) {
			if (!page.isEmpty() && page.length() + line.length() > PAGE) {
				pages.add(Filterable.passThrough(Component.literal(page.toString())));
				page.setLength(0);
			}
			page.append(line).append("\n\n");
		}
		pages.add(Filterable.passThrough(Component.literal(page.toString())));
		// A book holds 100 pages. The newest ones matter most.
		List<Filterable<Component>> kept = pages.size() > 100 ? pages.subList(pages.size() - 100, pages.size()) : pages;
		ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
		book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Travels and Histories"),
			Legends.nameOf(player), 0, List.copyOf(kept), true));
		return book;
	}
}
