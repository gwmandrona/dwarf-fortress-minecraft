package io.github.gwmandrona.dfworlds.doom;

import java.util.List;

/** Where a {@link Doom} comes from. Every world has other dead kings and hungry beasts, so every world is threatened by something else. */
public enum Origin {
	/** One of the great beasts, grown beyond all measure. */
	BEAST("a beast that no lair can hold any more", "the pack", "Cradle Bell", "a bell with the sound that it slept by before the world was old",
		List.of("Hunger", "Maw", "Shadow", "Tread"), List.of("Animals flee from something that nobody has seen.", "Cattle were found dead, with not a bite missing.", "The ground shook last night, and it was no quake.")),
	/** A demon who wants more than the hole it came from. */
	DEMON("a demon that means to open the world like a door", "its fiends", "Tablet of the True Name", "a tablet with the name that binds a demon to its word",
		List.of("Fire", "Pact", "Laughter", "Door"), List.of("Candles burn black in the temples.", "Children speak in their sleep, all with the same voice.", "There is a smell of brimstone where nothing burns.")),
	/** Someone who learned the secrets of life and death, and has had time to think. */
	SORCERER("a master of the dead who wants no one else to be alive", "the risen", "Locket of the Living", "a locket with a lock of hair, from the last one they ever loved",
		List.of("Silence", "Harvest", "Winter", "Whisper"), List.of("Graves were found open, from the inside.", "The dead are restless, and they all look the same way.", "No dog has barked in days.")),
	/** Someone who fell long ago, and whose people nobody saved. */
	KING("a dead ruler who comes back for what was taken", "the fallen host", "Crown Returned", "a crown made anew, and an oath that the fallen are not forgotten",
		List.of("Return", "Reckoning", "Banner", "Oath"), List.of("Horns were heard at night, from ruins where nobody lives.", "Old banners hang where there were none yesterday.", "Travelers met soldiers in armor that nobody has worn for a hundred years.")),
	/** A god whom people have stopped to pray to. */
	GOD("a god who will be worshipped, or feared", "the devout", "First Offering", "an offering such as people gave when they still knew that god's name",
		List.of("Wrath", "Eclipse", "Tears", "Judgment"), List.of("Statues weep, in every temple but one.", "The stars stood in the wrong places last night.", "Strangers in hoods ask people what they pray to."));

	private static final List<String> LOOKS = List.of("Ashen", "Long", "Hollow", "Last", "Pale", "Black", "Endless", "Forgotten", "Red", "Sunken");

	private final String about, host, token, tokenAbout;
	private final List<String> names, omens;

	Origin(String about, String host, String token, String tokenAbout, List<String> names, List<String> omens) {
		this.about = about;
		this.host = host;
		this.token = token;
		this.tokenAbout = tokenAbout;
		this.names = names;
		this.omens = omens;
	}

	/** Such as "a demon that means to open the world like a door". */
	public String about() { return about; }
	/** What people call those who fight for it. */
	public String host() { return host; }
	/** What can lay it to rest without a fight, and in a few words what that is. */
	public String token() { return token; }
	public String tokenAbout() { return tokenAbout; }
	/** What people notice before anyone knows what it means. */
	public List<String> omens() { return omens; }

	/** What people call it before they know who it is. Such as "the Ashen Hunger". */
	public String title(int luck) {
		return "the " + LOOKS.get(Math.floorMod(luck, LOOKS.size())) + " " + names.get(Math.floorMod(luck / LOOKS.size(), names.size()));
	}

	/** True for someone who can die. The dead and the gods can only be driven out of the world. */
	public boolean isMortal() { return this == BEAST || this == DEMON || this == SORCERER; }
}
