package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Fields;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A world in one file, which each saved game keeps. Every record is written with the names of its parts, so a game made before a part
 * was added can still be read: what is missing is empty, and what is no longer used is passed over.
 */
public final class WorldFile {
	private static final String MARK = "dfworlds world 1";
	private static final int NULL = 0, NUMBER = 1, TRUE = 2, FALSE = 3, NEW_TEXT = 4, TEXT = 5, LIST = 6, NEW_KIND = 7, RECORD = 8, FIELDS = 9;

	/** What was read of a record: the names of its parts, and what they hold. */
	private record Node(String[] names, Object[] parts) {
	}

	private WorldFile() {
	}

	/** @param name what the library knows the world by */
	public static void write(Path file, String name, DfWorld world) throws IOException {
		Path part = file.resolveSibling(file.getFileName() + ".part");
		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(part)), 1 << 16))) {
			out.writeUTF(MARK);
			out.writeUTF(name);
			Writer writer = new Writer(out);
			List<Method> parts = partsOf(world);
			out.writeInt(parts.size());
			for (Method each : parts) {
				out.writeUTF(each.getName());
				Object value = call(each, world);
				writer.write(value instanceof Collection<?> all ? List.copyOf(all) : value);
			}
		}
		// A game that is killed halfway must not leave half a world behind.
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** What the library knows the world in this file by. */
	public static String nameOf(Path file) throws IOException {
		try (DataInputStream in = open(file)) {
			return in.readUTF();
		}
	}

	public static DfWorld read(Path file) throws IOException {
		try (DataInputStream in = open(file)) {
			in.readUTF();
			Reader reader = new Reader(in);
			DfWorld.Builder world = new DfWorld.Builder();
			for (int left = in.readInt(); left > 0; left--) {
				String part = in.readUTF();
				Object value = reader.read();
				for (Field field : DfWorld.Builder.class.getFields()) if (field.getName().equals(part)) field.set(world, turn(value, field.getGenericType()));
			}
			return world.build();
		} catch (ReflectiveOperationException | ClassCastException | IllegalArgumentException | IndexOutOfBoundsException e) {
			throw new IOException("the file " + file + " is damaged", e);
		}
	}

	private static DataInputStream open(Path file) throws IOException {
		DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file)), 1 << 16));
		if (!in.readUTF().equals(MARK)) {
			in.close();
			throw new IOException("the file " + file + " comes from a newer version of the mod");
		}
		return in;
	}

	/** Everything that {@link DfWorld.Builder} takes, except for rock layers, which only exported worlds have. */
	private static List<Method> partsOf(DfWorld world) throws IOException {
		List<Method> parts = new ArrayList<>();
		for (Field field : DfWorld.Builder.class.getFields()) {
			if (field.getName().equals("geology")) continue;
			try {
				parts.add(world.getClass().getMethod(field.getName()));
			} catch (NoSuchMethodException e) {
				throw new IOException("a world has no " + field.getName(), e);
			}
		}
		return parts;
	}

	private static Object call(Method method, Object on) throws IOException {
		try {
			return method.invoke(on);
		} catch (ReflectiveOperationException e) {
			throw new IOException("could not read " + method.getName(), e);
		}
	}

	private static final class Writer {
		private final DataOutputStream out;
		private final Map<String, Integer> texts = new HashMap<>();
		private final Map<Class<?>, Integer> kinds = new HashMap<>();

		private Writer(DataOutputStream out) { this.out = out; }

		private void write(Object value) throws IOException {
			switch (value) {
				case null -> out.writeByte(NULL);
				case Integer number -> {
					out.writeByte(NUMBER);
					out.writeInt(number);
				}
				case Boolean yes -> out.writeByte(yes ? TRUE : FALSE);
				case String text -> text(text);
				case Enum<?> one -> text(one.name());
				case Set<?> set -> list(set.stream().map(String::valueOf).sorted().toList());
				case List<?> list -> list(list);
				case Fields fields -> {
					out.writeByte(FIELDS);
					out.writeInt(fields.size());
					List<String> pairs = new ArrayList<>();
					fields.forEach((key, content) -> pairs.addAll(List.of(key, content)));
					for (String each : pairs) text(each);
				}
				case Record made -> record(made);
				default -> throw new IOException("cannot write a " + value.getClass());
			}
		}

		private void list(List<?> list) throws IOException {
			out.writeByte(LIST);
			out.writeInt(list.size());
			for (Object each : list) write(each);
		}

		private void text(String text) throws IOException {
			Integer known = texts.putIfAbsent(text, texts.size());
			out.writeByte(known == null ? NEW_TEXT : TEXT);
			if (known != null) {
				out.writeInt(known);
				return;
			}
			byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
			out.writeInt(bytes.length);
			out.write(bytes);
		}

		private void record(Record made) throws IOException {
			RecordComponent[] parts = made.getClass().getRecordComponents();
			Integer known = kinds.putIfAbsent(made.getClass(), kinds.size());
			if (known == null) {
				out.writeByte(NEW_KIND);
				out.writeInt(parts.length);
				for (RecordComponent part : parts) out.writeUTF(part.getName());
			} else {
				out.writeByte(RECORD);
				out.writeInt(known);
			}
			for (RecordComponent part : parts) write(call(part.getAccessor(), made));
		}
	}

	private static final class Reader {
		private final DataInputStream in;
		private final List<String> texts = new ArrayList<>();
		private final List<String[]> kinds = new ArrayList<>();

		private Reader(DataInputStream in) { this.in = in; }

		private Object read() throws IOException {
			int mark = in.readUnsignedByte();
			return switch (mark) {
				case NULL -> null;
				case NUMBER -> in.readInt();
				case TRUE -> true;
				case FALSE -> false;
				case NEW_TEXT -> {
					String text = new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8);
					texts.add(text);
					yield text;
				}
				case TEXT -> texts.get(in.readInt());
				case LIST -> {
					int size = in.readInt();
					List<Object> list = new ArrayList<>();
					for (int i = 0; i < size; i++) list.add(read());
					yield list;
				}
				case FIELDS -> {
					int size = in.readInt();
					List<String> keys = new ArrayList<>(), values = new ArrayList<>();
					for (int i = 0; i < size; i++) {
						keys.add((String) read());
						values.add((String) read());
					}
					yield size == 0 ? Fields.EMPTY : new Fields(keys, values);
				}
				case NEW_KIND -> {
					String[] names = new String[in.readInt()];
					for (int i = 0; i < names.length; i++) names[i] = in.readUTF();
					kinds.add(names);
					yield node(names);
				}
				case RECORD -> node(kinds.get(in.readInt()));
				default -> throw new IOException("the world is damaged: " + mark);
			};
		}

		private Node node(String[] names) throws IOException {
			Object[] parts = new Object[names.length];
			for (int i = 0; i < parts.length; i++) parts[i] = read();
			return new Node(names, parts);
		}
	}

	/** Makes what was read into what the world needs now. */
	private static Object turn(Object value, Type to) throws ReflectiveOperationException {
		if (to instanceof ParameterizedType many) {
			List<Object> all = new ArrayList<>();
			for (Object each : value == null ? List.of() : (List<?>) value) all.add(turn(each, many.getActualTypeArguments()[0]));
			return many.getRawType() == Set.class ? Set.copyOf(all) : List.copyOf(all);
		}
		Class<?> kind = (Class<?>) to;
		if (value instanceof Node node) {
			RecordComponent[] parts = kind.getRecordComponents();
			Object[] made = new Object[parts.length];
			Class<?>[] types = new Class<?>[parts.length];
			for (int i = 0; i < parts.length; i++) {
				types[i] = parts[i].getType();
				int at = Arrays.asList(node.names).indexOf(parts[i].getName());
				made[i] = at < 0 ? nothing(parts[i].getGenericType()) : turn(node.parts[at], parts[i].getGenericType());
			}
			return kind.getDeclaredConstructor(types).newInstance(made);
		}
		if (kind.isEnum() && value != null) {
			for (Object each : kind.getEnumConstants()) if (((Enum<?>) each).name().equals(value)) return each;
			throw new IllegalArgumentException("no such " + kind.getSimpleName() + ": " + value);
		}
		return value;
	}

	/** Stands in for a part that did not exist yet when the world was written. */
	private static Object nothing(Type type) throws ReflectiveOperationException {
		if (type instanceof ParameterizedType) return turn(null, type);
		return type == int.class ? (Object) (-1) : type == boolean.class ? (Object) false : type == String.class ? "" : type == Fields.class ? Fields.EMPTY : null;
	}
}
