package io.github.gwmandrona.dfworlds.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.model.DfWorld;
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
}
