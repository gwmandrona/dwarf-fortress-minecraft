package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.Fields;

import java.util.ArrayList;
import java.util.List;

/** One element of a legends file: either text or child elements. */
final class Node {
	private final String name;
	private final List<Node> children = new ArrayList<>(4);
	private String text = "";

	Node(String name) {
		this.name = name;
	}

	String name() {
		return name;
	}

	String text() {
		return text;
	}

	void setText(String text) {
		// Most values are short and repeat many times across a world.
		this.text = text.length() <= 24 ? text.intern() : text;
	}

	List<Node> children() {
		return children;
	}

	List<Node> children(String childName) {
		return children.stream().filter(child -> child.name.equals(childName)).toList();
	}

	Node child(String childName) {
		for (Node child : children) {
			if (child.name.equals(childName)) {
				return child;
			}
		}
		return null;
	}

	boolean has(String childName) {
		return child(childName) != null;
	}

	/** The text of the first child with that name, or an empty string. */
	String get(String childName) {
		Node child = child(childName);
		return child == null ? "" : child.text;
	}

	int getInt(String childName) {
		return Fields.parseInt(get(childName));
	}

	List<String> texts(String childName) {
		return children(childName).stream().map(Node::text).toList();
	}

	List<Integer> ints(String childName) {
		return texts(childName).stream().map(Fields::parseInt).filter(n -> n != -1).toList();
	}

	/** Reads "3,4". Returns null if the child is missing or holds no position, which the game writes as "-1,-1". */
	Coord coord(String childName) {
		List<Coord> coords = coords(childName);
		return coords.isEmpty() || coords.getFirst().x() < 0 ? null : coords.getFirst();
	}

	/** Reads "3,4|3,5|". */
	List<Coord> coords(String childName) {
		List<Coord> coords = new ArrayList<>();
		for (String pair : get(childName).split("\\|")) {
			String[] parts = pair.split(",");
			if (parts.length >= 2) {
				coords.add(new Coord(Fields.parseInt(parts[0]), Fields.parseInt(parts[1])));
			}
		}
		return coords;
	}

	/** The children that hold plain text, leaving out those with children of their own. */
	Fields fields() {
		List<String> keys = new ArrayList<>();
		List<String> values = new ArrayList<>();
		for (Node child : children) {
			if (child.children.isEmpty()) {
				keys.add(child.name);
				values.add(child.text);
			}
		}
		return new Fields(keys, values);
	}

	/** Adds the other file's version of this record, leaving out values this one already has. */
	void merge(Node other) {
		if (other == null) {
			return;
		}
		int own = children.size();
		for (Node child : other.children) {
			boolean known = false;
			for (int i = 0; i < own && !known; i++) {
				Node mine = children.get(i);
				known = mine.name.equals(child.name) && child.children.isEmpty() && mine.text.equals(child.text);
			}
			if (!known) {
				children.add(child);
			}
		}
	}
}
