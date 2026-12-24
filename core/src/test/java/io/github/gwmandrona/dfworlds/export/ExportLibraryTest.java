package io.github.gwmandrona.dfworlds.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.RockLayers;
import io.github.gwmandrona.dfworlds.plot.Intrigue;
import io.github.gwmandrona.dfworlds.plot.Plan;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class ExportLibraryTest {
	private static final String SAMPLE = "sample-00125-01-01";

	@TempDir
	Path folder;

	private void copySample(Path to, String prefix, String... endings) throws IOException {
		Files.createDirectories(to);
		for (String ending : endings) {
			try (InputStream in = getClass().getResourceAsStream("/dfworlds/sample/" + SAMPLE + ending)) {
				Files.copy(in, to.resolve(prefix + ending));
			}
		}
	}

	@Test
	void usesTheSampleWhenThereIsNoExport() {
		ExportLibrary library = new ExportLibrary(folder.resolve("missing"));
		assertEquals(List.of("sample"), library.names());
		assertTrue(library.load(library.defaultName()).width() > 0);
	}

	@Test
	void findsLooseFilesAndFolders() throws IOException {
		copySample(folder, "region1-00200-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
		copySample(folder.resolve("My World"), "region2-00090-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
		ExportLibrary library = new ExportLibrary(folder);
		assertEquals(3, library.names().size());
		assertEquals("sample", library.names().getLast());
		assertEquals(200, library.load("region1-00200-01-01").currentYear());
		DfWorld named = library.load("My World");
		assertEquals(90, named.currentYear());
		assertSame(named, library.load("My World"));
	}

	@Test
	void saysWhichFileIsMissing() throws IOException {
		copySample(folder, "region1-00200-01-01", "-legends.xml", "-legends_plus.xml");
		ExportLibrary library = new ExportLibrary(folder);
		UncheckedIOException error = assertThrows(UncheckedIOException.class, () -> library.load(library.defaultName()));
		assertTrue(error.getMessage().contains("region1-00200-01-01-world_map.csv"), error.getMessage());
	}

	@Test
	void saysWhenAFileIsCutOff() throws IOException {
		copySample(folder, "region1-00200-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
		Path legends = folder.resolve("region1-00200-01-01-legends.xml");
		byte[] bytes = Files.readAllBytes(legends);
		Files.write(legends, java.util.Arrays.copyOf(bytes, bytes.length / 2));
		ExportLibrary library = new ExportLibrary(folder);
		UncheckedIOException error = assertThrows(UncheckedIOException.class, () -> library.load(library.defaultName()));
		assertTrue(error.getMessage().contains("legends.xml: the file is cut off"), error.getMessage());
	}

	@Test
	void readsThePlotsThatTheGameRecorded() throws IOException {
		copySample(folder, "region1-00200-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
		Path legends = folder.resolve("region1-00200-01-01-legends.xml");
		byte[] bytes = Files.readAllBytes(legends);
		String text = new String(bytes, java.nio.charset.StandardCharsets.ISO_8859_1);
		int first = text.indexOf("<historical_figure>"), end = text.indexOf("</historical_figure>", first);
		String record = text.substring(first, end);
		int id = Integer.parseInt(record.substring(record.indexOf("<id>") + 4, record.indexOf("</id>")));
		String plots = """
			<intrigue_actor><local_id>3</local_id><hfid>77</hfid><role>assassination target</role></intrigue_actor>
			<intrigue_plot><local_id>0</local_id><type>assassinate_actor</type><actor_id>3</actor_id></intrigue_plot>
			<intrigue_plot><local_id>1</local_id><type>acquire_artifact</type><artifact_id>5</artifact_id><on_hold/></intrigue_plot>
			""";
		Files.write(legends, (text.substring(0, end) + plots + text.substring(end)).getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
		List<Intrigue> read = new ExportLibrary(folder).load("region1-00200-01-01").figure(id).fields().all(Intrigue.FIELD).stream().map(Intrigue::parse).toList();
		assertEquals(List.of(new Intrigue("assassinate_actor", 77, -1, -1, false), new Intrigue("acquire_artifact", -1, 5, -1, true)), read);
		assertEquals(List.of(Plan.REVENGE, Plan.TREASURE), read.stream().map(Intrigue::plan).toList());
	}

	private Path addGeology(String prefix) throws IOException {
		Path file = folder.resolve(prefix + "-geology.csv");
		try (InputStream in = getClass().getResourceAsStream("/geology/" + SAMPLE + "-geology.csv")) {
			Files.copy(in, file);
		}
		return file;
	}

	@Test
	void readsRockLayersWhenTheyAreThere() throws IOException {
		copySample(folder, "region1-00200-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
		ExportLibrary without = new ExportLibrary(folder);
		assertFalse(without.hasGeology(without.defaultName()));
		assertTrue(without.load(without.defaultName()).geology().isEmpty());

		addGeology("region1-00200-01-01");
		ExportLibrary with = new ExportLibrary(folder);
		assertTrue(with.hasGeology(with.defaultName()));
		RockLayers rock = with.load(with.defaultName()).geology().orElseThrow();
		RockLayers.Layer limestone = rock.profiles().getFirst().get(1);
		assertEquals("LIMESTONE", limestone.stone());
		assertEquals(20, limestone.thickness());
		assertEquals(new RockLayers.Vein("LAPIS LAZULI", "CLUSTER_SMALL", -1, 50), limestone.veins().get(2));
		assertTrue(rock.profiles().getFirst().getFirst().isSoil());
		assertEquals(33 * 33, rock.profileOfTile().size());
	}

	@Test
	void rockLayersAloneAreNoExport() throws IOException {
		addGeology("region1-00200-01-01");
		assertEquals(List.of("sample"), new ExportLibrary(folder).names());
	}

	@Test
	void saysWhenTheRockLayersAreCutOff() throws IOException {
		copySample(folder, "region1-00200-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
		Path file = addGeology("region1-00200-01-01");
		List<String> lines = Files.readAllLines(file);
		Files.write(file, lines.subList(0, lines.size() - 1));
		ExportLibrary library = new ExportLibrary(folder);
		UncheckedIOException error = assertThrows(UncheckedIOException.class, () -> library.load(library.defaultName()));
		assertTrue(error.getMessage().contains("geology.csv: the file is cut off"), error.getMessage());
	}
}
