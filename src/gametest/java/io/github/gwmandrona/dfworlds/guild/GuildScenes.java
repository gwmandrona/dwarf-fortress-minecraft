package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.alchemy.AlchemyScenes;
import io.github.gwmandrona.dfworlds.alchemy.Form;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.civic.GuildKeepers;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.hunt.Hunt;
import io.github.gwmandrona.dfworlds.hunt.Part;
import io.github.gwmandrona.dfworlds.smithing.Quality;
import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Finds houses of guilds and does what they ask for, for the tests of the server and of the client. */
public final class GuildScenes {
	private GuildScenes() {}

	/** Towns above ground where a guild of this craft has people, and not with goblins, the smallest first. */
	public static List<Integer> towns(ServerLevel level, Craft craft) {
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		return StoryModule.guilds(level).stream().filter(c -> c.guild().craft() == craft).flatMap(c -> c.houses().stream()).map(site -> story.place(site).orElseThrow())
			.filter(p -> !p.plan().underground() && !p.site().type().contains("dark")).sorted(Comparator.comparingInt((StoryLevel.PlacedSite p) -> p.plan().radius())).map(p -> p.site().id()).toList();
	}

	public static int town(ServerLevel level, Craft craft) { return towns(level, craft).getFirst(); }

	public static BlockPos middle(ServerLevel level, int site) {
		StoryLevel.PlacedSite place = StoryModule.storyOf(level).orElseThrow().place(site).orElseThrow();
		return new BlockPos(place.centerX(), place.gateY() + 1, place.centerZ());
	}

