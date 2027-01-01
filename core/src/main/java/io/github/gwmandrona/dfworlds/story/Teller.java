package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.faith.Creed;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Faiths;
import io.github.gwmandrona.dfworlds.living.Madness;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.plot.Crime;
import io.github.gwmandrona.dfworlds.plot.Plan;
import io.github.gwmandrona.dfworlds.society.Kin;
import io.github.gwmandrona.dfworlds.underworld.Demons;
import java.util.*;

/** Puts exported events into sentences a player would want to read. */
public final class Teller {
	private static final Map<String, String> CAUSES = Map.ofEntries(
			Map.entry("old age", "died of old age"), Map.entry("struck", "was struck down"),
			Map.entry("struck down", "was struck down"), Map.entry("shot", "was shot"),
			Map.entry("dragonfire", "burned in dragonfire"), Map.entry("burned in dragon fire", "burned in dragonfire"), Map.entry("burned", "burned to death"),
			Map.entry("drown", "drowned"), Map.entry("drowned", "drowned"), Map.entry("thirst", "died of thirst"),
			Map.entry("hunger", "starved"), Map.entry("bled", "bled to death"), Map.entry("murdered", "was murdered"),
			Map.entry("executed", "was put to death"), Map.entry("drained", "was found drained of blood"), Map.entry("drained of blood", "was drained of blood"),
			Map.entry("melancholy", "died of melancholy"), Map.entry("raving", "died raving"), Map.entry("berserk", "was struck down in a rage"),
			Map.entry("suffocated", "suffocated"), Map.entry("fell", "fell to their death"), Map.entry("slain", "was slain"), Map.entry("infection", "died of an infection"),
			Map.entry("exec hacked to pieces", "was hacked to pieces"), Map.entry("exec drowned", "was drowned as a punishment"),
			Map.entry("exec burned alive", "was burned alive"), Map.entry("exec crucified", "was crucified"),
			Map.entry("exec buried alive", "was buried alive"), Map.entry("exec beheaded", "was beheaded"),
			Map.entry("exec fed to beasts", "was fed to beasts"), Map.entry("exec generic", "was put to death"),
			Map.entry("martyred", "was put to death for what they preached"), Map.entry("sacrificed", "was taken in the night, and found dead on a cold stone outside the town"),
			Map.entry("suicide leaping", "leapt to their death"), Map.entry("suicide drowned", "drowned themself"));

	/** Kinds of goods that go by what they are made of. */
	private static final Set<String> EDIBLE = Set.of("drink", "plant", "plant growth", "meat", "seeds", "cheese", "powder misc", "liquid misc");

	private final History history;

	public Teller(History history) { this.history = history; }

