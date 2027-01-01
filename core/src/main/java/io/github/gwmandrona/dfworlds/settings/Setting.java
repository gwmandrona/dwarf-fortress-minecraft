package io.github.gwmandrona.dfworlds.settings;

import java.util.List;
import java.util.stream.Stream;

/**
 * Everything on the journal's settings page, in its order. Each one belongs to the world, not to a player. The game rules
 * behind them are in {@code WorldSettings}.
 */
public enum Setting {
	RAIDS(Group.DANGERS, "Raids and armies", "Armies on the roads, attacks on the town you are in, and sieges of your own fortress.",
		dangers("None come, and no army is on the roads. History still has its wars, out of your sight.", "Half as often, and with a third fewer attackers.",
			"In a town at war, about once in four hours of play. Armies march when history says so.", "Twice as often, and with half again as many attackers.")),
	AMBUSHES(Group.DANGERS, "Ambushes", "Animals, bandits, patrols and the dead that stop you during fast travel.",
		dangers("Nothing stops you on the way.", "Half as often, and with fewer of them.", "How likely it is depends on the land. The map tells you before you leave.",
			"Twice as often, and with more of them.")),
	NIGHT_HUNTERS(Group.DANGERS, "Night hunters", "Bogeymen, who hunt lone travelers in evil lands after dark, and thieving kobolds elsewhere.",
		dangers("Neither comes for you at night.", "Half as often, and with fewer bogeymen.", "Alone in evil lands, on most nights. You hear them before they come.", "Twice as often, and with more bogeymen. Do not sleep outside.")),
	NIGHT_CREATURES(Group.DANGERS, "Night creatures", "Night trolls, who carry people off to their lairs, and experiments that got away from necromancers.",
		dangers("Nobody is taken any more, and nothing new gets away. Trolls that have a lair stay in it.", "Half as often, and with fewer experiments at once.",
			"A troll comes every few nights to a town that has one close by. Experiments roam near towers after dark.", "Twice as often, and with more experiments at once.")),
	VAMPIRES(Group.DANGERS, "Vampires", "Someone in town who kills at night, until you find out who it is.",
		dangers("None hunt near you. One who is hunting now stops.", "Half as often, with a death every third night.", "After an hour or two in towns, with a death every second night.",
			"Twice as often, with a death every night.")),
	WEREBEASTS(Group.DANGERS, "Werebeasts", "What the full moon brings, one night in eight.",
		dangers("Nobody transforms, not even you.", "Half of the full moons stay quiet.", "On most full moons in a town, and on some outside.", "On every full moon in a town, and on most outside.")),
	DEMONS(Group.DANGERS, "Demons", "What roams the underworld, and climbs out once someone has opened it.",
		dangers("None climb out. Some still wait below for those who go there.", "Half as often, and fewer at once below.", "They climb out on most nights near an open shaft.", "Twice as often, and more at once below.")),
	VILLAINS(Group.DANGERS, "Villains", "People who scheme for power, revenge or treasure, and pay others to do the dirty work.",
		dangers("Nobody schemes, and running plots stand still.", "Half as often, and fewer killers after you.", "A crime near you every two hours or so. Killers come if you follow the trail.",
			"Twice as often, and more killers after you.")),
	CAVERNS(Group.DANGERS, "Cavern beasts", "The beasts of the three cavern layers, and tribes that attack whoever comes near.",
		dangers("Minecraft's own monsters live there instead, and no tribe attacks first.", "About two thirds as many beasts, and the worst ones come half as often.",
			"About as many as in any Minecraft cave.", "Half again as many beasts, and the worst ones come twice as often.")),
	PROWLERS(Group.DANGERS, "Hunting beasts", "Great beasts that come for you on their hunting grounds, and predators that are hungry where the land is hunted out.",
		dangers("Beasts stay in their lairs, and predators only pick on the weak.", "Half as often.", "On a hunting ground, about once in ten minutes outside. You hear it coming.", "Twice as often.")),
	FORGOTTEN_BEASTS(Group.DANGERS, "Forgotten beasts", "Beasts and titans of which there is only one each, down in the caverns and up in empty lairs.",
		dangers("None come for you in the caverns, and no new ones appear above. Those with a lair stay.", "Half as often.",
			"One finds you after about ten minutes in a cavern. One settles above ground every two years or so.", "Twice as often.")),
	DUNGEONS(Group.DANGERS, "Dungeons", "What keeps watch in tombs, vaults, labyrinths and places older than history: the dead, traps, and a master in the last room.",
		dangers("Nobody keeps watch and no trap goes off. Beasts still live in their lairs.", "Those who keep watch are weaker, and traps hurt half as much.",
			"A stone beside the stair tells how dangerous it is. Those with company meet a stronger master.", "Those who keep watch are stronger, and traps hurt half again as much.")),
	CULTS(Group.DANGERS, "Cults", "People who feed a beast in secret, so that it spares their town. They meet outside at night.",
		dangers("Nobody feeds beasts. A cult that is there already does nothing.", "Half as often, and with half as many victims.", "Now and then in a town that fears a beast close by.", "Twice as often. Mind whom you trust.")),
	CURSED_LANDS(Group.DANGERS, "Cursed lands", "What falls from the sky over evil land, what creeps over it, and the dead who get up there. No two lands have the same curse.",
		dangers("Evil land is only grim. No foul rain, no clouds, and the dead stay down.", "Half as often, and fewer of the dead at once.",
			"About every 15 minutes in each evil land. There is a warning, and a roof helps.", "On most of your visits, and more of the dead at once.")),
	PIRATES(Group.DANGERS, "Pirates", "Black sails that chase your ship, and the traders you guard, on the open sea.",
		dangers("Nobody bothers you at sea.", "Half as often, with smaller crews.", "Now and then on a long trip, more often with freight on board.", "Twice as often, with larger crews.")),
	SKILLED_FOES(Group.DANGERS, "Skilled enemies", "Leaders, soldiers and outlaws who use special moves. You can see them coming.",
		dangers("Nobody but you and the masters uses moves.", "Every leader and one in ten others, with weaker blows.", "Every leader and one in five others.", "Every leader and two in five others, with harder blows.")),
	DOOM(Group.DANGERS, "Great threat", "Someone from this world's own past who grows stronger every season, until somebody stops them.",
		dangers("None begins, and one that is there stands still. You can still face it.", "It grows half as fast, and strikes half as often.", "It begins after a few hours, and reaches its full strength after about 40 more.",
			"It grows twice as fast, and strikes twice as often.")),
	INJURIES(Group.DANGERS, "Lasting injuries", "Hard hits can cut you or break a bone.",
		onOff(false, "It takes time or treatment to heal.", "Nobody is wounded. Turning it off heals everyone.")),
	FINAL_DEATH(Group.DANGERS, "Death is final", "What happens when your character dies.",
		onOff(false, "They are buried with everything they had, and you go on as someone new in the same world.", "You come back at your bed, as in any Minecraft world.")),
	ALCHEMY(Group.DANGERS, "Risky alchemy", "What can go wrong in an alembic, and what bandits throw at you.",
		onOff(true, "Bad mixtures and too much heat blow up, and some bandits carry flasks.", "A failed brew is only wasted, tasting is harmless, and bandits have no flasks.")),

