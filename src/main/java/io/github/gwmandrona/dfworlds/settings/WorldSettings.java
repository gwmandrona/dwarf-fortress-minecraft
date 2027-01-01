package io.github.gwmandrona.dfworlds.settings;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.story.HistoryRules;
import io.github.gwmandrona.dfworlds.travel.TravelRules;
import io.github.gwmandrona.dfworlds.underworld.UnderworldModule;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The server's side of the settings page. Every setting is kept in game rules, so the page, the command and the screen for
 * new worlds all change the same thing. A danger has two rules: one turns it on, and one says how strong it is.
 */
public final class WorldSettings {
	public static final GameRule<Strength> RAID_STRENGTH = strength("raid_strength");
	public static final GameRule<Strength> AMBUSH_STRENGTH = strength("ambush_strength");
	public static final GameRule<Boolean> NIGHT_HUNTERS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("night_hunters"));
	public static final GameRule<Strength> NIGHT_HUNTER_STRENGTH = strength("night_hunter_strength");
	/** Whether night trolls carry people off, and necromancers' experiments get away. */
	public static final GameRule<Boolean> NIGHT_CREATURES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("night_creatures"));
	public static final GameRule<Strength> NIGHT_CREATURE_STRENGTH = strength("night_creature_strength");
	public static final GameRule<Strength> VAMPIRE_STRENGTH = strength("vampire_strength");
	public static final GameRule<Strength> WEREBEAST_STRENGTH = strength("werebeast_strength");
	public static final GameRule<Strength> DEMON_STRENGTH = strength("demon_strength");
	public static final GameRule<Strength> VILLAIN_STRENGTH = strength("villain_strength");
	public static final GameRule<Boolean> CAVERN_CREATURES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("cavern_creatures"));
	public static final GameRule<Strength> CAVERN_CREATURE_STRENGTH = strength("cavern_creature_strength");

	/** Whether beasts hunt people on their land, and hungry predators do. */
	public static final GameRule<Boolean> PROWLERS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("prowlers"));
	public static final GameRule<Strength> PROWLER_STRENGTH = strength("prowler_strength");

	/** Whether forgotten beasts and titans come for players in the caverns, and settle above ground. */
	public static final GameRule<Boolean> FORGOTTEN_BEASTS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("forgotten_beasts"));
	public static final GameRule<Strength> FORGOTTEN_BEAST_STRENGTH = strength("forgotten_beast_strength");

	/** Whether somebody keeps watch in tombs, vaults and other old places, and their traps work. */
	public static final GameRule<Boolean> DUNGEONS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("dungeons"));
	public static final GameRule<Strength> DUNGEON_STRENGTH = strength("dungeon_strength");

	/** Whether some people feed beasts in secret, at the cost of others. */
	public static final GameRule<Boolean> CULTS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("cults"));
	public static final GameRule<Strength> CULT_STRENGTH = strength("cult_strength");
	/** Whether ships can meet pirates. */
	public static final GameRule<Boolean> PIRATES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("pirates"));
	public static final GameRule<Strength> PIRATE_STRENGTH = strength("pirate_strength");

	/** Whether some enemies use special moves. */
	public static final GameRule<Boolean> SKILLED_FOES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("skilled_foes"));
	public static final GameRule<Strength> SKILLED_FOE_STRENGTH = strength("skilled_foe_strength");

	/** Whether a great threat rises in this world and grows. */
	public static final GameRule<Boolean> GREAT_THREAT = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("great_threat"));
	public static final GameRule<Strength> GREAT_THREAT_STRENGTH = strength("great_threat_strength");

	/** Whether evil lands have foul weather, clouds that turn the living, and dead who get up. */
	public static final GameRule<Boolean> CURSED_LANDS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("cursed_lands"));
	public static final GameRule<Strength> CURSED_LAND_STRENGTH = strength("cursed_land_strength");

	/** Whether a character who dies is gone, so that the player goes on as someone else. */
	public static final GameRule<Boolean> FINAL_DEATH = GameRuleBuilder.forBoolean(false).category(GameRuleCategory.PLAYER).buildAndRegister(id("final_death"));
	/** Whether alchemy can hurt those who try it, and bandits use it. */
	public static final GameRule<Boolean> ALCHEMY = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.PLAYER).buildAndRegister(id("risky_alchemy"));
	/** Whether raiders and patrols come with riders and war dogs. */
	public static final GameRule<Boolean> WAR_ANIMALS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("war_animals"));
	/** Whether trained animals go wild again without lessons. */
	public static final GameRule<Boolean> TRAINING_FADES = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC).buildAndRegister(id("training_fades"));

	/** Whether the legends tell players of what they never came across. */
	public static final GameRule<Boolean> OPEN_LEGENDS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.PLAYER).buildAndRegister(id("open_legends"));

	private WorldSettings() {
	}

	/** Called once when the mod starts. */
	public static void init() {
		SettingsPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(SettingsPayloads.Ask.TYPE, (ask, context) -> show(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(SettingsPayloads.Change.TYPE, (change, context) -> {
			change(context.player(), change.setting(), change.choice());
			show(context.player());
		});
	}

	private static void show(ServerPlayer player) {
		ServerPlayNetworking.send(player, new SettingsPayloads.Show(view(player)));
	}

	public static SettingsView view(ServerPlayer player) {
		GameRules rules = player.level().getGameRules();
		return new SettingsView(mayChange(player), Stream.of(Setting.values()).map(setting -> get(rules, setting)).toList(), rules.get(HistoryRules.SEASON_MINUTES));
	}

	/** Whoever's world it is can change it even without cheats. On a server, that takes the same rank as the command. */
	public static boolean mayChange(ServerPlayer player) {
		return player.level().getServer().isSingleplayerOwner(player.nameAndId()) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/**
	 * Does nothing if the player may not, or if there is no such choice.
	 *
	 * @param setting an ordinal, or {@link SettingsPayloads#ALL_DANGERS}
	 */
	public static void change(ServerPlayer player, int setting, int choice) {
		if (!mayChange(player) || setting < SettingsPayloads.ALL_DANGERS || setting >= Setting.values().length) {
			return;
		}
		boolean all = setting == SettingsPayloads.ALL_DANGERS;
		List<Setting> chosen = all ? Setting.withStrength() : List.of(Setting.values()[setting]);
		Setting first = chosen.getFirst();
		if (choice < 0 || choice >= first.choices().size()) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		GameRules rules = player.level().getGameRules();
		if (chosen.stream().allMatch(each -> get(rules, each) == choice)) {
			return;
		}
		chosen.forEach(each -> set(rules, each, choice, server));
		Component news = Component.literal(player.getGameProfile().name() + " set \"" + (all ? "All dangers" : first.title()) + "\" to \"" + first.choices().get(choice).label() + "\".")
			.withStyle(ChatFormatting.GRAY);
		server.getPlayerList().getPlayers().stream().filter(other -> other != player).forEach(other -> other.sendSystemMessage(news));
	}

	/** An index into the setting's choices. */
	public static int get(GameRules rules, Setting setting) {
		if (setting == Setting.SEASON) {
			return Setting.seasonChoice(rules.get(HistoryRules.SEASON_MINUTES));
		}
		boolean on = rules.get(switchOf(setting));
		return !on ? 0 : setting.hasStrength() ? 1 + rules.get(strengthOf(setting)).ordinal() : 1;
	}

	public static void set(GameRules rules, Setting setting, int choice, MinecraftServer server) {
		if (setting == Setting.SEASON) {
			rules.set(HistoryRules.SEASON_MINUTES, Setting.seasonMinutes(choice), server);
			return;
		}
		if (choice > 0 && setting.hasStrength()) {
			rules.set(strengthOf(setting), Strength.values()[choice - 1], server);
		}
		rules.set(switchOf(setting), choice > 0, server);
	}

	/** The rule that turns this on and off. */
	private static GameRule<Boolean> switchOf(Setting setting) {
		return switch (setting) {
			case RAIDS -> HistoryRules.RAIDS;
			case AMBUSHES -> TravelRules.AMBUSHES;
			case NIGHT_HUNTERS -> NIGHT_HUNTERS;
			case NIGHT_CREATURES -> NIGHT_CREATURES;
			case VAMPIRES -> HistoryRules.VAMPIRES;
			case WEREBEASTS -> HistoryRules.WEREBEASTS;
			case DEMONS -> UnderworldModule.DEMONS;
			case VILLAINS -> HistoryRules.VILLAINS;
			case CAVERNS -> CAVERN_CREATURES;
			case PROWLERS -> PROWLERS;
			case FORGOTTEN_BEASTS -> FORGOTTEN_BEASTS;
			case DUNGEONS -> DUNGEONS;
			case CULTS -> CULTS;
			case CURSED_LANDS -> CURSED_LANDS;
			case PIRATES -> PIRATES;
			case SKILLED_FOES -> SKILLED_FOES;
			case DOOM -> GREAT_THREAT;
			case INJURIES -> Injuries.INJURIES;
			case FINAL_DEATH -> FINAL_DEATH;
			case ALCHEMY -> ALCHEMY;
			case WAR_DAMAGE -> HistoryRules.CHANGE_SEEN_TOWNS;
			case WILD_LANDS -> HistoryRules.WILD_LANDS;
			case CARAVANS -> HistoryRules.CARAVANS;
			case SHORTAGES -> HistoryRules.SHORTAGES;
			case SEASONS -> HistoryRules.SEASONS;
			case FESTIVALS -> HistoryRules.FESTIVALS;
			case FAITHS -> HistoryRules.FAITHS;
			case NOBLES -> HistoryRules.NOBLES;
			case UNREST -> HistoryRules.UNREST;
			case STRANGE_MOODS -> HistoryRules.STRANGE_MOODS;
			case OVERHEARD -> Routines.OVERHEAR;
			case WAR_ANIMALS -> WAR_ANIMALS;
			case TRAINING_FADES -> TRAINING_FADES;
			case FAST_TRAVEL -> TravelRules.FAST_TRAVEL;
			case TRAVEL_UNSEEN -> TravelRules.TRAVEL_UNSEEN;
			case OPEN_LEGENDS -> OPEN_LEGENDS;
			case SEASON -> throw new IllegalArgumentException("A number, not a switch");
		};
	}

	private static GameRule<Strength> strengthOf(Setting setting) {
		return switch (setting) {
			case RAIDS -> RAID_STRENGTH;
			case AMBUSHES -> AMBUSH_STRENGTH;
			case NIGHT_HUNTERS -> NIGHT_HUNTER_STRENGTH;
			case NIGHT_CREATURES -> NIGHT_CREATURE_STRENGTH;
			case VAMPIRES -> VAMPIRE_STRENGTH;
			case WEREBEASTS -> WEREBEAST_STRENGTH;
			case DEMONS -> DEMON_STRENGTH;
			case VILLAINS -> VILLAIN_STRENGTH;
			case CAVERNS -> CAVERN_CREATURE_STRENGTH;
			case PROWLERS -> PROWLER_STRENGTH;
			case FORGOTTEN_BEASTS -> FORGOTTEN_BEAST_STRENGTH;
			case DUNGEONS -> DUNGEON_STRENGTH;
			case CULTS -> CULT_STRENGTH;
			case CURSED_LANDS -> CURSED_LAND_STRENGTH;
			case PIRATES -> PIRATE_STRENGTH;
			case SKILLED_FOES -> SKILLED_FOE_STRENGTH;
			case DOOM -> GREAT_THREAT_STRENGTH;
			default -> throw new IllegalArgumentException(setting + " has no strength");
		};
	}

	private static GameRule<Strength> strength(String name) {
		return GameRuleBuilder.forEnum(Strength.USUAL).category(GameRuleCategory.MISC).buildAndRegister(id(name));
	}

	private static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}
}