	/** Empty for events that are too dull or too poorly recorded to tell. */
	public Optional<String> tell(HistoricalEvent e) {
		String site = history.siteName(History.id(e, History.SITE));
		String player = History.text(e, "player");
		String sentence = !player.isEmpty() ? byPlayer(e, player, site) : switch (e.type()) {
			case "hf died" -> death(e);
			case "created site" -> entity(e, "civ_id", "site_civ_id") + " founded " + site
				+ history.site(e.fields().getInt("origin_site_id")).map(s -> ", because " + history.siteName(s.id()) + " had become too crowded").orElse("");
			case "site grew" -> site + " grew, and new houses were built for those who came";
			case "site shrank" -> History.text(e, "gone") + " people left " + site + " for " + history.siteName(e.fields().getInt("refuge_site_id")) + fear(e);
			case "shortage began" -> shortage(e, site);
			case "shortage ended" -> relief(e, site);
			case "plenty began" -> ware(e) == Ware.FOOD ? site + " brought in more food than its barns could hold" : "the miners of " + site + " struck a rich vein";
			case "site walled" -> "the people of " + site + " raised a wall around their homes" + (History.text(e, "attacked").equals("true") ? ", so that no attack would find them open again" : "");
			case "reclaim site" -> entity(e, "civ_id", "site_civ_id") + " reclaimed the ruins of " + site;
			case "destroyed site" -> entity(e, "attacker_civ_id") + " destroyed " + site;
			case "hf destroyed site" -> attacker(e) + " laid waste to " + site;
			case "hf attacked site" -> attacker(e) + " attacked " + site + outcome(e);
			case "site died", "site abandoned" -> site + " was abandoned";
			case "attacked site" -> entity(e, "attacker_civ_id") + " attacked " + site + outcome(e);
			case "army marched" -> entity(e, "attacker_civ_id") + " sent an army" + history.figure(e.fields().getInt("attacker_general_hfid"))
				.map(f -> " under " + history.figureName(f.id())).orElse("") + " against " + site;
			case "field battle" -> battle(e, site);
			case "army turned back" -> History.text(e, "with_defenders").isEmpty() ? "the army of " + entity(e, "attacker_civ_id") + " turned back before it reached " + site
				: History.text(e, "with_defenders") + " scattered the army of " + entity(e, "attacker_civ_id") + " before it reached " + site;
			case "plundered site" -> entity(e, "attacker_civ_id") + " plundered " + site;
			case "site taken over" -> entity(e, "attacker_civ_id") + " seized " + site
				+ history.figure(e.fields().getInt("traitor_hfid")).map(f -> ", because " + history.figureName(f.id()) + " opened the gates by night").orElse("");
			case "hf abducted" -> History.id(e, "snatcher_hfid") >= 0 ? figure(e, "snatcher_hfid") + " carried off " + figure(e, "target_hfid") + " from " + site
				: alone(e, "target_hfid", " was carried off from " + site + ", and nobody saw by whom");
			case "hf freed" -> alone(e, "hfid", " came home to " + site + " after a long time in the dark");
			case "treasury robbed" -> "the coffers of " + site + " were found empty, and the lock was not even broken";
			case "stores burned" -> "the stores of " + site + " went up in flames, and it was no accident";
			case "villain exposed" -> "the plot of " + figure(e, "hfid") + " came to light in " + site + ", who had wanted " + goal(e);
			case "artifact stolen" -> alone(e, "hist_figure_id", " had " + artifact(e) + " stolen" + (History.id(e, History.SITE) >= 0 ? " from " + site : ""));
			case "artifact created" -> figure(e, "hist_figure_id", "hist_fig_id", "creator_hfid")
					+ mood(e) + " made " + artifact(e) + place(e) + helped(e);
			case "went mad" -> alone(e, "hfid", " was taken by a strange mood" + place(e) + ", could not finish, and " + Madness.valueOf(History.text(e, "madness")).told());
			case "vampire fled" -> alone(e, "mask_hfid", " vanished from " + site + ", and was the vampire " + figure(e, "hfid"));
			case "artifact lost" -> artifact(e) + " was lost in " + site;
			case "changed creature type" -> figure(e, "changer_hfid", "changer") + " turned "
					+ figure(e, "changee_hfid", "changee") + " into "
					+ Names.withArticle(Names.race(e.fields().all("new_race").isEmpty() ? "" : e.fields().all("new_race").getLast()));
			case "created structure" -> structure(e, site, "raised");
			case "razed structure" -> structure(e, site, "tore down");
			case "hf profaned structure" -> profaned(e, site);
			case "hf wounded" -> between(e, "wounder_hfid", " wounded ", "woundee_hfid", place(e));
			case "hf reunion" -> between(e, "group_1_hfid", " was reunited with ", "group_2_hfid", place(e));
			case "hf revived" -> alone(e, "hfid", " was raised from the dead" + place(e));
			case "hf convicted" -> alone(e, "convicted_hfid", " was convicted of " + orElse(History.text(e, "crime"), "a crime") + place(e)
				+ history.entity(e.fields().getInt("convicter_enid")).map(g -> " by " + history.entityName(g.id())).orElse(""));
			case "creature devoured" -> devoured(e);
			case "item stolen" -> History.text(e, "item_type").isEmpty() ? "" : alone(e, "histfig", " stole " + loot(e) + (History.id(e, History.SITE) < 0 ? "" : " from " + site));
			case "body abused" -> history.entity(History.id(e, "civ")).isEmpty() ? "" : entity(e, "civ") + switch (History.text(e, "abuse_type")) {
				case "impaled" -> " impaled the bodies of the fallen";
				case "piled" -> " heaped the bodies of the fallen into a mound";
				case "flayed" -> " flayed the bodies of the fallen";
				case "hung" -> " hung up the bodies of the fallen";
				default -> " defiled the bodies of the fallen";
			} + place(e);
			case "hf preach" -> alone(e, "speaker_hfid", " preached to the crowd" + (History.id(e, "site_hfid") >= 0 ? " in " + history.siteName(History.id(e, "site_hfid")) : place(e)));
			case "entity persecuted" -> alone(e, "persecutor_hfid", " drove " + entity(e, "target_enid") + " out of " + site);
			case "entity created" -> history.entity(History.id(e, "entity_id")).isEmpty() ? "" : entity(e, "entity_id") + " came together" + place(e);
			case "entity dissolved" -> history.entity(History.id(e, "entity_id")).isEmpty() ? "" : entity(e, "entity_id") + " broke apart"
				+ (History.text(e, "reason").contains("battle") ? " after heavy losses in battle" : "");
			case "entity alliance formed" -> groups(e, "initiating_enid", " made an alliance with ", "joining_enid", "");
			case "hf performed horrible experiments" -> alone(e, "group_hfid", " did horrible things to the living and the dead" + place(e));
			case "artifact given" -> given(e);
			case "created world construction" -> History.id(e, "site_id1") < 0 || History.id(e, "site_id2") < 0 ? "" : entity(e, "civ_id")
				+ " built a road from " + history.siteName(History.id(e, "site_id1")) + " to " + history.siteName(History.id(e, "site_id2"));
			case "hf confronted" -> alone(e, "hfid", " was confronted" + place(e) + (History.text(e, "reason").equals("ageless") ? ", for never growing old" : ""));
			case "caravan lost" -> caravanLost(e, site);
			case "land claimed" -> alone(e, "hfid", "").isEmpty() ? "" : history.figure(History.id(e, "hfid")).map(this::named).orElse("")
				+ (History.text(e, "first").equals("true") ? " took the land around " + site + " for its hunting ground" : " widened its hunting ground around " + site);
			case "land blighted" -> "the land around " + site + (History.text(e, "first").equals("true") ? " withered and turned evil" : " withered further") + (e.fields().has("doom") ? ", and people say it is the work of " + History.text(e, "doom") : ", because of " + history.figure(History.id(e, "hfid"))
				.map(f -> Demons.isDemon(f.race()) ? "the way to the underworld that stands open" : "what " + history.figureName(f.id()) + " does there").orElse("something nobody can name"));
			case "land healed" -> History.text(e, "cause").equals("elves") ? "the elves of " + site + " brought evil land near their home back to life"
				: "the land around " + site + " began to heal" + history.figure(History.id(e, "hfid")).map(f -> !f.isAlive() ? ", for " + history.figureName(f.id()) + " is dead"
					: Demons.isDemon(f.race()) ? ", for the way to the underworld is closed" : ", for " + history.figureName(f.id()) + " is gone").orElse("");
			case "unrest grew" -> "the people of " + realm(e, site) + " began to speak openly against " + History.text(e, "lord");
			case "competition" -> alone(e, "winner_hfid", " won a contest" + place(e));
			case "new site leader" -> alone(e, "new_leader_hfid", " was made ruler of " + site);
			case "insurrection started" -> "the people of " + site + " rose against " + entity(e, "target_civ_id");
			case "hf does interaction" -> curse(e);
			case "written content composed" -> writing(e);
			case "hf learns secret" -> secret(e);
			case "artifact found" -> alone(e, "hist_figure_id", " found " + artifact(e) + place(e));
			case "artifact recovered" -> alone(e, "hist_figure_id", " recovered " + artifact(e) + place(e)
					+ history.figure(e.fields().getInt("sent_by_hfid")).map(f -> " for " + history.figureName(f.id())).orElse(""));
			case "artifact possessed" -> alone(e, "hist_figure_id", " claimed " + artifact(e) + place(e));
			case "artifact stored" -> alone(e, "hist_figure_id", " laid " + artifact(e) + " to rest" + place(e));
			case "war declared" -> entity(e, "aggressor_ent_id") + " went to war with " + entity(e, "defender_ent_id") + grievance(e);
			case "peace accepted" -> peace(e);
			case "add hf entity link" -> office(e);
			case "add hf hf link" -> History.text(e, "link_type").equals("spouse") ? between(e, "hfid", " married ", "hfid_target", place(e)) : "";
			case "change hf state" -> !History.text(e, "mood").isEmpty() ? struck(e) : History.text(e, "reason").equals("preaching") ? alone(e, "hfid", " came to " + site + ", and preached on the square")
				: History.text(e, "reason").equals("persecution") ? alone(e, "hfid", " fled to " + site + ", to be free to pray as they like") : History.text(e, "reason").equals("lair") ? "the " + race(e) + " " + figure(e, "hfid") + (history.figure(History.id(e, "hfid")).filter(Caverns::isBelow).isPresent() ? " climbed out of the caverns and made its lair in " : " made its lair in ") + site : "";
			case "came of age" -> alone(e, "hfid", " came of age and became " + profession(e)
				+ (e.fields().getInt("teacher_hfid") < 0 ? "" : ", like " + relative(e, "hfid", "teacher_hfid")));
			case "trade passed on" -> History.text(e, "died").equals("true")
				? alone(e, "hfid", " took over the work of " + relative(e, "hfid", "teacher_hfid") + ", as " + profession(e))
				: alone(e, "teacher_hfid", " grew too old to work, and " + relative(e, "teacher_hfid", "hfid") + ", is the " + Names.race(History.text(e, "job")) + " now");
			case "grudge inherited" -> between(e, "hfid", History.text(e, "slain").equals("true") ? " swore never to forgive " : " took up an old quarrel with ", "target_hfid",
				History.text(e, "slain").equals("true") ? " for the death of " + relative(e, "hfid", "teacher_hfid") : ", like " + relative(e, "hfid", "teacher_hfid") + ", before");
			case "heir born" -> birth(e);
			case "hero retired" -> alone(e, "hfid", " laid down their arms and settled" + place(e));
			case Events.PROPHET -> alone(e, "hfid", " heard " + Creed.whom(history, e.fields().getInt("god_hfid")) + place(e) + calling(e) + ", and began to preach " + creed(e, Events.CREED));
			case Events.TURNED -> "most people in " + site + " turned to " + creed(e, Events.CREED) + ", and gave it their temple"
				+ (e.fields().getInt("before") == -1 ? "" : ", which had belonged to " + creed(e, "before"));
			case Events.RULER_TURNED -> alone(e, "hfid", ", who rules " + entity(e, "civ_id") + ", took up " + creed(e, Events.CREED));
			case Events.GUILD_HOUSE -> guild(e) + " opened a house in " + site;
			case Events.GUILD_LEFT -> guild(e) + " gave up its house in " + site + (History.text(e, "rival_name").isEmpty() ? "" : ", after " + History.text(e, "rival_name") + " had made life there too hard");
			case Events.GUILD_OVER -> guild(e) + " closed its last door, and is no more";
			case Events.GUILD_MASTER -> History.id(e, "hfid") < 0 ? "" : alone(e, "hfid", " became the master of " + guild(e));
			case Events.GUILD_FEUD -> guild(e) + " and " + History.text(e, "rival_name") + " began a feud over " + History.text(e, "quarrel");
			case Events.GUILD_PEACE -> guild(e) + " and " + History.text(e, "rival_name") + " shook hands, and ended their feud";
			case Events.GUILD_BLOW -> guild(e) + " " + History.text(e, "deed").formatted(History.text(e, "rival_name")) + place(e);
			case Events.GUILD_ALMS -> guild(e) + " sent wagons with what " + site + " needed, and asked for nothing";
			case Events.SEATED -> alone(e, "hfid", " settled in " + site + ", and those who follow " + creed(e, Events.CREED) + " call the town holy");
			case Events.SILENT -> alone(e, "hfid", " fell silent" + place(e) + ", for nobody would listen to " + creed(e, Events.CREED));
			case Events.FAITH_DIED -> "the last who still followed " + creed(e, Events.CREED) + " gave it up";
			case Events.PERSECUTED -> alone(e, "hfid", " drove those who follow " + creed(e, Events.CREED) + " out of " + site);
			case Events.CULT_FOUND -> History.text(e, "won").equals("true") ? creed(e, Events.CREED) + " came out into the open" + place(e) + ". They feed " + patron(e) + ", and nobody there dares to say a word"
				: "it came out that some people" + place(e) + " fed " + patron(e) + " in secret. They called themselves " + creed(e, Events.CREED) + ", and " + figure(e, "hfid") + " led them";
			case Events.DOOM_STAGE -> omen(e, site);
			case Events.DOOM_HOLD -> "something rose from the ground near " + site + ", and people called it a foothold of " + History.text(e, "title");
			case Events.DOOM_RAID -> "the host of " + History.text(e, "title") + " fell upon " + site + (History.text(e, "held").equals("true") ? ", but the town was ready, and held" : ", and " + History.text(e, "lost") + " people died");
			case Events.DOOM_BEATEN -> "the allies fought " + History.text(e, "title") + " not far from " + site + ", and were beaten";
			case Events.DOOM_WON -> foe(e) + " got what they wanted. From then on, people spoke of the age of " + History.text(e, "title");
			case Events.DOOM_OVER -> end(e);
			case "statue raised" -> "the people of " + site + " put up a statue of " + History.text(e, "hero") + deed(e.fields().getInt("feat"), History.text(e, "hero"));
			default -> "";
		};
		if (sentence.isEmpty()) return Optional.empty();
		return Optional.of("In the year " + e.year() + ", " + sentence + ".");
	}

