package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Names of the events that continue the exported history. Most are Dwarf Fortress's own, so everything that reads the
 * exported ones reads these too. Those that start with {@link #HIDDEN} only change the world and are never told.
 */
public final class Events {
	static final String HIDDEN = "dfworlds ";
	/** A season went by: towns grow. */
	static final String SEASON = HIDDEN + "season";
	/** Someone new enters history. */
	public static final String FIGURE = HIDDEN + "figure";
	/** A new artifact, always followed by the event that tells who made it. */
	static final String ARTIFACT = HIDDEN + "artifact";

	/** A player brought the bones of someone home to their family. */
	public static final String BROUGHT_HOME = "bones brought home";
	/** A player put an end to what kept watch in a tomb or another old place. */
	public static final String CLEARED = "dungeon cleared";
	public static final String DIED = "hf died";
	/** Two people marry. Dwarf Fortress uses the same type for every tie between two figures. */
	public static final String LINKED = "add hf hf link";
	public static final String MOVED = "change hf state";
	static final String APPOINTED = "add hf entity link";
	public static final String ATTACKED = "attacked site";
	/**
	 * An army set out from {@link #ORIGIN} for the town "site_id". Its own id is the id of the {@link Campaign}. Holds its "size"
	 * and general, and as "field_size" how many the defenders send to meet it.
	 */
	public static final String MARCHED = "army marched";
	/**
	 * The defenders met it on the way. "won" is true if the attackers won, and "size" is what is left of them. Holds what each
	 * side lost as "attackers_lost" and "defenders_lost", and players who fought as {@link #WITH_ATTACKERS} and {@link #WITH_DEFENDERS}.
	 */
	public static final String BATTLE = "field battle";
	/** An army never reached the town. Has {@link #WITH_DEFENDERS} if players scattered it. */
	public static final String TURNED_BACK = "army turned back";
	/** How an army fares on the way. Changes only the {@link Campaign}. */
	static final String REPORT = HIDDEN + "army report";
	/** On whatever ends or changes a campaign. */
	static final String CAMPAIGN = "campaign_id";
	/** Names of players, or an empty string. */
	public static final String WITH_ATTACKERS = "with_attackers", WITH_DEFENDERS = "with_defenders";
	public static final String PLUNDERED = "plundered site";
	public static final String SEIZED = "site taken over";
	/** A conqueror sets someone over a town. */
	static final String GOVERNOR = "new site leader";
	static final String DESTROYED = "destroyed site";
	public static final String BEAST_ATTACKED = "hf attacked site";
	static final String BEAST_DESTROYED = "hf destroyed site";
	static final String ABANDONED = "site died";
	public static final String RECLAIMED = "reclaim site";
	/**
	 * A new place. Holds its "name" and its middle as "x" and "z". If a {@link #PLAYER} did it, "y" is the height of the bell.
	 * If not, it is a village, with its site type as "kind" and the town its settlers came from as {@link #ORIGIN}.
	 */
	public static final String FOUNDED = "created site";
	/** A town in peace makes "room" for more people, and some "came" at once. */
	public static final String GREW = "site grew";
	/** People left for "refuge_site_id", as many as "gone". Holds what drove them away as {@link #CAUSE}, an event type, and the "culprit". */
	public static final String SHRANK = "site shrank";
	/**
	 * A town runs short of a {@link io.github.gwmandrona.dfworlds.market.Ware} for a {@link io.github.gwmandrona.dfworlds.market.Cause}.
	 * The other fields are those of a {@link io.github.gwmandrona.dfworlds.market.Shortage}.
	 */
	public static final String SHORTAGE = "shortage began";
	/**
	 * It has enough again. Holds "how": harvest, road, mine, traders, caravan, spoils, or goods if somebody brought them. Has {@link #PLAYER} if
	 * that was a player's doing.
	 */
	public static final String RELIEVED = "shortage ended";
	/** A town has more of a ware than it can use, for as many "seasons". */
	public static final String PLENTY = "plenty began";
	/** An "amount" of what a town lacks arrived there. */
	static final String SUPPLIED = HIDDEN + "supplied";
	/** Nothing is short or plentiful any more, because players do not want it to be. */
	static final String MARKETS_OFF = HIDDEN + "markets off";
	/** A town builds a wall. "attacked" is true if an attack made them do it. */
	public static final String WALLED = "site walled";
	/** Has {@link #MOOD} if a strange mood brought it about, and "helper" if a player brought what it took. */
	static final String CREATED = "artifact created";
	/** Holds the {@link StrangeMood.Kind}. */
	static final String MOOD = "mood";
	/** A strange mood came to nothing. Holds the {@link Madness} as "madness". */
	public static final String WENT_MAD = "went mad";
	/** A player saw through a vampire's false name, held by {@link #MASK}. */
	public static final String UNMASKED = "vampire unmasked";
	/** A vampire left before anyone did. */
	public static final String FLED = "vampire fled";
	/** On both: the townsperson who never was. "hfid" is the vampire. */
	static final String MASK = "mask_hfid";
	/** Someone was cursed. */
	static final String CURSED = "hf does interaction";
	/** An artifact leaves its town in the hands of a player. */
	static final String GIVEN = "artifact given";
	static final String CLAIMED = "artifact possessed";
	static final String RECOVERED = "artifact recovered";
	/** On {@link #RECOVERED}: the ruler who sent for the artifact. */
	static final String SENT_BY = "sent_by_hfid";
	/** An artifact goes back to a town. */
	static final String STORED = "artifact stored";
	/** A player dug down to the underworld near a site, or broke open what was sealed if it has {@link #AGAIN}. "hfid" is the demon below. */
	public static final String OPENED = "underworld opened";
	/** A player sealed it. */
	public static final String CLOSED = "underworld closed";
	static final String AGAIN = "again";
	/** Someone begins to scheme. Holds the {@link io.github.gwmandrona.dfworlds.plot.Plan} as "plan", its "target" and the "reason". */
	static final String PLOT = HIDDEN + "plot";
	/** Someone works for a villain from now on. */
	static final String AGENT = HIDDEN + "agent";
	static final String AGENT_LOST = HIDDEN + "agent lost";
	/** The villain has what they wanted, or no longer wants it. */
	static final String PLOT_OVER = HIDDEN + "plot over";
	/** Everyone knows of the plot now, which ends it. Has {@link #PLAYER} if a player found out. */
	public static final String EXPOSED = "villain exposed";
	public static final String ABDUCTED = "hf abducted";
	/** A night troll made its captive like itself, and they live together from now on. The last "new_race" is its name. */
	public static final String CHANGED = "changed creature type";
	/** On {@link #FIGURE}: what its kind is called, if its race does not tell. */
	static final String RACE_NAME = "race_name";
	/** Someone who was carried off comes home. */
	public static final String FREED = "hf freed";
	static final String STOLEN = "artifact stolen";
	static final String CONVICTED = "hf convicted";
	/** On {@link #SEIZED}: whoever opened the gates. */
	static final String TRAITOR = "traitor_hfid";
	/** Dwarf Fortress exports a war without saying when it was declared, so this one is ours. */
	public static final String WAR = "war declared";
	public static final String PEACE = "peace accepted";
	/**
	 * A caravan did not reach the town "site_id". Holds where it began as {@link #ORIGIN}, the {@link #CAUSE}, whoever did
	 * it as "attacker_civ_id", and their camp as {@link #CAMP}. With {@link #PLAYER}, a player robbed it.
	 */
	public static final String CARAVAN_LOST = "caravan lost";
	/** A {@link #PLAYER} took an artifact from the enemy who had it. Holds that one as "foe", in words. */
	public static final String WON = "artifact won";
	/** A player walked with a caravan until it was safe. "fought" is true if somebody attacked it on the way. */
	public static final String CARAVAN_GUARDED = "caravan guarded";
	/** A beast takes a {@link #TILE} for its hunting ground. "site_id" is its lair, and "first" is true if it had none. */
	public static final String LAND_CLAIMED = "land claimed";
	/** A {@link #TILE} turns evil. "hfid" is whoever feeds the evil from "site_id", and "first" is true if they had not before. */
	public static final String LAND_BLIGHTED = "land blighted";
	/**
	 * Tiles are no longer evil. The {@link #CAUSE} is "source" if whoever fed it is gone, "elves" if those of "site_id" did it, or
	 * "player" together with {@link #PLAYER}.
	 */
	public static final String LAND_HEALED = "land healed";
	/** A tile of the world map as "x:y". There can be several. */
	static final String TILE = "tile";
	public static final String ORIGIN = "origin_site_id";
	/** The kind of peril in small letters, or an empty string if nobody knows. */
	public static final String CAUSE = "cause";
	public static final String CAMP = "camp_site_id";
	/** Holds the name of the player who did it. */
	public static final String PLAYER = "player";

	/** A child is grown up. Holds the "job" they took up, and the parent they learned it from as {@link #TEACHER}, or -1. */
	public static final String GREW_UP = "came of age";
	/** On {@link #GREW_UP} and {@link #HANDED_ON}: whose trade it was before. */
	public static final String TEACHER = "teacher_hfid";
	/** A child took over a parent's work. "died" is true if the parent did, and false if they grew old and stepped back. */
	public static final String HANDED_ON = "trade passed on";
	/** A quarrel lives on in the next generation: "hfid" against "target_hfid", because of {@link #TEACHER}'s fate or feelings. "slain" is true if the target killed them. */
	public static final String FEUD = "grudge inherited";
	/** A child was born to somebody who holds the highest office of "civ_id". */
	public static final String HEIR_BORN = "heir born";
	/** On {@link #APPOINTED}: the relative whose office it was. */
	public static final String HEIR_OF = "heir_of_hfid";
	/** On {@link #APPOINTED}: the child for whom the office is only kept until they are grown up. */
	public static final String REGENT_FOR = "regent_for_hfid";
	/** On {@link #FIGURE}, besides "parent_hfid". */
	static final String OTHER_PARENT = "other_parent_hfid";

	/** An adventurer gave up that life for good. "hfid" is who they are in history from then on. */
	public static final String RETIRED = "hero retired";
	/** A town put up a statue of an adventurer, held by {@link Legend#HERO}. "feat" is the id of the event it is for. */
	public static final String STATUE = "statue raised";
	/** On {@link #FIGURE}, for past adventurers: ids of those who liked them, and of those who did not, with commas between them. */
	static final String FRIENDS = "friends", FOES = "foes";

	/** A player enters the service of a people, "civ_id". */
	public static final String SWORN = "service sworn";
	/** They leave it, and give back all their land. The {@link #CAUSE} is "renounced", "died" or "retired". */
	public static final String SERVICE_OVER = "service ended";
	/** A ruler, "hfid", gives a player the town "site_id" to hold. Holds their "title" and its "form", as in {@link Order}. */
	public static final String LAND_GRANTED = "land granted";
	/** The {@link #CAUSE} is "revolt" or "yielded". */
	public static final String LAND_LOST = "land lost";
	/** The ruler "hfid" wants a player to rule after them. */
	public static final String HEIR_NAMED = "heir named";
	/** The leader of a town wants a player on the throne. */
	static final String BACKED = HIDDEN + "backed";
	/** A player takes the throne of "civ_id" after "before_hfid". "how" is "support", "heir" or "slain". */
	public static final String CROWNED = "throne taken";
	/** The {@link #CAUSE} is "revolt", "abdicated", "died" or "retired". */
	public static final String DETHRONED = "throne lost";
	/** A player gets what their towns, "land", and their realm, "crown", have to pay. */
	public static final String TAXED = HIDDEN + "taxed";
	static final String TAXES_SET = HIDDEN + "taxes set";
	/** How people think of a lord. "site_id" is -1 for a whole realm. */
	static final String LOYALTY = HIDDEN + "loyalty";
	/** People begin to speak openly against a lord. "site_id" is -1 for a whole realm. */
	public static final String UNREST = "unrest grew";
	public static final String FEAST = "feast held";
	/** The people "source" want peace with those whom a player rules, "destination". */
	public static final String PEACE_OFFERED = "peace offered";
	public static final String PEACE_REFUSED = "peace refused";

	/** On whatever is about a faith: its {@link io.github.gwmandrona.dfworlds.faith.Creed}. */
	public static final String CREED = "creed";
	/** So many percent of a town, "by", take up a faith, or leave it if that is negative. Has {@link #PLAYER} if one of them talked them into it. */
	static final String BELIEF = HIDDEN + "belief";
	/**
	 * Someone hears a god, "god_hfid", and begins to preach a new faith. Holds its "name", its "tenet", the people it begins among, how many
	 * follow at once as "by", and what made them listen as {@link #CAUSE}.
	 */
	public static final String PROPHET = "prophet arose";
	/** A player founds a faith. Holds the same. */
	public static final String FAITH_FOUNDED = "faith founded";
	/** The temple of a town goes to another faith, because most people follow it now. "before" is the one that had it. Has {@link #PLAYER} if they brought it about. */
	public static final String TURNED = "town converted";
	/** The ruler of "civ_id" takes up a faith. */
	public static final String RULER_TURNED = "ruler converted";
	/** A prophet has seen enough roads, and settles in the town that is holy to their faith from now on. */
	public static final String SEATED = "holy town chosen";
	/** A prophet gives up, because nobody listens. */
	public static final String SILENT = "prophet fell silent";
	/** Nobody follows a faith any more. */
	public static final String FAITH_DIED = "faith died out";
	/** The ruler "hfid" of "civ_id" drives those who follow a faith out of a town. */
	public static final String PERSECUTED = "faith persecuted";
	/** On {@link #DIED}: how a prophet dies whom the ruler of "civ_id" fears, and how someone dies whom a cult gives to a beast. */
	public static final String MARTYRED = "martyred", SACRIFICED = "sacrificed";
	/** On {@link #WAR}, as the reason: it is about a faith. Its {@link Faiths.Reason} is the {@link #CAUSE}. */
	static final String FAITH = "FAITH";
	/** Some people of a town begin to feed a beast, "god_hfid", in secret. */
	static final String CULT = HIDDEN + "cult";
	/** Everyone knows of a cult now. "won" is true if so many belong to it that nobody can stop them. Has {@link #PLAYER} if they found it out. */
	public static final String CULT_FOUND = "cult exposed";
	public static final String FAITH_TAKEN = "faith taken", FAITH_LEFT = "faith left";
	/** A player had a ruler promise to leave the faithful of a town in peace, for as many "seasons". */
	public static final String SPARED = "faith spared";

	/** On whatever is about a guild: its {@link io.github.gwmandrona.dfworlds.guild.Guild}. Such events also hold its "name" and its "craft", so that nobody has to look them up. */
	public static final String GUILD = "guild";
	/** A guild opens a house in a town. */
	public static final String GUILD_HOUSE = "guild house opened";
	/** A guild gives up a house. "rival_name" is the guild that drove it out, or empty. */
	public static final String GUILD_LEFT = "guild house closed";
	/** The guild has no house left. */
	public static final String GUILD_OVER = "guild came to an end";
	/** Someone leads the guild now: "hfid", or {@link #PLAYER}. */
	public static final String GUILD_MASTER = "guild master chosen";
	/** Two guilds, the other as "rival" and "rival_name", begin to harm each other, or stop. "quarrel" is what stands between them. */
	public static final String GUILD_FEUD = "guild feud began", GUILD_PEACE = "guild feud ended";
	/** The guild did its rival harm. What it did is the "deed", see {@link Guildsmen#DEEDS}. */
	public static final String GUILD_BLOW = "guild struck";
	/** The guild sent food and coin to a town in need. */
	public static final String GUILD_ALMS = "guild gave alms";
	/** The guild pays its members better for one season. */
	static final String GUILD_WAGES = HIDDEN + "guild wages";
	/** A player spoke for a {@link io.github.gwmandrona.dfworlds.guild.Motion}: its "motion", "target" and how many voices they have, "by". */
	static final String GUILD_VOTE = HIDDEN + "guild vote";
	/** The council has decided, and all votes are counted. */
	static final String GUILD_COUNCIL = HIDDEN + "guild council";

	/** A {@link io.github.gwmandrona.dfworlds.doom.Doom} begins, and nobody knows yet. Holds who it is, and everything else about it. */
	static final String DOOM = HIDDEN + "doom";
	static final String DOOM_POWER = HIDDEN + "doom power";
	/** It reached another "stage". Like all of these it holds the "title" that people gave it, its "origin" and who it is as "hfid". */
	public static final String DOOM_STAGE = "doom grew";
	/** A foothold rises at "x" and "z". It goes by the id of this event, which is the "hold" in the next one. */
	public static final String DOOM_HOLD = "foothold raised", DOOM_RAZED = "foothold razed";
	/** The people "civ_id" swear to fight it. */
	public static final String DOOM_PACT = "doom pact sworn";
	/** A town is prepared for it. */
	public static final String DOOM_READY = "town made ready";
	/** Its host fell upon a town. "held" is true if the town was ready. Or a {@link #PLAYER} drove it away. */
	public static final String DOOM_RAID = "host attacked town", DOOM_REPELLED = "host driven off";
	/** The allies set out against it, and were beaten. */
	public static final String DOOM_MARCH = "allies marched", DOOM_BEATEN = "allies beaten";
	/** A town lost people in that. */
	static final String DOOM_LOST = HIDDEN + "doom lost";
	/** It got what it wanted. */
	public static final String DOOM_WON = "doom prevailed";
	/** It is over. "how" is a {@link io.github.gwmandrona.dfworlds.doom.Doom.Fate}. */
	public static final String DOOM_OVER = "doom ended";

	private Events() {
	}

	static Fields fields(Object... pairs) {
		List<String> keys = new ArrayList<>();
		List<String> values = new ArrayList<>();
		for (int i = 0; i < pairs.length; i += 2) {
			keys.add((String) pairs[i]);
			values.add(String.valueOf(pairs[i + 1]));
		}
		return new Fields(keys, values);
	}

	/** True for the beginning of a cult, which nobody hears about. */
	public static boolean isCult(HistoricalEvent event) { return event.type().equals(CULT); }

	public static boolean isHidden(HistoricalEvent event) {
		return event.type().startsWith(HIDDEN);
	}
}
