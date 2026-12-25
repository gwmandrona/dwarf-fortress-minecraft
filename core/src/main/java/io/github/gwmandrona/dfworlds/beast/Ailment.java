package io.github.gwmandrona.dfworlds.beast;

/** What a beast's poison does. Each beast has one of its own. */
public enum Ailment {
	FEVER("a fever that saps your strength", 0xC8A03C),
	NUMBNESS("numb and heavy limbs", 0x5A78B4),
	ROT("flesh that rots", 0x5A3C32),
	DIZZINESS("a spinning head", 0xA05AB4),
	BLINDNESS("eyes that go dark", 0x28283C),
	BLISTERS("blisters that burn", 0x78B43C);

	private final String words;
	private final int color;

	Ailment(String words, int color) {
		this.words = words;
		this.color = color;
	}

	/** Such as "flesh that rots", for "those who got away had ...". */
	public String words() { return words; }
	/** What the poison looks like in the air, as RGB. */
	public int color() { return color; }
}
