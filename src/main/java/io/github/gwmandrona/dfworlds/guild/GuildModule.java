package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.RealmPayloads;
import java.util.*;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

/** Guilds of alchemists, smiths, hunters and thieves: who belongs to them, what they ask for and what they teach. */
public final class GuildModule {
	/** For opening the locks of others. */
	public static final Item TOOLS = register("thieves_tools", Item::new, new Item.Properties().durability(24));
	/** Something small and precious that belonged to somebody. */
	public static final Item VALUABLE = register("valuable", ValuableItem::new, new Item.Properties().stacksTo(1));
	/** The book in which a guild keeps what it knows. */
	public static final Item LEDGER = register("guild_ledger", LedgerItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	private GuildModule() {}

	static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
	}

	/** Has to come before anything asks for an item of the mod. */
	public static void initItems() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("loot"), ValuableItem.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("ledger"), LedgerItem.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("made_by"), GuildWork.MADE_BY);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(TOOLS));
	}

	public static void init() {
		LockPayloads.init();
		Thievery.init();
		GuildCommands.init();
		ServerPlayNetworking.registerGlobalReceiver(RealmPayloads.AskGuilds.TYPE, (ask, context) -> {
			ServerPlayer player = context.player();
			if (!CreatureModule.isDfLevel(player.level())) return;
			if (!ask.action().isEmpty()) GuildPage.act(player, ask.action());
			ServerPlayNetworking.send(player, new RealmPayloads.ShowGuilds(GuildPage.view(player)));
		});
	}

	// --- The guilds of the world ---------------------------------------------------------------------------------------------

	/** Null if there is no such guild in this world. */
	static Chapter chapter(ServerLevel level, int guild) { return StoryModule.guilds(level).stream().filter(c -> c.guild().id() == guild).findFirst().orElse(null); }

	/** The guild of this craft that has a house in a town, or null. */
	public static Chapter chapterAt(ServerLevel level, int site, Craft craft) {
		return StoryModule.guilds(level).stream().filter(c -> c.guild().craft() == craft && c.houses().contains(site)).findFirst().orElse(null);
	}

	/** The house of a craft in a town, if it stands already. */
	public static Optional<StoryLevel.PlacedPlot> houseAt(StoryLevel story, int site, Craft craft) {
		return story.plotsOf(site).stream().filter(p -> p.plot().use() == TownPlan.Use.GUILD && p.plot().look() != null && p.plot().look().kind() == craft.house()).findFirst();
	}

	public static BlockPos keeperSpot(StoryLevel.PlacedPlot house) { return house.at(0, 1, -house.plot().depth() / 2 + 3); }
	static BlockPos chestOf(StoryLevel.PlacedPlot house) { return house.at(0, 1, -house.plot().depth() / 2 + 2); }

	/** False for a guild of thieves that somebody has not heard of. */
	public static boolean knows(ServerPlayer player, Chapter chapter) { return !chapter.guild().craft().isSecret() || GuildData.of(player).knowsDen(chapter.guild().id()) || chapter.hero().equals(Legends.nameOf(player)); }

	static String townName(ServerLevel level, int site) { return StoryModule.storyOf(level).map(story -> Names.title(story.history().siteName(site))).orElse("a far place"); }

	/** Such as "the Guild of Embers", or a word for one that is gone. */
	static String nameOf(ServerLevel level, int guild) {
		Chapter chapter = chapter(level, guild);
		return chapter == null ? "another guild" : chapter.guild().name();
	}

	/** World tiles from one town to another. */
	static int distance(ServerLevel level, int from, int to) {
		StoryLevel story = StoryModule.storyOf(level).orElse(null);
		if (story == null) return 0;
		return story.history().site(from).flatMap(a -> story.history().site(to).map(b -> Math.max(Math.abs(a.coord().x() - b.coord().x()), Math.abs(a.coord().y() - b.coord().y())))).orElse(0);
	}

	// --- For others ----------------------------------------------------------------------------------------------------------

	/** Whoever leads a guild and lives in this town, if somebody does whom the player may ask about it. */
	public static Chapter ledBy(ServerPlayer player, int figure) {
		return StoryModule.guilds(player.level()).stream().filter(c -> c.stands() && c.master() == figure && c.hero().isEmpty() && knows(player, c)).findFirst().orElse(null);
	}

	/** Nothing should happen by chance to a town while a player has something to do there for a guild. */
	public static void shield(ServerLevel level, Set<Integer> sites, Set<Integer> figures) {
		GuildData.of(level).all().forEach(member -> member.tasks().forEach(task -> {
			sites.add(task.site());
			if (task.target() >= 0) sites.add(task.target());
		}));
	}

	/** A new character of the same player belongs to nobody. */
	public static void forget(ServerPlayer player) {
		for (GuildData.Place place : GuildData.of(player).places()) {
			Chapter chapter = chapter(player.level(), place.guild());
			if (chapter != null && chapter.hero().equals(Legends.nameOf(player))) StoryModule.order(player, GuildOrder.of(GuildOrder.Kind.RESIGN, place.guild()));
		}
		GuildData.of(player.level()).forget(player.getUUID());
	}

	/** For the journal: what the player promised to do. */
	public static List<AdventurerView.Promise> promises(ServerPlayer player, StoryLevel story) {
		return GuildData.of(player).tasks().stream().map(task -> {
			boolean ready = GuildWork.isReady(player, task);
			int to = task.target() >= 0 && !ready || task.kind() == GuildTask.Kind.LETTER ? task.target() : task.site();
			String direction = story.place(to).map(p -> Compass.describe(p.centerX() - player.getBlockX(), p.centerZ() - player.getBlockZ())).orElse("");
			return new AdventurerView.Promise(GuildWork.heading(player.level(), task), Names.sentences(nameOf(player.level(), task.guild())), townName(player.level(), task.site()), GuildWork.words(player.level(), task),
				ready ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, to, direction);
		}).toList();
	}

	/** Where the work for a guild leads a player now, by what to call it. */
	public static Map<String, BlockPos> goals(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		Map<String, BlockPos> goals = new LinkedHashMap<>();
		if (story == null) return goals;
		for (GuildTask task : GuildData.of(player).tasks()) {
			boolean ready = GuildWork.isReady(player, task);
			// What has to be made or hunted can be found anywhere.
			if (!ready && task.target() < 0) continue;
			int to = ready && task.kind() != GuildTask.Kind.LETTER ? task.site() : task.target();
			Chapter chapter = chapter(player.level(), task.guild());
			StoryLevel.PlacedSite place = story.place(to).orElse(null);
			if (chapter == null || place == null) continue;
			Craft craft = task.kind() == GuildTask.Kind.LEDGER && !ready && chapter(player.level(), chapter.guild().rival()) != null ? chapter(player.level(), chapter.guild().rival()).guild().craft() : chapter.guild().craft();
			boolean wholeTown = task.kind() == GuildTask.Kind.LOOT && !ready;
			goals.put(GuildWork.heading(player.level(), task), wholeTown ? new BlockPos(place.centerX(), place.gateY(), place.centerZ())
				: houseAt(story, to, craft).map(GuildModule::keeperSpot).orElse(new BlockPos(place.centerX(), place.gateY(), place.centerZ())));
		}
		return goals;
	}

	/** For the journal: the guilds in a town that the player has been to. */
	public static List<String> describe(ServerPlayer player, int site) {
		List<String> lines = new ArrayList<>();
		for (Craft craft : Craft.values()) {
			Chapter chapter = chapterAt(player.level(), site, craft);
			if (chapter != null && knows(player, chapter)) lines.add(chapter.guild().title() + " has a house here. It is a guild of " + craft.title() + ".");
		}
		return lines;
	}

	// --- News ----------------------------------------------------------------------------------------------------------------

	static void tell(ServerPlayer player, String words) { player.sendSystemMessage(Component.literal(words).withStyle(ChatFormatting.GOLD)); }

	/** Somebody learned one of a guild's secrets. */
	static boolean teach(ServerPlayer player, Secret secret, Guild from) {
		if (!GuildData.change(player, m -> m.learn(secret, from))) return false;
		player.sendSystemMessage(Component.literal("Secret learned: " + secret.title() + ". ").withStyle(ChatFormatting.GOLD).append(Component.literal(secret.effect()).withStyle(ChatFormatting.WHITE)));
		player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.2F);
		Progress.did(player, Milestone.KNOWS_SECRET);
		return true;
	}
}
