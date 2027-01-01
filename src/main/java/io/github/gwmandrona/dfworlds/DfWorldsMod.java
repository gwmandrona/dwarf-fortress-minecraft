package io.github.gwmandrona.dfworlds;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.cavern.CavernModule;
import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.coin.CoinModule;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.embark.EmbarkModule;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.faith.FaithModule;
import io.github.gwmandrona.dfworlds.fighting.Fighting;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import io.github.gwmandrona.dfworlds.guild.GuildModule;
import io.github.gwmandrona.dfworlds.hunt.Hunt;
import io.github.gwmandrona.dfworlds.husbandry.HusbandryModule;
import io.github.gwmandrona.dfworlds.injury.Injuries;
import io.github.gwmandrona.dfworlds.machine.MachineModule;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.rune.Runes;
import io.github.gwmandrona.dfworlds.season.Seasons;
import io.github.gwmandrona.dfworlds.ship.ShipModule;
import io.github.gwmandrona.dfworlds.smithing.SmithingModule;
import io.github.gwmandrona.dfworlds.society.SocietyModule;
import io.github.gwmandrona.dfworlds.sound.SoundModule;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.TerrainModule;
import io.github.gwmandrona.dfworlds.trade.TradingModule;
import io.github.gwmandrona.dfworlds.travel.TravelModule;
import io.github.gwmandrona.dfworlds.ui.InterfaceModule;
import io.github.gwmandrona.dfworlds.underworld.UnderworldModule;
import io.github.gwmandrona.dfworlds.wilds.Game;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.UncheckedIOException;

public class DfWorldsMod implements ModInitializer {
	public static final String MOD_ID = "dfworlds";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static ExportLibrary library;
	private static String startingWorld;

	/** All the exports the player has put in the dfworlds folder, plus the worlds that come with the mod. */
	public static synchronized ExportLibrary library() {
		if (library == null) {
			library = new ExportLibrary(FabricLoader.getInstance().getGameDir().resolve(MOD_ID));
		}
		return library;
	}

	/** The world to use when nothing names one: the newest export, or the first world of the mod if there is none. */
	public static DfWorld world() {
		return library().load(startingWorld == null ? library().defaultName() : startingWorld);
	}

	/** The export that new games are made from unless the player picks another. */
	public static String startingWorld() {
		return startingWorld == null ? library().playableName() : startingWorld;
	}

	/** For tests, which count on the people and places of one world. */
	public static void startIn(String export) {
		startingWorld = export;
	}

	@Override
	public void onInitialize() {
		library().createFolder();
		LOGGER.info("Dwarf Fortress exports found: {}", library().names());

		CavernModule.initBlocks();
		HusbandryModule.initBlocks();
		MachineModule.initBlocks();
		ShipModule.initBlocks();
		SmithingModule.init();
		CoinModule.initItems();
		CursedLands.initItems();
		Alchemy.initItems();
		Fighting.initItems();
		Hunt.initItems();
		Runes.initItems();
		GuildModule.initItems();
		DoomModule.initItems();
		Cookery.initItems();
		TerrainModule.init();
		CreatureModule.init();
		Injuries.init();
		FaithModule.init();
		Landscape.init();
		Game.init();
		Seasons.init();
		CursedLands.init();
		StoryModule.init();
		TradingModule.init();
		CivicModule.init();
		SocietyModule.init();
		Affliction.init();
		InterfaceModule.init();
		EmbarkModule.init();
		GuideBook.init();
		TravelModule.init();
		UnderworldModule.init();
		CavernModule.init();
		HusbandryModule.init();
		MachineModule.init();
		ShipModule.init();
		SoundModule.init();
		CoinModule.init();
		Alchemy.init();
		Fighting.init();
		Hunt.init();
		Runes.init();
		GuildModule.init();
		DoomModule.init();
		Cookery.init();
		WorldSettings.init();

		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("dfworld").executes(context -> {
				try {
					String summary = world().summary();
					context.getSource().sendSuccess(() -> Component.literal(summary), false);
					return 1;
				} catch (UncheckedIOException e) {
					LOGGER.error("Could not load the Dwarf Fortress world", e);
					context.getSource().sendFailure(Component.literal(e.getMessage()));
					return 0;
				}
			})));
	}
}