	private String foe(HistoricalEvent e) { return figure(e, "hfid") + ", whom people called " + History.text(e, "title") + ","; }

	/** Before the third stage, nobody knows who it is. */
	private String omen(HistoricalEvent e, String site) {
		String title = History.text(e, "title");
		return switch (e.fields().getInt("stage")) {
			case 1 -> "people in many towns saw the same bad signs, and began to speak of " + title;
			case 2 -> title + " stirred, somewhere not far from " + site + ", and nobody could say who or what it was";
			case 3 -> foe(e) + " gathered a host not far from " + site;
			case 4 -> foe(e) + " went to war against all who live";
			default -> foe(e) + " came out into the open. Whoever wanted to stop it had to do it now";
		};
	}

	private String end(HistoricalEvent e) {
		String player = History.text(e, "player"), foe = figure(e, "hfid") + ", whom people called " + History.text(e, "title");
		return switch (History.text(e, "how")) {
			case "SLAIN" -> (player.isEmpty() ? "someone" : player) + " struck down " + foe;
			case "BOUND" -> player + " bound " + foe + ", below stones that nobody can move";
			case "APPEASED" -> player + " laid " + foe + ", to rest, without a blow";
			default -> "the allies" + (player.isEmpty() ? "" : " whom " + player + " had brought together") + " broke the host of " + foe;
		};
	}

