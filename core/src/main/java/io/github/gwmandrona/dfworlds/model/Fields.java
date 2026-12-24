package io.github.gwmandrona.dfworlds.model;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/** The raw values of one exported record, in file order. A key can appear more than once. */
public final class Fields {
	public static final Fields EMPTY = new Fields(List.of(), List.of());

	private final String[] keys;
	private final String[] values;

	public Fields(List<String> keys, List<String> values) {
		if (keys.size() != values.size()) {
			throw new IllegalArgumentException("keys and values differ in length");
		}
		this.keys = keys.toArray(String[]::new);
		this.values = values.toArray(String[]::new);
	}

	/** The first value for the key, or null. */
	public String get(String key) {
		for (int i = 0; i < keys.length; i++) {
			if (keys[i].equals(key)) {
				return values[i];
			}
		}
		return null;
	}

	/** The first value found for any of the keys, for fields the two export files spell differently. */
	public String firstOf(String... names) {
		for (String name : names) {
			String value = get(name);
			if (value != null) {
				return value;
			}
		}
		return null;
	}

	/** The first value as a number, or -1, which is also how Dwarf Fortress writes "none". */
	public int getInt(String key) {
		return parseInt(get(key));
	}

	/** The first number found for any of the keys that is not -1, or -1. */
	public int firstIntOf(String... names) {
		for (String name : names) {
			for (String value : all(name)) {
				int number = parseInt(value);
				if (number != -1) {
					return number;
				}
			}
		}
		return -1;
	}

	public List<String> all(String key) {
		List<String> found = new ArrayList<>();
		for (int i = 0; i < keys.length; i++) {
			if (keys[i].equals(key)) {
				found.add(values[i]);
			}
		}
		return found;
	}

	/** The same with one more value. */
	public Fields with(String key, String value) {
		List<String> newKeys = new ArrayList<>(List.of(keys)), newValues = new ArrayList<>(List.of(values));
		newKeys.add(key);
		newValues.add(value);
		return new Fields(newKeys, newValues);
	}

	/** The same without any value for the key. */
	public Fields without(String key) {
		List<String> newKeys = new ArrayList<>(), newValues = new ArrayList<>();
		for (int i = 0; i < keys.length; i++) {
			if (keys[i].equals(key)) continue;
			newKeys.add(keys[i]);
			newValues.add(values[i]);
		}
		return new Fields(newKeys, newValues);
	}

	/** Every value for the key as a number, without the -1 values. */
	public List<Integer> allInts(String key) {
		return all(key).stream().map(Fields::parseInt).filter(n -> n != -1).toList();
	}

	/** True if the key is present, even as an empty tag such as {@code <deity/>}. */
	public boolean has(String key) {
		return get(key) != null;
	}

	public int size() {
		return keys.length;
	}

	public void forEach(BiConsumer<String, String> action) {
		for (int i = 0; i < keys.length; i++) {
			action.accept(keys[i], values[i]);
		}
	}

	public static int parseInt(String text) {
		if (text == null) {
			return -1;
		}
		try {
			return Integer.parseInt(text.trim());
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	@Override
	public String toString() {
		StringBuilder text = new StringBuilder("{");
		forEach((key, value) -> text.append(text.length() > 1 ? ", " : "").append(key).append('=').append(value));
		return text.append('}').toString();
	}
}
