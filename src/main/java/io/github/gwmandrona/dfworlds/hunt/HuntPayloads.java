package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** What the client and server say to each other about the journal's page on beasts. */
public final class HuntPayloads {
	private static final int NAMED = 3;

	private HuntPayloads() {}

	/** The player opened the page, or chose a quarry on it. @param follow the id of a kind, "-" for none any more, or an empty text to only look */
	public record Ask(String follow) implements CustomPacketPayload {
		private static final int LONGEST = 128;
		public static final Type<Ask> TYPE = new Type<>(Hunt.id("ask_beasts"));
		public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = StreamCodec.of((buffer, ask) -> buffer.writeUtf(ask.follow, LONGEST), buffer -> new Ask(buffer.readUtf(LONGEST)));

		@Override
		public Type<Ask> type() { return TYPE; }
	}

	public record Show(List<Entry> beasts) implements CustomPacketPayload {
		public static final Type<Show> TYPE = new Type<>(Hunt.id("beasts"));
		public static final StreamCodec<FriendlyByteBuf, Show> CODEC = StreamCodec.of((buffer, show) -> Payloads.writeList(buffer, show.beasts, Show::write), buffer -> new Show(Payloads.readList(buffer, Show::read)));

		private static void write(FriendlyByteBuf buffer, Entry entry) {
			for (String text : List.of(entry.id(), entry.title(), entry.clan(), entry.body())) buffer.writeUtf(text);
			for (int number : new int[] {entry.known(), entry.all(), entry.kills()}) buffer.writeVarInt(number);
			Payloads.writeList(buffer, entry.lines(), (b, line) -> {
				b.writeUtf(line.title());
				b.writeUtf(line.text());
				b.writeBoolean(line.known());
			});
			Payloads.writeList(buffer, entry.notes(), FriendlyByteBuf::writeUtf);
			buffer.writeInt(entry.figure());
			buffer.writeBoolean(entry.tracked());
		}

		private static Entry read(FriendlyByteBuf buffer) {
			return new Entry(buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readUtf(), buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(), Payloads.readList(buffer, b -> new Pages.Line(b.readUtf(), b.readUtf(), b.readBoolean())),
				Payloads.readList(buffer, FriendlyByteBuf::readUtf), buffer.readInt(), buffer.readBoolean());
		}

		@Override
		public Type<Show> type() { return TYPE; }
	}

	static void init() {
		PayloadTypeRegistry.serverboundPlay().register(Ask.TYPE, Ask.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Show.TYPE, Show.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(Ask.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			if (ask.follow.equals("-")) HuntersBook.follow(player, "");
			// The id comes from the client, so nothing about it is certain.
			else if (!ask.follow.isEmpty() && HuntersBook.of(player).species(ask.follow) instanceof Species species && HuntersBook.of(player).knows(species, Fact.HABITS)) HuntersBook.follow(player, ask.follow);
			ServerPlayNetworking.send(player, new Show(entries(player)));
		});
	}

	/** By clan, and then by name. */
	public static List<Entry> entries(ServerPlayer player) {
		Bestiary book = HuntersBook.of(player);
		Weaknesses world = Quarries.world(player.level());
		StoryLevel story = StoryModule.storyOf(player.level()).or(() -> StoryModule.storyOf(player.level().getServer().overworld())).orElse(null);
		String quarry = HuntersBook.quarry(player);
		return book.all().stream().sorted(Comparator.comparing(Species::clan).thenComparing(Species::title)).map(species -> {
			HistoricalFigure figure = story == null ? null : Tracks.figure(story, species);
			return new Entry(species.id(), Names.sentences(species.title()), species.clan().title(), body(species), book.count(species), species.facts().size(), book.kills(species), Pages.of(book, world, species),
				story == null ? List.of() : notes(player, story, species, figure), figure == null ? -1 : figure.id(), species.id().equals(quarry));
		}).toList();
	}

	private static String body(Species species) {
		if (species.id().startsWith("were:")) return "";
		String[] sketch = species.sketch().split("\\|", -1);
		return sketch.length > 1 ? "form " + sketch[sketch.length - 1] : species.bodies().isEmpty() ? "" : species.bodies().getFirst();
	}

	/** Those of a kind that history knows by name, the worst first. */
	private static List<String> notes(ServerPlayer player, StoryLevel story, Species species, HistoricalFigure one) {
		List<HistoricalFigure> named = new ArrayList<>();
		if (one != null) named.add(one);
		for (String body : species.bodies()) {
			if (!body.startsWith("breed ")) continue;
			Breed breed = Breed.valueOf(body.substring(6));
			story.world().figures().stream().filter(f -> f.race() != null && f.deathYear() < 0 && !f.name().isBlank() && Breed.of(f.race()).orElse(null) == breed)
				.sorted(Comparator.comparingInt(f -> -story.history().killsBy(f.id()).size())).limit(NAMED).forEach(named::add);
		}
		return named.stream().map(f -> note(player, story, f, f == one)).filter(text -> !text.isEmpty()).toList();
	}

	private static String note(ServerPlayer player, StoryLevel story, HistoricalFigure figure, boolean alone) {
		int kills = story.history().killsBy(figure.id()).size();
		String deeds = kills == 0 ? "" : "killed " + kills + (kills == 1 ? " person or beast" : " people and beasts");
		String home = figure.deathYear() >= 0 ? "died in the year " + figure.deathYear() : story.history().homeOf(figure).map(site -> "lives in " + Names.title(site.name())
			+ story.place(site.id()).map(p -> ", " + Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("")).orElse("");
		String both = deeds + (deeds.isEmpty() || home.isEmpty() ? "" : ", and ") + home;
		return both.isEmpty() ? "" : alone ? Names.sentences(both) + "." : Names.title(figure.name()) + " " + both + ".";
	}
}