	private String byPlayer(HistoricalEvent e, String player, String site) {
		return switch (e.type()) {
			case "hf died" -> player + " slew " + figure(e, History.VICTIM) + place(e);
			case "vampire unmasked" -> player + " saw through " + figure(e, "mask_hfid") + " in " + site + ", who was the vampire " + figure(e, "hfid");
			case "villain exposed" -> player + " ended the plot of " + figure(e, "hfid") + " in " + site + ", who had wanted " + goal(e);
			case "hf convicted" -> alone(e, "convicted_hfid", " was handed to the guards of " + site + " by " + player + " for "
				+ orElse(History.text(e, "crime"), "a crime"));
			case Events.DOOM_RAZED -> player + " razed a foothold of " + History.text(e, "title") + " near " + site;
			case Events.DOOM_PACT -> player + " had " + entity(e, "civ_id") + " swear to fight " + History.text(e, "title");
			case Events.DOOM_READY -> player + " made " + site + " ready for " + History.text(e, "title");
			case Events.DOOM_REPELLED -> player + " drove the host of " + History.text(e, "title") + " away from " + site;
			case Events.DOOM_MARCH -> player + " called the allies to war, and they marched against " + History.text(e, "title");
			case Events.DOOM_OVER -> end(e);
			case "created site" -> player + " founded " + site;
			case "reclaim site" -> player + " reclaimed the ruins of " + site;
			case "hf freed" -> alone(e, "hfid", " came home to " + site + " out of the lair of " + figure(e, "captor_hfid") + ", thanks to " + player);
			case Events.CLEARED -> player + " put an end to what kept watch below " + site;
			case Events.BROUGHT_HOME -> player + " brought the bones of " + figure(e, "hfid") + " home to " + site;
			case "artifact given" -> player + " was given " + artifact(e) + place(e);
			case "underworld opened" -> player + (e.fields().has("again") ? " broke the seal on the underworld near " + site
				: " dug too deep near " + site + ", and opened the underworld");
			case "underworld closed" -> player + " sealed the underworld near " + site;
			case "artifact stored" -> player + " brought " + artifact(e) + " home to " + site;
			case "artifact won" -> player + " won " + artifact(e) + " from " + History.text(e, "foe");
			case "caravan lost" -> player + " robbed " + caravan(e) + " on its way to " + site;
			case "land healed" -> player + " drove the evil from the land near " + site;
			case "shortage ended" -> switch (History.text(e, "how")) {
				case "road" -> player + " drove the bandits off the road to " + site + ", and traders came again";
				case "mine" -> player + " brought the timber that opened a mine again, and " + site + " had " + ware(e).word();
				case "caravan" -> player + " saw the caravan through that brought " + site + " enough " + ware(e).word() + " again";
				case "lord" -> player + " paid for the " + ware(e).word() + " that " + site + " lacked";
				default -> player + " brought " + ware(e).word() + " to " + site + " when it had run short";
			};
			case "service sworn" -> player + " swore to serve " + entity(e, "civ_id") + ", and was made a thane";
			case "service ended" -> player + switch (History.text(e, "cause")) {
				case "died" -> " died in the service of ";
				case "retired" -> " laid down their titles, after years in the service of ";
				default -> " left the service of ";
			} + entity(e, "civ_id");
			case "land granted" -> player + " was given " + site + " to hold" + (History.id(e, "hfid") < 0 ? "" : " by " + figure(e, "hfid")) + ", and became " + title(e) + " of " + entity(e, "civ_id");
			case "land lost" -> History.text(e, "cause").equals("revolt") ? "the people of " + site + " drove out the tax collectors of " + player + ", and would have them as their lord no more"
				: player + " gave up " + site;
			case "heir named" -> figure(e, "hfid") + " chose " + player + " to rule " + entity(e, "civ_id") + " after them";
			case "throne taken" -> switch (History.text(e, "how")) {
				case "heir" -> player + " took the throne that was promised to them, and became " + title(e) + " of " + entity(e, "civ_id");
				case "slain" -> player + " sat down on the throne of the ruler they had slain, and became " + title(e) + " of " + entity(e, "civ_id");
				default -> player + (History.id(e, "before_hfid") < 0 ? " took an empty throne" : " made " + figure(e, "before_hfid") + " step down")
					+ " with the towns behind them, and became " + title(e) + " of " + entity(e, "civ_id");
			};
			case "throne lost" -> switch (History.text(e, "cause")) {
				case "revolt" -> "the people of " + entity(e, "civ_id") + " rose against " + player + ", and took the crown from them";
				case "died" -> player + ", who ruled " + entity(e, "civ_id") + ", died";
				case "retired" -> player + " ruled " + entity(e, "civ_id") + " no longer as an adventurer, but from the throne";
				default -> player + " gave up the throne of " + entity(e, "civ_id");
			};
			case "feast held" -> player + " held a feast for the people of " + site;
			case "site grew" -> player + " had new houses built in " + site;
			case "site walled" -> player + " had a wall raised around " + site;
			case "war declared" -> player + " led " + entity(e, "aggressor_ent_id") + " into war with " + entity(e, "defender_ent_id");
			case "army marched" -> player + " sent an army of " + entity(e, "attacker_civ_id") + " against " + site;
			case "peace accepted" -> player + " made peace with " + entity(e, "source") + " for " + entity(e, "destination");
			case "peace offered" -> entity(e, "source") + " sent envoys to " + player + ", and asked for peace";
			case "peace refused" -> entity(e, "source") + " would not hear of peace with " + player;
			case Events.FAITH_FOUNDED -> player + " founded " + creed(e, Events.CREED) + place(e) + ", in the name of " + Creed.whom(history, e.fields().getInt("god_hfid"));
			case Events.GUILD_MASTER -> player + " became the master of " + guild(e);
			case Events.GUILD_BLOW -> player + " did " + History.text(e, "rival_name") + " harm" + place(e) + ", for " + guild(e);
			case Events.TURNED -> player + " won most people in " + site + " for " + creed(e, Events.CREED) + ", and it got the temple";
			case Events.FAITH_TAKEN -> History.text(e, "secret").equals("true") ? "" : player + " took up " + creed(e, Events.CREED);
			case Events.FAITH_LEFT -> History.text(e, "secret").equals("true") ? "" : player + " turned away from " + creed(e, Events.CREED);
			case Events.SPARED -> player + " spoke up for those in " + site + " who believe something else, and " + entity(e, "civ_id") + " promised to leave them in peace";
			case Events.CULT_FOUND -> player + " found out that some people" + place(e) + " fed " + patron(e) + " in secret. They called themselves " + creed(e, Events.CREED);
			case "caravan guarded" -> player + " brought " + caravan(e) + " safely to " + site
					+ (History.text(e, "fought").equals("true") ? ", and fought off those who wanted to rob it" : "");
			default -> "";
		};
	}