	SEASON(Group.WORLD, "Season length", "How long you play until a season of history has passed. Seasons bring news, wars and births.",
		new Choices(3, List.of(new Choice("Endless", "History stands still. So do raids, vampires, moods and new quests."), season(240), season(120), season(60), season(30), season(15)))),
	WAR_DAMAGE(Group.WORLD, "Towns change", "Whether towns that you have already seen grow, empty out and show the marks of war.",
		onOff(true, "They add houses and walls, and fall into ruin. What you built or changed is never touched.", "Towns you have seen stay as they are, and nobody founds new villages.")),
	WILD_LANDS(Group.WORLD, "Wild lands change", "Whether beasts take land to hunt on, evil land spreads and heals, and hunting makes animals scarce.",
		onOff(true, "Land you know can look different when you return. It stays as it is around anything built.", "The land stays as it is now.")),
	CARAVANS(Group.WORLD, "Caravans", "Traders who bring goods from town to town by land and sea, and to your own fortress.",
		onOff(true, "You can trade with them, guard them or rob them.", "Nobody is on the road.")),
	SHORTAGES(Group.WORLD, "Shortages", "Bad harvests, blocked roads and lost mines leave towns short of food or metal.",
		onOff(true, "Prices change, hungry people move away, and rulers go to war for bread. You can help, or not.", "Every town always has enough. What is short now is there again.")),
	SEASONS(Group.WORLD, "Seasons", "Leaves turn in autumn, snow covers the land in winter and melts in spring, and farming follows.",
		onOff(true, "Open fields rest under the snow, crops with a roof still grow. Some winters are hard.", "The land and the fields look and grow the same all year. The snow is taken away again.")),
	FESTIVALS(Group.WORLD, "Festivals", "Each town has a holiday in every season, with food, dancing and contests.",
		onOff(true, "You can join in and win prizes.", "Nobody celebrates.")),
	FAITHS(Group.WORLD, "Living faiths", "Whether people change what they believe. Prophets preach in towns, rulers drive believers out, and some wars are holy.",
		onOff(true, "Faiths rise, spread, split and die out, and you can follow or found one.", "Everybody keeps the gods they have, and nobody preaches. Cults need this, too.")),
	NOBLES(Group.WORLD, "Nobles", "Barons and counts who move into your own fortress once it has grown.",
		onOff(true, "They bring more trade, and want things. People suffer when they do not get them.", "None move in. One who lives there asks for nothing.")),
	UNREST(Group.WORLD, "Unrest", "What people do when you rule them badly, as a lord or on a throne.",
		onOff(true, "They warn you, move away and in the end drive you out.", "They pay whatever you ask, and stay.")),
	STRANGE_MOODS(Group.WORLD, "Strange moods", "Someone in town must make an artifact, and loses their mind if nobody brings what they ask for.",
		onOff(true, "People near you can be struck.", "It only happens far away, in the news.")),
	OVERHEARD(Group.WORLD, "Overheard talk", "What people near you say to each other, in gray in the chat.",
		onOff(true, "You hear them within 10 blocks.", "They still talk, but you do not hear it.")),
	WAR_ANIMALS(Group.WORLD, "War animals", "Riders and war dogs among raiders and patrols.",
		onOff(true, "Goblins ride beak dogs, humans horses and elves unicorns. Dwarves bring dogs.", "Everyone comes on foot.")),
	TRAINING_FADES(Group.WORLD, "Animals forget", "Whether trained animals go wild again when nobody teaches them.",
		onOff(true, "Give each one a lesson every few days. Those that learned it young never forget.", "What they have learned, they know forever.")),
	FAST_TRAVEL(Group.WORLD, "Fast travel", "Traveling from the world map.",
		onOff(true, "Click a place on the map to go there.", "You make every journey yourself.")),
	TRAVEL_UNSEEN(Group.WORLD, "Travel anywhere", "Whether fast travel also takes you where you have never been.",
		onOff(false, "You can go to any place you have heard of.", "The first time, you have to find your own way.")),
	OPEN_LEGENDS(Group.WORLD, "Open legends", "How much of the world's history you can read in the legends.",
		onOff(true, "All of it, from the start. Only what somebody hides stays hidden.", "Only what you have seen, read or been told. It fills up as you explore."));

