package io.github.gwmandrona.dfworlds.export;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Reads legends.xml and legends_plus.xml one record at a time.
 *
 * <p>This is not a general XML parser, because the files are not always valid XML: names can hold control characters,
 * and DFHack writes some text without escaping it. The files are also simple, with no attributes.
 */
final class LegendsXml {
	interface Handler {
		/** Called for each record, for example each {@code <site>} in {@code <sites>}. */
		void record(String section, Node node);

		/** Called for a value directly under the root, such as the world's name. */
		void rootValue(String name, String text);
	}

	/** The upper half of code page 437, which the game's own file uses. Not every Java runtime includes it. */
	private static final String CP437 =
		"ÇüéâäàåçêëèïîìÄÅÉæÆôöòûùÿÖÜ¢£¥₧ƒáíóúñÑªº¿⌐¬½¼¡«»░▒▓│┤╡╢╖╕╣║╗╝╜╛┐"
		+ "└┴┬├─┼╞╟╚╔╩╦╠═╬╧╨╤╥╙╘╒╓╫╪┘┌█▄▌▐▀αßΓπΣσµτΦΘΩδ∞φε∩≡±≥≤⌠⌡÷≈°∙·√ⁿ²■\u00a0";

	private final Reader in;
	private final char[] buffer = new char[1 << 16];
	private int length;
	private int position;
	private int next;

	private LegendsXml(Reader in) throws IOException {
		this.in = in;
		advance();
	}

	static void read(InputStream stream, Handler handler) throws IOException {
		BufferedInputStream bytes = new BufferedInputStream(stream, 1 << 16);
		bytes.mark(256);
		String start = new String(bytes.readNBytes(200), StandardCharsets.ISO_8859_1);
		bytes.reset();
		boolean cp437 = start.contains("CP437");
		Reader reader = cp437 ? new Cp437Reader(bytes) : new InputStreamReader(bytes, StandardCharsets.UTF_8);
		new LegendsXml(reader).parse(handler);
	}

	private void parse(Handler handler) throws IOException {
		Deque<Node> open = new ArrayDeque<>();
		StringBuilder text = new StringBuilder();
		boolean finished = false;
		while (next != -1) {
			if (next != '<') {
				readText(text);
				continue;
			}
			advance();
			if (next == '?' || next == '!') {
				while (next != -1 && next != '>') {
					advance();
				}
				advance();
				continue;
			}
			boolean closing = next == '/';
			if (closing) {
				advance();
			}
			StringBuilder tag = new StringBuilder();
			while (next == '_' || next == '-' || (next < 128 && Character.isLetterOrDigit(next))) {
				tag.append((char) next);
				advance();
			}
			boolean empty = !closing && next == '/';
			if (empty) {
				advance();
			}
			if (next != '>' || tag.isEmpty()) {
				// A stray "<" in unescaped text.
				text.append('<').append(closing ? "/" : "").append(tag).append(empty ? "/" : "");
				continue;
			}
			advance();

			String name = tag.toString().intern();
			if (closing) {
				if (open.stream().noneMatch(node -> node.name().equals(name))) {
					continue;
				}
				Node node;
				do {
					node = open.pop();
					if (node.children().isEmpty()) {
						node.setText(text.toString().strip());
					}
					text.setLength(0);
					finished = close(node, open, handler);
				} while (!node.name().equals(name));
			} else {
				text.setLength(0);
				Node node = new Node(name);
				if (empty) {
					close(node, open, handler);
				} else {
					open.push(node);
				}
			}
		}
		if (!finished) {
			throw new EOFException("the file is cut off, so the export may not have finished");
		}
	}

	/** Hands a finished element on. Returns true if it was the root. */
	private static boolean close(Node node, Deque<Node> open, Handler handler) {
		switch (open.size()) {
			case 0 -> {
				return true;
			}
			case 1 -> {
				if (!node.text().isEmpty()) {
					handler.rootValue(node.name(), node.text());
				}
			}
			case 2 -> handler.record(open.peek().name(), node);
			default -> open.peek().children().add(node);
		}
		return false;
	}

	private void readText(StringBuilder text) throws IOException {
		while (next != -1 && next != '<') {
			if (next == '&') {
				readEntity(text);
			} else {
				if (next >= ' ' || next == '\n' || next == '\t') {
					text.append((char) next);
				}
				advance();
			}
		}
	}

	private void readEntity(StringBuilder text) throws IOException {
		StringBuilder entity = new StringBuilder();
		advance();
		while (entity.length() < 8 && next != -1 && (next == '#' || next < 128 && Character.isLetterOrDigit(next))) {
			entity.append((char) next);
			advance();
		}
		String value = next != ';' ? null : switch (entity.toString()) {
			case "amp" -> "&";
			case "lt" -> "<";
			case "gt" -> ">";
			case "quot" -> "\"";
			case "apos" -> "'";
			default -> null;
		};
		if (value == null) {
			text.append('&').append(entity);
		} else {
			text.append(value);
			advance();
		}
	}

	private void advance() throws IOException {
		if (position == length) {
			length = in.read(buffer);
			position = 0;
			if (length <= 0) {
				length = 0;
				next = -1;
				return;
			}
		}
		next = buffer[position++];
	}

	private static final class Cp437Reader extends Reader {
		private final InputStream in;

		Cp437Reader(InputStream in) {
			this.in = in;
		}

		@Override
		public int read() throws IOException {
			int value = in.read();
			return value < 128 ? value : CP437.charAt(value - 128);
		}

		@Override
		public int read(char[] buffer, int offset, int length) throws IOException {
			int count = 0;
			int value;
			while (count < length && (value = read()) != -1) {
				buffer[offset + count++] = (char) value;
			}
			return count == 0 && length > 0 ? -1 : count;
		}

		@Override
		public void close() throws IOException {
			in.close();
		}
	}
}