	private String creed(HistoricalEvent e, String key) { return Creed.name(history, e.fields().getInt(key)); }
	private String patron(HistoricalEvent e) { return Creed.whom(history, e.fields().getInt("god_hfid")); }

	/** What made somebody listen to a god. */
	private String calling(HistoricalEvent e) {
		return switch (History.text(e, "cause")) {
			case "hunger" -> " while people went hungry";
			case "beast" -> " after a beast had come";
			case "war" -> " after soldiers had come";
			case "schism" -> " otherwise than the priests did";
			default -> " in a dream";
		};
	}

	/** What an event is about: a town, or a whole people if it names none. */
	private String realm(HistoricalEvent e, String site) { return History.id(e, History.SITE) < 0 ? entity(e, "civ_id") : site; }

	private static String title(HistoricalEvent e) { return orElse(History.text(e, "title"), "ruler"); }

	private static Ware ware(HistoricalEvent e) { return Ware.valueOf(History.text(e, "ware")); }

	private String shortage(HistoricalEvent e, String site) {
		int culprit = e.fields().getInt("culprit");
		String ware = ware(e).word(), lack = site + " ran short of " + ware;
		return switch (Cause.valueOf(History.text(e, "cause"))) {
			case HARVEST -> "the harvest of " + site + " failed, and " + ware + " ran short";
			case ROAD -> culprit >= 0 ? lack + ", because the bandits of " + history.siteName(culprit) + " let no trader through" : lack + ", because no caravan came through";
			case MINE -> culprit == e.fields().getInt("site_id") ? "the mine of " + site + " fell in, and " + ware + " ran short"
				: lack + ", because the mine of " + history.siteName(culprit) + " had fallen in";
			case FIRE -> lack + " after its stores had burned";
			case WAR -> lack + " after " + history.entityName(culprit) + " had plundered it";
			case WINTER -> "the winter was hard, and " + ware + " ran short in " + site;
		};
	}

	/** By the name in the event, because made up guilds are nowhere else. */
	private static String guild(HistoricalEvent e) { return History.text(e, "name"); }

	private String relief(HistoricalEvent e, String site) {
		String ware = ware(e).word();
		return switch (History.text(e, "how")) {
			case "harvest" -> "a better harvest filled the barns of " + site + " again";
			case "thaw" -> "the snow melted, and " + site + " had enough to eat again";
			case "road" -> "the road to " + site + " was free again, and traders brought " + ware;
			case "mine" -> "the way to the mine was clear again, and " + site + " had " + ware;
			case "guild" -> "with the help of a guild, " + site + " had " + ware + " again";
			case "spoils" -> "soldiers brought home to " + site + " the food they had taken from others";
			default -> "traders brought " + site + " the " + ware + " it lacked";
		};
	}

	private String deed(int event, String hero) {
		HistoricalEvent feat = history.world().event(event);
		return feat == null ? "" : deedOf(feat, hero).map(what -> ", who " + what).orElse("");
	}

	/** What someone did in this event, to go after "who" or their name: "slew the dragon Smolder in Boatmurdered". */
	public Optional<String> deedOf(HistoricalEvent e, String hero) {
		String site = history.siteName(History.id(e, History.SITE)), enemy = entity(e, "attacker_civ_id");
		if (e.isType("hf convicted")) return Optional.of("handed " + figure(e, "convicted_hfid") + " to the guards of " + site);
		if (Legend.names(e, "player").contains(hero)) {
			String told = byPlayer(e, hero, site);
			if (e.isType("hf died")) {
				int victim = History.id(e, History.VICTIM);
				String race = history.figure(victim).filter(Beasts::isBeast).map(f -> "the " + Names.race(f.race()) + " ").orElse("");
				return Optional.of("slew " + race + history.figureName(victim) + place(e));
			}
			return told.startsWith(hero + " ") ? Optional.of(told.substring(hero.length() + 1)) : Optional.empty();
		}
		return Optional.ofNullable(switch (e.type()) {
			case "artifact created" -> "brought " + figure(e, "hist_figure_id", "hist_fig_id", "creator_hfid") + " what it took to make " + artifact(e);
			case "hf attacked site" -> "helped to drive " + figure(e, "attacker_hfid") + " away from " + site;
			case "attacked site" -> Legend.names(e, "helper").contains(hero) ? "helped " + site + " hold against " + enemy : "helped " + enemy + " storm " + site;
			case "army turned back" -> "scattered the army that " + enemy + " had sent against " + site;
			case "field battle" -> "fought for " + entity(e, Legend.names(e, "with_defenders").contains(hero) ? "defender_civ_id" : "attacker_civ_id") + " in the battle on the way to " + site;
			default -> null;
		});
	}

	/** What drove people away. */
	private String fear(HistoricalEvent e) {
		int culprit = e.fields().getInt("culprit");
		return switch (History.text(e, "cause")) {
			case Events.DOOM_RAID, "hf attacked site" -> ", for fear of " + history.figureName(culprit);
			case "plundered site" -> ", after " + history.entityName(culprit) + " had plundered it";
			case "site taken over" -> ", because they would not live under " + history.entityName(culprit);
			case "attacked site" -> ", for fear of " + history.entityName(culprit);
			case "shortage began" -> ", because there was not enough to eat";
			case "taxes" -> ", because of the taxes they had to pay";
			default -> "";
		};
	}