	public enum Group { DANGERS, WORLD }

	/** @param effect what this choice does, in a sentence or two */
	public record Choice(String label, String effect) {}

	private record Choices(int usual, List<Choice> all) {}

	/** For all dangers together, if they are not all set alike. */
	public static final int MIXED = -1;

	private final Group group;
	private final String title;
	private final String about;
	private final Choices choices;

	Setting(Group group, String title, String about, Choices choices) {
		this.group = group;
		this.title = title;
		this.about = about;
		this.choices = choices;
	}

	public Group group() { return group; }
	public String title() { return title; }
	public String about() { return about; }
	public List<Choice> choices() { return choices.all; }
	/** The choice in a new world, as an index into {@link #choices}. */
	public int usual() { return choices.usual; }

	/** True if this can be off, or have any {@link Strength}: choice 0 is off, and the others follow the order there. */
	public boolean hasStrength() { return choices.all.size() == Strength.values().length + 1; }

	/** Those that are turned up and down together. */
	public static List<Setting> withStrength() { return Stream.of(values()).filter(Setting::hasStrength).toList(); }

	/** The choice that all dangers have in common, or {@link #MIXED}. */
	public static int common(List<Integer> choices) {
		return choices.stream().distinct().count() == 1 ? choices.getFirst() : MIXED;
	}

	/** Minutes of play for each choice of {@link #SEASON}. */
	private static final List<Integer> SEASON_MINUTES = List.of(0, 240, 120, 60, 30, 15);

	public static int seasonMinutes(int choice) { return SEASON_MINUTES.get(choice); }

	/** The choice nearest to a length that was set with the command. */
	public static int seasonChoice(int minutes) {
		if (minutes == 0) return 0;
		int best = 1;
		for (int i = 2; i < SEASON_MINUTES.size(); i++) {
			if (Math.abs(SEASON_MINUTES.get(i) - minutes) < Math.abs(SEASON_MINUTES.get(best) - minutes)) best = i;
		}
		return best;
	}

	public static String duration(int minutes) {
		if (minutes == 0) return "Endless";
		return minutes % 60 != 0 ? minutes + " min" : minutes == 60 ? "1 hour" : minutes / 60 + " hours";
	}

	private static Choice season(int minutes) {
		return new Choice(duration(minutes), "A year takes " + duration(minutes * 4).replace("min", "minutes") + " of play.");
	}

	private static Choices dangers(String off, String low, String usual, String high) {
		return new Choices(2, List.of(new Choice("Off", off), new Choice("Low", low), new Choice("Usual", usual), new Choice("High", high)));
	}

	private static Choices onOff(boolean usual, String on, String off) {
		return new Choices(usual ? 1 : 0, List.of(new Choice("Off", off), new Choice("On", on)));
	}
}
