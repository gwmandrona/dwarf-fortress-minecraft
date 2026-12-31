package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Towns that a player has seen before the buildings changed stay as they are, and all others are new. */
public class OldSaveGameTest {
	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	/** A region file with nothing in it but the note that this chunk is there. */
	private static void saveChunk(Path regions, int x, int z) throws IOException {
		Files.createDirectories(regions);
		ByteBuffer header = ByteBuffer.allocate(8192);
		header.putInt(4 * ((x & 31) + (z & 31) * 32), 2 << 8 | 1);
		Files.write(regions.resolve("r." + (x >> 5) + "." + (z >> 5) + ".mca"), header.array());
	}

	@GameTest
	public void townsOfOldSavesKeepTheirBuildings(GameTestHelper helper) throws IOException {
		Path folder = Files.createTempDirectory("dfworlds-old-save"), regions = folder.resolve("region"), file = folder.resolve("data/first.properties");
		DfWorld world = new ExportLibrary(folder.resolve("exports")).load(ExportLibrary.SAMPLE);
		check(FirstBuildings.at(folder.resolve("data/other.properties"), regions).sites(world).isEmpty(), "A new game has old towns");

		Site seen = world.sites().stream().filter(s -> s.type().equalsIgnoreCase("town")).findFirst().orElseThrow();
		WorldScale.Area area = WorldScale.of(world).areaOf(seen);
		// Only a corner of it was ever made.
		saveChunk(regions, (area.minX() + area.maxX()) / 2 - 70 >> 4, (area.minZ() + area.maxZ()) / 2 - 70 >> 4);
		Set<Integer> first = FirstBuildings.at(file, regions).sites(world);
		check(first.contains(seen.id()) && first.size() < 4, "Old towns: " + first);
		check(FirstBuildings.at(file, regions).villages(1_000_007) == -1, "Asked before the file was read");

		// Land that is made later changes nothing.
		Site later = world.sites().stream().filter(s -> !first.contains(s.id())).findFirst().orElseThrow();
		WorldScale.Area there = WorldScale.of(world).areaOf(later);
		saveChunk(regions, (there.minX() + there.maxX()) / 2 >> 4, (there.minZ() + there.maxZ()) / 2 >> 4);
		FirstBuildings again = FirstBuildings.at(file, regions);
		check(again.sites(world).equals(first), "They changed their minds: " + again.sites(world));
		check(again.villages(1_000_007) == 1_000_007 && again.villages(1_000_020) == 1_000_007, "Villages of an old save are not remembered");

		// A save from between the new buildings and the first trading halls: what was seen by then has no hall, whatever it looks like.
		Properties older = new Properties();
		try (var in = Files.newInputStream(file)) {
			older.load(in);
		}
		older.remove("without_trading_halls");
		try (var out = Files.newOutputStream(file)) {
			older.store(out, "");
		}
		Set<Integer> hallless = FirstBuildings.at(file, regions).withoutHalls(world);
		check(hallless.containsAll(first) && hallless.contains(later.id()) && hallless.size() < world.sites().size() / 2, "Without halls: " + hallless);
		check(FirstBuildings.at(file, regions).sites(world).equals(first), "Halls changed the old towns");
		Files.delete(regions.resolve(Files.list(regions).findFirst().orElseThrow().getFileName()));
		check(FirstBuildings.at(file, regions).withoutHalls(world).equals(hallless), "They changed their minds about halls");

		// The same for dungeons. Nobody finds a stair in a lair they have been to.
		Site lair = world.sites().stream().filter(s -> io.github.gwmandrona.dfworlds.dungeon.Dungeon.makeOf(s) != null && !hallless.contains(s.id())).findFirst().orElseThrow();
		WorldScale.Area den = WorldScale.of(world).areaOf(lair);
		saveChunk(regions, (den.minX() + den.maxX()) / 2 >> 4, (den.minZ() + den.maxZ()) / 2 >> 4);
		check(!FirstBuildings.at(file, regions).withoutDungeons(world).contains(lair.id()), "Land that is new has no dungeons");
		Properties shallow = new Properties();
		try (var in = Files.newInputStream(file)) {
			shallow.load(in);
		}
		shallow.remove("without_dungeons");
		try (var out = Files.newOutputStream(file)) {
			shallow.store(out, "");
		}
		check(FirstBuildings.at(file, regions).withoutDungeons(world).contains(lair.id()), "A lair that was seen before gets a dungeon");
		check(FirstBuildings.at(file, regions).withoutHalls(world).equals(hallless), "Dungeons changed the halls");

		// And for streets. A town that was seen while they were straight keeps them, and with them everything that players built around it.
		Properties straight = new Properties();
		try (var in = Files.newInputStream(file)) {
			straight.load(in);
		}
		straight.remove("with_straight_streets");
		try (var out = Files.newOutputStream(file)) {
			straight.store(out, "");
		}
		Set<Integer> kept = FirstBuildings.at(file, regions).withStraightStreets(world);
		check(kept.contains(lair.id()) && !kept.isEmpty() && FirstBuildings.at(file, regions).withoutDungeons(world).contains(lair.id()), "Straight streets: " + kept);
		check(FirstBuildings.at(file, regions).withStraightStreets(world).equals(kept), "They changed their minds about streets");

		DfTerrain terrain = new DfTerrain(world, 42);
		StoryLevel story = new StoryLevel(world, terrain, (x, z) -> terrain.column(x, z).surfaceY() - 1, terrain::cavernFloor, first);
		for (StoryLevel.PlacedSite place : story.places()) check((place.plan().look() == null) == first.contains(place.site().id()), "Wrong buildings in " + place.site());
		helper.succeed();
	}
}