	/** What a villain was after. */
	private String goal(HistoricalEvent e) { return Plan.valueOf(History.text(e, "plan")).goal(history, e.fields().getInt("target")); }

	private String caravan(HistoricalEvent e) { return "a caravan from " + history.siteName(History.id(e, "origin_site_id")); }

	private String caravanLost(HistoricalEvent e, String site) {
		String who = history.entity(e.fields().getInt("attacker_civ_id")).map(a -> Names.within(a.name())).filter(n -> !n.isEmpty()).orElse("");
		return switch (History.text(e, "cause")) {
			case "bandits" -> (who.isEmpty() ? "bandits" : who) + " robbed " + caravan(e) + " on its way to " + site;
			case "patrol" -> (who.isEmpty() ? "soldiers" : who) + " robbed " + caravan(e) + " on its way to " + site;
			case "animals" -> "wild animals fell upon " + caravan(e) + " on its way to " + site;
			case "undead" -> "the dead fell upon " + caravan(e) + " on its way to " + site;
			default -> caravan(e) + " never arrived in " + site;
		};
	}

	private static String mood(HistoricalEvent e) {
		return switch (History.text(e, "mood").toUpperCase(Locale.ROOT)) {
			case "FEY" -> ", taken by a fey mood,";
			case "SECRETIVE" -> ", in a secretive mood,";
			case "POSSESSED" -> ", possessed by unknown forces,";
			case "MACABRE" -> ", in a macabre mood,";
			case "FELL" -> ", in a fell mood,";
			default -> "";
		};
	}

	/** When a mood takes hold of someone. The game tells of it apart from what they make. */
	private String struck(HistoricalEvent e) {
		String kind = mood(e).replace(",", "");
		return alone(e, "hfid", switch (History.text(e, "mood").toLowerCase(Locale.ROOT)) {
			case "melancholy" -> " lost all joy in life";
			case "berserk" -> " went berserk";
			case "insane", "raving" -> " went mad";
			case "possessed" -> " was possessed by unknown forces";
			default -> kind.isEmpty() ? " was taken by a strange mood" : " was taken by " + kind.replaceFirst("^ (taken by|in) ", "");
		} + place(e));
	}

	private String devoured(HistoricalEvent e) {
		String prey = history.figure(History.id(e, "victim")).map(f -> history.figureName(f.id()))
			.orElse(History.text(e, "race").isEmpty() ? "" : Names.withArticle(Names.race(History.text(e, "race"))));
		return history.figure(History.id(e, "eater")).filter(f -> !prey.isEmpty())
			.map(f -> named(f) + " devoured " + prey + place(e)).orElse("");
	}

	private String attacker(HistoricalEvent e) {
		return history.figure(History.id(e, "attacker_hfid")).map(this::named).orElseGet(() -> figure(e, "attacker_hfid"));
	}

	/** Such as "the dragon Smolder", as the name of a beast alone says little. People go without. */
	private String named(HistoricalFigure figure) {
		return (Beasts.isBeast(figure) ? "the " + Names.race(figure) + " " : "") + history.figureName(figure.id());
	}

	private static String loot(HistoricalEvent e) {
		String material = History.text(e, "mat"), kind = History.text(e, "item_type").toLowerCase(Locale.ROOT).replace('_', ' ');
		// "River spirits drink" and "apple plant growth" say too much.
		return EDIBLE.contains(kind) && !material.isEmpty() ? material : (material + " " + kind).trim();
	}

	/** Neither file names both sides of every gift. */
	private String given(HistoricalEvent e) {
		return between(e, "giver_hist_figure_id", " gave " + artifact(e) + " to ", "receiver_hist_figure_id", place(e));
	}

	private String groups(HistoricalEvent e, String who, String did, String whom, String rest) {
		return history.entity(History.id(e, who)).isEmpty() || history.entity(History.id(e, whom)).isEmpty() ? "" : entity(e, who) + did + entity(e, whom) + rest;
	}

	private static String helped(HistoricalEvent e) {
		String helper = History.text(e, "helper");
		return helper.isEmpty() ? "" : " with what " + helper + " had brought";
	}

	/** Only attacks that a player saw say how they went. */
	private static String outcome(HistoricalEvent e) {
		String foe = History.text(e, "with_attackers");
		if (History.text(e, "held").equals("false") && !foe.isEmpty()) return ", with " + foe + " in their ranks, and broke its defence";
		if (!History.text(e, "held").equals("true")) return "";
		String helper = History.text(e, "helper");
		return helper.isEmpty() ? " and was driven off" : ", and " + helper + " helped to drive them off";
	}

	private String battle(HistoricalEvent e, String site) {
		// The export does not say who won.
		if (!e.fields().has("won")) return groups(e, "attacker_civ_id", " fought ", "defender_civ_id", " in the open field");
		boolean won = History.text(e, "won").equals("true");
		String winner = entity(e, won ? "attacker_civ_id" : "defender_civ_id"), loser = entity(e, won ? "defender_civ_id" : "attacker_civ_id");
		String beside = History.text(e, won ? "with_attackers" : "with_defenders"), against = History.text(e, won ? "with_defenders" : "with_attackers");
		return winner + " beat the army of " + loser + " in a battle on the way to " + site
			+ (!beside.isEmpty() ? ", and " + beside + " fought beside them" : !against.isEmpty() ? ", though " + against + " fought for the losers" : "");
	}

	/** What a soldier of {@code civ} says about the latest war with this enemy. */
	public String causeOfWar(int civ, int enemy) {
		EventCollection war = history.world().eventCollections().stream().filter(c -> c.type().equals("war") && (c.aggressorId() == civ && c.defenderId() == enemy
			|| c.aggressorId() == enemy && c.defenderId() == civ)).reduce((a, b) -> b.startYear() >= a.startYear() ? b : a).orElse(null);
		if (war == null) return "Nobody remembers how it began.";
		String began = Names.title(history.entityName(war.aggressorId())) + " attacked " + Names.title(history.entityName(war.defenderId())) + " in the year " + war.startYear();
		return began + war.eventIds().stream().map(history.world()::event).filter(e -> e != null && e.isType("war declared")).findFirst().map(this::grievance).orElse("")
			+ (war.name().isBlank() ? "." : ". They call it " + Names.title(war.name()) + ".");
	}

