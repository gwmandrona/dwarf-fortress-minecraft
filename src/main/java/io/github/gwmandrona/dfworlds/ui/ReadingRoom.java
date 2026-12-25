package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.archive.Archive;
import io.github.gwmandrona.dfworlds.archive.Leaf;
import io.github.gwmandrona.dfworlds.archive.Reader;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** The server's side of the legends: looks things up in the {@link Archive}, and decides what each player may read. */
public final class ReadingRoom {
	private record Shelved(History history, CompletableFuture<Archive> archive) {
	}

	/** Sorting a long history takes a moment, so it happens on another thread, and only once somebody wants to read. */
	private static final Map<ServerLevel, Shelved> ARCHIVES = new WeakHashMap<>();

	private ReadingRoom() {
	}

	static void init() {
		ReadingPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(ReadingPayloads.Search.TYPE, (search, context) -> consult(context.server(), context.player(), (archive, reader) ->
			ServerPlayNetworking.send(context.player(), new ReadingPayloads.Found(archive.list(search.shelf(), search.query(), search.offset(), reader)))));
		ServerPlayNetworking.registerGlobalReceiver(ReadingPayloads.Look.TYPE, (look, context) -> consult(context.server(), context.player(), (archive, reader) -> {
			Leaf leaf = archive.read(look.ref(), look.offset(), look.everything(), reader);
			boolean onMap = look.ref().kind() == Ref.Kind.SITE && StoryModule.storyOf(context.player().level())
				.filter(story -> story.place(look.ref().id()).isPresent() && AdventurerViews.knownPlaces(context.player(), story).contains(look.ref().id())).isPresent();
			ServerPlayNetworking.send(context.player(), new ReadingPayloads.Show(leaf, onMap));
		}));
	}

	private static void consult(MinecraftServer server, ServerPlayer player, BiConsumer<Archive, Reader> then) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			player.sendOverlayMessage(Component.translatable("journal.dfworlds.no_world"));
			return;
		}
		archiveOf(player.level(), story.history()).whenCompleteAsync((archive, failure) -> {
			if (failure != null) {
				DfWorldsMod.LOGGER.error("Could not sort the legends", failure);
			} else if (!player.hasDisconnected()) {
				StoryModule.storyOf(player.level()).ifPresent(now -> then.accept(archive, readerFor(player, now, archive)));
			}
		}, server);
	}

	/** Made again once history has moved on. */
	public static CompletableFuture<Archive> archiveOf(ServerLevel level, History history) {
		Shelved shelved = ARCHIVES.get(level);
		if (shelved == null || shelved.history() != history) {
			shelved = new Shelved(history, CompletableFuture.supplyAsync(() -> new Archive(history)));
			ARCHIVES.put(level, shelved);
		}
		return shelved.archive();
	}

	public static Reader readerFor(ServerPlayer player, StoryLevel story, Archive archive) {
		List<Deed> unwritten = StoryModule.unwrittenDeeds(player.level());
		if (player.level().getGameRules().get(WorldSettings.OPEN_LEGENDS)) {
			return new Reader(true, Set.of(), Set.of(), unwritten);
		}
		History history = story.history();
		Set<Ref> known = new HashSet<>();
		Set<Integer> places = new HashSet<>(AdventurerViews.knownPlaces(player, story));
		Origins.of(player).ifPresent(origin -> places.add(origin.siteId()));
		for (int id : places) {
			Site site = story.world().site(id);
			if (site == null) {
				continue;
			}
			known.add(new Ref(Ref.Kind.SITE, id));
			// Everyone there would say whose town it is.
			known.add(new Ref(Ref.Kind.GROUP, site.ownerId()));
			known.add(new Ref(Ref.Kind.GROUP, Goods.civilizationOf(history, site)));
		}
		Society.acquaintances(player).keySet().forEach(id -> known.add(new Ref(Ref.Kind.FIGURE, id)));
		Set<Integer> events = new HashSet<>(StoryData.of(player.level()).journal(player.getUUID()).knownEvents());
		// Everyone has heard what players did.
		story.world().events().stream().filter(e -> e.fields().has(Events.PLAYER)).forEach(e -> events.add(e.id()));
		return archive.reader(known, events, unwritten);
	}
}
