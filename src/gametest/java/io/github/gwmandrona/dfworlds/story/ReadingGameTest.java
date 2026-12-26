package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.archive.Archive;
import io.github.gwmandrona.dfworlds.archive.Leaf;
import io.github.gwmandrona.dfworlds.archive.Listing;
import io.github.gwmandrona.dfworlds.archive.Reader;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.test.CreatureGameTest;
import io.github.gwmandrona.dfworlds.ui.ReadingPayloads;
import io.github.gwmandrona.dfworlds.ui.ReadingRoom;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Reads the legends of the sample world as someone who may see everything, and as someone who has to find it out. */
public class ReadingGameTest {
	/** Goldenwood. */
	private static final int TOWN = 6;

	@GameTest
	public void legendsSurviveSending(GameTestHelper helper) {
		FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
		Ref ref = new Ref(Ref.Kind.FIGURE, 12);
		ReadingPayloads.Search search = new ReadingPayloads.Search(Shelf.WARS, "amûk", 60);
		ReadingPayloads.Search.CODEC.encode(buffer, search);
		helper.assertValueEqual(search, ReadingPayloads.Search.CODEC.decode(buffer), "search");
		ReadingPayloads.Look look = new ReadingPayloads.Look(ref, 40, true);
		ReadingPayloads.Look.CODEC.encode(buffer, look);
		helper.assertValueEqual(look, ReadingPayloads.Look.CODEC.decode(buffer), "look");
		ReadingPayloads.Found found = new ReadingPayloads.Found(new Listing(Shelf.PEOPLE, "a", 60, 61, List.of(new Listing.Entry(ref, "Amûk", "dwarf, queen"))));
		ReadingPayloads.Found.CODEC.encode(buffer, found);
		helper.assertValueEqual(found, ReadingPayloads.Found.CODEC.decode(buffer), "list");
		ReadingPayloads.Show show = new ReadingPayloads.Show(new Leaf(ref, "Amûk", "Dwarf.", List.of(new Leaf.Fact("Home", new Ref(Ref.Kind.SITE, 3).mark("Home"))),
			true, 90, 50, 40, List.of(new Leaf.Moment(-5, "She slept."))), true);
		ReadingPayloads.Show.CODEC.encode(buffer, show);
		helper.assertValueEqual(show, ReadingPayloads.Show.CODEC.decode(buffer), "page");
		helper.assertValueEqual(0, buffer.readableBytes(), "bytes left over");
		helper.succeed();
	}

	@GameTest(environment = "dfworlds-test:legends", maxTicks = 400)
	public void closedLegendsHoldOnlyWhatThePlayerCameAcross(GameTestHelper helper) {
		CreatureGameTest.prepare(helper);
		ServerLevel level = LivingGameTest.export(helper);
		LivingGameTest.startOverWithoutDeeds(level);
		ServerPlayer player = CreatureGameTest.survivor(helper, 1, 1);
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		StoryLevel.PlacedSite place = story.place(TOWN).orElseThrow();
		player.getAbilities().invulnerable = true;
		player.teleportTo(level, place.centerX(), 300, place.centerZ(), Set.of(), 0, 0, false);
		boolean before = level.getGameRules().get(WorldSettings.OPEN_LEGENDS);
		try {
			StoryData.of(level).journal(player.getUUID()).visitedSites().clear();
			Archive archive = ReadingRoom.archiveOf(level, story.history()).join();
			helper.assertTrue(ReadingRoom.archiveOf(level, story.history()).join() == archive, "The legends were sorted twice");
			level.getGameRules().set(WorldSettings.OPEN_LEGENDS, true, level.getServer());
			int all = archive.list(Shelf.PLACES, "", 0, ReadingRoom.readerFor(player, story, archive)).total();
			helper.assertTrue(all > 10, "Only " + all + " places");

			level.getGameRules().set(WorldSettings.OPEN_LEGENDS, false, level.getServer());
			helper.assertValueEqual(0, archive.list(Shelf.PLACES, "", 0, ReadingRoom.readerFor(player, story, archive)).total(), "places a stranger knows");
			StoryData.Journal journal = StoryData.of(level).journal(player.getUUID());
			journal.visitedSites().add(TOWN);
			HistoricalEvent heard = new Teller(story.history()).memories(place.site(), 1).getFirst();
			journal.knownEvents().add(heard.id());
			HistoricalFigure met = story.residents().of(TOWN).getFirst();
			Society.befriend(player, met.id(), 1, "We talked.");
			Reader reader = ReadingRoom.readerFor(player, story, archive);
			int places = archive.list(Shelf.PLACES, "", 0, reader).total();
			helper.assertTrue(places >= 1 && places < all, places + " places");
			helper.assertValueEqual(1, archive.read(new Ref(Ref.Kind.SITE, TOWN), 0, true, reader).total(), "events heard of");
			helper.assertFalse(archive.read(new Ref(Ref.Kind.FIGURE, met.id()), 0, true, reader).name().isEmpty(), "Someone the player met is unknown");
			helper.assertTrue(archive.list(Shelf.GROUPS, "", 0, reader).total() >= 1, "Nobody knows who holds the town");
		} finally {
			level.getGameRules().set(WorldSettings.OPEN_LEGENDS, before, level.getServer());
			LivingGameTest.startOverWithoutDeeds(level);
			player.discard();
			level.getServer().getPlayerList().remove(player);
		}
		helper.succeed();
	}
}