	/** Why a war began, if the reason names something. */
	private String grievance(HistoricalEvent e) {
		int target = e.fields().getInt("target");
		return switch (History.text(e, "reason")) {
			case "AVENGE" -> ", because " + history.figureName(target) + " had killed their ruler's kin";
			case "PUNISH" -> " to avenge a town they had lost";
			case "RECOVER" -> " over " + history.artifact(target).map(history::artifactName).orElse("a stolen treasure");
			case "HUNGER" -> ", because there was no bread left in " + history.siteName(target);
			case "CONQUER" -> ", wanting " + history.siteName(target) + " for themselves";
			case "USURPER" -> ", because they would not bow to " + History.text(e, "monarch");
			case "FAITH" -> " in the name of " + creed(e, Events.CREED) + switch (Faiths.Reason.valueOf(History.text(e, "cause"))) {
				case MARTYR -> ", because they had put " + history.figureName(target) + " to death";
				case DRIVEN_OUT -> ", because they had driven the faithful out of " + history.siteName(target);
				case HOLY_TOWN -> ", because they hold the holy town " + history.siteName(target);
				case ZEAL -> ", because they follow " + Creed.name(history, target);
				case ALLY -> ", at the side of " + history.entityName(target);
			};
			case "WISH" -> ", because " + History.text(e, "player") + " wanted it";
			default -> "";
		};
	}

	/** Exported peace events do not always say who made peace. */
	private String peace(HistoricalEvent e) {
		return history.entity(e.fields().getInt("source")).isEmpty() || history.entity(e.fields().getInt("destination")).isEmpty() ? ""
			: entity(e, "source") + " made peace with " + entity(e, "destination");
	}

	private String office(HistoricalEvent e) {
		Entity group = history.world().entity(History.id(e, "civ_id", "civ"));
		HistoricalFigure holder = history.world().figure(History.id(e, "hfid", "histfig"));
		if (group == null || holder == null || !History.text(e, "link").equals("position")) return "";
		return group.positions().stream().filter(p -> p.id() == e.fields().getInt("position_id")).findFirst().map(p -> p.titleFor(holder.sex()))
			.filter(title -> !title.isBlank()).map(title -> history.figureName(holder.id()) + " became " + title + " of " + history.entityName(group.id()) + inheritance(e)).orElse("");
	}

	/** Such as "a weaver". The export has a word of its own for those with no special work. */
	private static String profession(HistoricalEvent e) {
		String job = Names.race(History.text(e, "job"));
		return job.equals("standard") || job.equals("creature") ? "a hauler" : Names.withArticle(job);
	}

	/** Such as "her mother, Olin". Only the name if the two are not related. */
	private String relative(HistoricalEvent e, String who, String of) {
		HistoricalFigure person = history.world().figure(History.id(e, who)), other = history.world().figure(History.id(e, of));
		if (person == null || other == null) return "someone forgotten";
		String word = Kin.relation(history.world(), person, other);
		return word.isEmpty() ? history.figureName(other.id()) : Kin.whose(person) + " " + word + ", " + history.figureName(other.id());
	}

	private String inheritance(HistoricalEvent e) {
		HistoricalFigure child = history.world().figure(e.fields().getInt("regent_for_hfid"));
		if (child != null) return ", until " + history.figureName(child.id()) + " is old enough to rule";
		return e.fields().getInt("heir_of_hfid") < 0 ? "" : " after " + relative(e, "hfid", "heir_of_hfid");
	}

	private String birth(HistoricalEvent e) {
		Entity realm = history.world().entity(e.fields().getInt("civ_id"));
		HistoricalFigure child = history.world().figure(e.fields().getInt("hfid"));
		if (realm == null || child == null) return "";
		return history.figureName(e.fields().getInt("ruler_hfid")) + ", who rules " + history.entityName(realm.id()) + ", had a " + Kin.word(child, "daughter", "son", "child")
			+ ", " + history.figureName(child.id());
	}

	private String race(HistoricalEvent e) { return history.figure(History.id(e, "hfid")).map(Names::race).orElse("creature"); }

	/** Something one person did or went through. Not worth telling if the export does not say who. */
	private String alone(HistoricalEvent e, String who, String what) {
		return history.figure(History.id(e, who)).isEmpty() ? "" : figure(e, who) + what;
	}

	private String between(HistoricalEvent e, String who, String did, String whom, String rest) {
		return history.figure(History.id(e, whom)).isEmpty() ? "" : alone(e, who, did + figure(e, whom) + rest);
	}

	/** Interactions have made-up ids, but the game names those of its night creatures after them. */
	private String curse(HistoricalEvent e) {
		String kind = History.text(e, "interaction").toUpperCase(Locale.ROOT);
		if (History.text(e, "interaction_action").contains("ghoulish")) return alone(e, "target_hfid", " was turned into a ghoul" + place(e));
		String form = kind.contains("VAMPIRE") ? "vampire" : kind.contains("WEREBEAST") ? "werebeast" : "";
		return form.isEmpty() ? "" : between(e, "doer_hfid", " cursed ", "target_hfid", " to live as a " + form + place(e));
	}

	/** The two files name the teacher and the slab or book differently. */
	private String secret(HistoricalEvent e) {
		int teacher = History.id(e, "teacher_hfid", "teacher");
		String from = history.figure(teacher).map(f -> " from " + history.figureName(teacher)).orElse("")
			+ (history.artifact(History.id(e, History.ARTIFACT)).isPresent() ? " from " + artifact(e) : "");
		int student = History.id(e, "student_hfid", "student");
		return history.figure(student).isEmpty() ? "" : history.figureName(student) + " learned the secrets of life and death" + from;
	}

	private String writing(HistoricalEvent e) {
		WrittenContent work = history.world().writtenContent(History.id(e, "wc_id"));
		if (work == null || work.title() == null || work.title().isBlank()) return "";
		return alone(e, "hist_figure_id", " wrote " + history.titleOf(work) + place(e));
	}

	private String profaned(HistoricalEvent e, String site) {
		return building(e).map(name -> alone(e, "hist_fig_id", " profaned " + name + " in " + site)).orElse("");
	}

	private String place(HistoricalEvent e) {
		int site = History.id(e, History.SITE);
		return site >= 0 ? " in " + history.siteName(site) : "";
	}

	private static String orElse(String text, String other) { return text.isBlank() ? other : text; }

