package io.github.gwmandrona.dfworlds.export;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

class LegendsXmlTest {
	private static List<Node> read(byte[] bytes) throws IOException {
		List<Node> nodes = new ArrayList<>();
		LegendsXml.read(new ByteArrayInputStream(bytes), new LegendsXml.Handler() {
			@Override
			public void record(String section, Node node) {
				nodes.add(node);
			}

			@Override
			public void rootValue(String name, String text) {
			}
		});
		return nodes;
	}

	private static String nameIn(String record) throws IOException {
		return read(("<df_world><sites><site>" + record + "</site></sites></df_world>").getBytes(StandardCharsets.UTF_8)).getFirst().get("name");
	}

	@Test
	void acceptsTextThatIsNotValidXml() throws IOException {
		assertEquals("salt & iron", nameIn("<name>salt & iron</name>"));
		assertEquals("salt & iron", nameIn("<name>salt &amp; iron</name>"));
		assertEquals("a < b", nameIn("<name>a < b</name>"));
		assertEquals("ab", nameIn("<name>a\u0001b</name>"));
	}

	@Test
	void readsEveryCharacterTheGameUses() throws IOException {
		StringBuilder all = new StringBuilder();
		Charset cp437 = Charset.forName("IBM437");
		for (int i = 128; i < 255; i++) {
			all.append(new String(new byte[] {(byte) i}, cp437));
		}
		String file = "<?xml version=\"1.0\" encoding='CP437'?>\n<df_world><sites><site><name>" + all + "</name></site></sites></df_world>";
		assertEquals(all.toString(), read(file.getBytes(cp437)).getFirst().get("name"));
	}
}