	/** Keeps the land around awake, or lets it go. */
	public static void hold(ServerLevel level, BlockPos middle, int chunks, boolean held) {
		ChunkPos.rangeClosed(ChunkPos.containing(middle), chunks).forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), held));
	}

	public static void put(ServerPlayer player, BlockPos at, float yaw, float pitch) { player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), yaw, pitch, true); }

	public static Optional<StoryLevel.PlacedPlot> house(ServerLevel level, int site, Craft craft) { return GuildModule.houseAt(StoryModule.storyOf(level).orElseThrow(), site, craft); }

	/** Every block of a town, by where it is. */
	public static Map<Long, BlockState> remember(ServerLevel level, int site) {
		Map<Long, BlockState> blocks = new HashMap<>();
		forEach(level, site, pos -> blocks.put(pos.asLong(), level.getBlockState(pos)));
		return blocks;
	}

	/** Puts back what is different now. */
	public static void restore(ServerLevel level, Map<Long, BlockState> blocks) {
		blocks.forEach((at, was) -> {
			BlockPos pos = BlockPos.of(at);
			if (!level.getBlockState(pos).equals(was)) level.setBlock(pos, was, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
		});
	}

	private static void forEach(ServerLevel level, int site, Consumer<BlockPos> what) {
		BlockPos middle = middle(level, site);
		int reach = StoryModule.storyOf(level).orElseThrow().place(site).orElseThrow().plan().radius() + 48;
		for (BlockPos pos : BlockPos.betweenClosed(middle.offset(-reach, -24, -reach), middle.offset(reach, 40, reach))) what.accept(pos);
	}

	/** Finishes the house if they have a place for it. Call it until it is true. */
	public static boolean build(ServerLevel level, int site, Craft craft) {
		if (house(level, site, craft).isPresent()) return true;
		if (level.getGameTime() % 20 == 0) StoryModule.buildAll(level, site);
		return false;
	}

	public static Optional<Villager> keeper(ServerLevel level, BlockPos near, Craft craft) {
		return level.getEntitiesOfClass(Villager.class, new AABB(near).inflate(200, 100, 200), v -> GuildKeepers.craftOf(v) == craft).stream().findFirst();
	}

	public static Chapter chapter(ServerPlayer player, int site, Craft craft) { return GuildModule.chapterAt(player.level(), site, craft); }

	/** Says something to the keeper, and gives the answer or null. */
	public static String say(ServerPlayer player, int site, Craft craft, String id) {
		var answer = GuildTalk.answer(player, chapter(player, site, craft), site, GuildTalk.REPLY + id);
		return answer == null ? null : answer.words();
	}

	public static Set<String> replies(ServerPlayer player, int site, Craft craft) {
		return GuildTalk.usual(player, chapter(player, site, craft), site).stream().map(r -> r.id().substring(GuildTalk.REPLY.length())).collect(java.util.stream.Collectors.toSet());
	}

	/** Puts what a task asks for into the hands of a player. */
	public static void fetch(ServerPlayer player, GuildTask task) {
		ItemStack stack = switch (task.kind()) {
			case BREW -> AlchemyScenes.brew(Form.DRAUGHT, task.what().isEmpty() ? Virtue.values()[0] : Virtue.valueOf(task.what()), Math.max(1, task.count()));
			case FORGE -> {
				Item item = task.what().startsWith("*") ? BuiltInRegistries.ITEM.stream().filter(i -> BuiltInRegistries.ITEM.getKey(i).toString().endsWith(task.what().substring(1))).findFirst().orElseThrow()
					: BuiltInRegistries.ITEM.getValue(Identifier.parse(task.what()));
				ItemStack made = Workmanship.mark(new ItemStack(item), Quality.values()[task.count()], Legends.nameOf(player));
				GuildWork.made(player, made);
				yield made;
			}
			case PART -> new ItemStack(Hunt.item(Part.valueOf(task.what())), task.count());
			case SUPPLY -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(task.what())), task.count());
			case LOOT -> loot(Math.max(5, task.count()), task.target());
			case LEDGER -> LedgerItem.of(GuildModule.chapter(player.level(), GuildModule.chapter(player.level(), task.guild()).guild().rival()).guild());
			case LETTER -> ItemStack.EMPTY;
		};
		player.getInventory().add(stack);
	}

	public static ItemStack loot(int worth, int site) { return ValuableItem.stack(new Valuable("silver ring", Valuable.Shape.JEWEL, worth), site, "a town"); }

	/** Makes somebody a member of the guild in this town. */
	public static void join(ServerPlayer player, int site, Craft craft, GuildRank rank) {
		Guild guild = chapter(player, site, craft).guild();
		GuildData.change(player, m -> {
			m.put(new GuildData.Place(guild.id(), rank, rank.honor(guild.temper())));
			return craft.isSecret() && m.showDen(guild.id());
		});
	}

	public static void learn(ServerPlayer player, Secret secret, Guild from) {
		GuildData.change(player, m -> m.learn(secret, from));
	}

	/** Pushes one wrong pin, and then the right ones until the lock opens or something stops them. @return whether it opened */
	public static boolean work(ServerPlayer player) {
		int before = count(player);
		if (Thievery.next(player) >= 0) Thievery.push(player, (Thievery.next(player) + 1) % Tumblers.FEWEST);
		while (Thievery.next(player) >= 0) Thievery.push(player, Thievery.next(player));
		return count(player) > before;
	}

	/** The pin that has to go up next. */
	public static int next(ServerPlayer player) { return Thievery.next(player); }

	/** Pieces that were behind locks. */
	public static int count(ServerPlayer player) {
		int count = 0;
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) if (player.getInventory().getItem(slot).has(ValuableItem.TYPE) || player.getInventory().getItem(slot).has(LedgerItem.TYPE)) count++;
		return count;
	}

	public static void broke(ServerPlayer player) {
		player.getInventory().clearContent();
		Money.take(player, Money.of(player));
	}

	public static BlockPos chest(StoryLevel.PlacedPlot house) { return GuildModule.chestOf(house); }
	public static BlockPos post(StoryLevel.PlacedPlot house) { return GuildModule.keeperSpot(house); }
}