	private String death(HistoricalEvent e) {
		String victim = figure(e, History.VICTIM);
		int slayer = History.id(e, History.SLAYER);
		String cause = CAUSES.getOrDefault(History.text(e, "cause").toLowerCase(Locale.ROOT), "died");
		String place = place(e);
		if (History.text(e, "cause").startsWith("exec ")) {
			return victim + " " + cause + place + history.figure(slayer).map(f -> " by " + history.figureName(f.id())).orElse("");
		}
		if (slayer < 0) {
			String killer = Names.race(History.text(e, "slayer_race"));
			return killer.equals("creature") || killer.startsWith("-") ? victim + " " + cause + place
				: victim + " was killed by " + Names.withArticle(killer) + place;
		}
		String race = history.figure(slayer).map(f -> "the " + Names.race(f) + " ").orElse("");
		return race + history.figureName(slayer) + " killed " + victim + place;
	}

	private String structure(HistoricalEvent e, String site, String did) {
		return building(e).map(name -> entity(e, "civ_id", "site_civ_id") + " " + did + " " + name + " in " + site).orElse("");
	}

	private Optional<String> building(HistoricalEvent e) {
		int id = History.id(e, "structure_id", "structure");
		return history.site(History.id(e, History.SITE)).stream().flatMap(s -> s.structures().stream())
				.filter(s -> s.id() == id && s.name() != null && !s.name().isBlank()).findFirst()
				.map(s -> Names.within(s.name()));
	}

	private String entity(HistoricalEvent e, String... keys) { return history.entityName(History.id(e, keys)); }
	private String figure(HistoricalEvent e, String... keys) { return history.figureName(History.id(e, keys)); }

	private String artifact(HistoricalEvent e) {
		int id = History.id(e, History.ARTIFACT);
		return history.artifact(id)
				.map(history::artifactName).filter(n -> !n.isEmpty()).orElse("a nameless treasure");
	}

	/** The best-remembered moments of a place, in order of time. */
	public List<String> storyOf(Site site, int limit) {
		return memories(site, limit).stream().map(e -> tell(e).orElseThrow()).toList();
	}

	/** The events behind {@link #storyOf}. Every one of them can be told. */
	public List<HistoricalEvent> memories(Site site, int limit) {
		return history.eventsAt(site.id()).stream().filter(e -> tell(e).isPresent())
				.sorted(Comparator.comparingInt(Teller::weight).reversed().thenComparing(Comparator.comparingInt(HistoricalEvent::year).reversed()))
				.limit(limit)
				.sorted(History.ORDER).toList();
	}

	/** How much an event matters to those who tell of it, up to 10. */
	public static int weight(HistoricalEvent e) {
		return switch (e.type()) {
			case "hf destroyed site", "destroyed site", "underworld opened", "underworld closed" -> 10;
			case "throne taken", "throne lost", Events.DOOM_OVER, Events.DOOM_WON -> 10;
			case Events.DOOM_STAGE -> 9;
			case Events.DOOM_RAID, Events.DOOM_MARCH, Events.DOOM_BEATEN, Events.DOOM_PACT -> 8;
			case Events.DOOM_HOLD, Events.DOOM_RAZED, Events.DOOM_READY, Events.DOOM_REPELLED -> 7;
			case "land granted", "land lost" -> 7;
			case "heir named", "unrest grew", "peace offered" -> 6;
			case "field battle" -> 7;
			case "land claimed", "land blighted" -> History.text(e, "first").equals("true") ? 7 : 2;
			case "land healed" -> e.fields().has("player") ? 7 : 4;
			case "shortage began" -> 6;
			case "shortage ended" -> e.fields().has("player") ? 7 : 4;
			case "army turned back" -> History.text(e, "with_defenders").isEmpty() ? 2 : 7;
			case "created site", "reclaim site", "site died", "site abandoned", "war declared", "peace accepted" -> 8;
			case "hf abducted", "artifact created", "went mad", "vampire unmasked", "vampire fled", "artifact lost", "hf attacked site", "treasury robbed", "stores burned", "villain exposed", "artifact stolen", "changed creature type", "insurrection started", "hf learns secret",
				"hero retired", "statue raised" -> 7;
			case "site shrank", "site walled", "site taken over", "attacked site", "hf freed", "hf revived", "hf does interaction" -> 6;
			case "heir born", "grudge inherited" -> 4;
			case "trade passed on" -> 3;
			case "faith founded", "cult exposed" -> 8;
			case "guild master chosen" -> e.fields().has("player") ? 9 : 4;
			case "guild house opened", "guild house closed", "guild came to an end", "guild feud began", "guild feud ended", "guild gave alms", "guild struck" -> 6;
			case "prophet arose", "faith persecuted", "ruler converted" -> 7;
			case Events.CLEARED -> 8;
			case Events.BROUGHT_HOME -> 5;
			case "town converted" -> e.fields().has("player") ? 8 : 7;
			case "holy town chosen", "faith spared" -> 6;
			case "change hf state" -> History.text(e, "reason").equals("preaching") ? 4 : 6;
			case "came of age" -> e.fields().getInt("teacher_hfid") < 0 ? 1 : 3;
			case "new site leader", "add hf entity link", "razed structure", "hf profaned structure" -> 5;
			// Of murders that a villain ordered, everyone talks.
			case "hf died" -> e.fields().has(Crime.VILLAIN) || e.fields().has("hero") || History.text(e, "cause").equals(Events.MARTYRED) || History.text(e, "cause").equals(Events.SACRIFICED) ? 7 : History.id(e, History.SLAYER) >= 0 ? 5 : 1;
			case "artifact recovered" -> e.fields().has("sent_by_hfid") ? 7 : 4;
			case "artifact won" -> 6;
			case "hf convicted", "hf reunion", "artifact found", "artifact possessed", "site grew", "caravan lost", "caravan guarded" -> 4;
			case "hf performed horrible experiments", "entity persecuted" -> 6;
			case "body abused", "entity alliance formed" -> 5;
			case "creature devoured" -> History.id(e, "victim") >= 0 ? 5 : 1;
			case "item stolen" -> 1;
			// People talk about armies while they are on their way. Afterwards, only what came of it counts.
			case "army marched", "competition", "artifact stored", "hf wounded", "add hf hf link", "hf preach", "hf confronted" -> 2;
			default -> 3;
		};
	}
}
