package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.scar.Battle;
import io.github.gwmandrona.dfworlds.scar.Mourning;
import io.github.gwmandrona.dfworlds.scar.Remembrance;
import io.github.gwmandrona.dfworlds.scar.Scar;
import io.github.gwmandrona.dfworlds.scar.ScarPlan;
import io.github.gwmandrona.dfworlds.society.Kin;
import io.github.gwmandrona.dfworlds.society.Society;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.HudWatch;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Old battlefields and the tracks of beasts: finding them, reading them, hearing of them, and bringing the dead home. */
final class Bygones {
	private static final String REPLY = "bygone.", TELL = REPLY + "tell", SEEK = REPLY + "seek.";
	private static final String BONES = "dfworlds_bones";
	/** What is not there yet appears when a player is this near, but not before their eyes. */
	private static final int NEAR = 112, IN_SIGHT = 48;
	private static final int THANKS = 25, STANDING = 5, RESPECT = 1;
	/** Of all days on which someone makes small talk, one in so many they tell of what they lived through. */
	private static final int SELDOM = 3;

	private final LivingWorld living;
	private final ServerLevel level;
	private final ScarData data;
	/** Where each player was at the last check, so that a title shows once per visit. */
	private final Map<UUID, Integer> last = new HashMap<>();
	/** How much someone has told a player. Not worth saving. */
	private final Map<String, Integer> told = new HashMap<>();

	Bygones(LivingWorld living, ServerLevel level) {
		this.living = living;
		this.level = level;
		data = ScarData.of(level);
	}

	private StoryLevel story() { return living.story(); }

	// --- The land ----------------------------------------------------------------------------------------------------

	/** Once a second for each player. */
	void check(ServerPlayer player) {
		int x = player.getBlockX(), z = player.getBlockZ(), here = -1;
		for (Scar scar : story().scars()) {
			int far = Math.max(Math.abs(scar.x() - x), Math.abs(scar.z() - z));
			if (far > NEAR) continue;
			if (!data.isSettled(scar.id())) settle(scar, false);
			if (scar.contains(x, z) && data.isSettled(scar.id()) && data.isThere(scar.id())) {
				here = scar.id();
				if (!Integer.valueOf(here).equals(last.get(player.getUUID()))) arrive(player, scar);
			}
		}
		last.put(player.getUUID(), here);
	}

	private void arrive(ServerPlayer player, Scar scar) {
		Remembrance memory = story().remembrance();
		String title = memory.title(scar), about = memory.subtitle(scar);
		if (!HudWatch.announce(player, title, about)) {
			player.sendSystemMessage(Component.literal(title).withStyle(ChatFormatting.GOLD));
			player.sendSystemMessage(Component.literal(about).withStyle(ChatFormatting.GRAY));
		}
		mark(player, scar);
		scar.battles().forEach(b -> learn(player, b.id()));
	}

	private void learn(ServerPlayer player, int event) {
		StoryData known = StoryData.of(level);
		if (event >= 0 && known.journal(player.getUUID()).knownEvents().add(event)) known.setDirty();
	}

	/** Puts it on their map, unless it was there before. */
	private void mark(ServerPlayer player, Scar scar) {
		if (!data.of(player.getUUID()).known().add(scar.id())) return;
		data.setDirty();
		MapMarkers.of(level).save(player.getUUID(), new MapMarker(MapMarker.NEW, story().remembrance().title(scar), scar.x(), story().ground().at(scar.x(), scar.z()) + 1, scar.z(),
			scar.isBattle() ? MapMarker.Color.WHITE : MapMarker.Color.RED, false));
	}

	/**
	 * Sees to it that everything is there that belongs there. In new land it is. Land from before, or a battle that is younger than the land,
	 * gets what there is room for, and nothing that a player or a town put there is touched.
	 *
	 * @param now also right before a player's eyes
	 * @return false if it has to wait
	 */
	boolean settle(Scar scar, boolean now) {
		for (int x = scar.x() - Scar.LENGTH >> 4; x <= scar.x() + Scar.LENGTH >> 4; x++) {
			for (int z = scar.z() - Scar.LENGTH >> 4; z <= scar.z() + Scar.LENGTH >> 4; z++) if (!level.getChunkSource().hasChunk(x, z)) return false;
		}
		Battleground ground = story().ground(scar);
		List<Battleground.Placed> missing = ground.pieces().stream().filter(p -> !isThere(p)).toList();
		if (!missing.isEmpty() && !now && level.players().stream().anyMatch(p -> Math.max(Math.abs(p.getX() - scar.x()), Math.abs(p.getZ() - scar.z())) < IN_SIGHT)) return false;
		int there = ground.pieces().size() - missing.size();
		for (Battleground.Placed placed : missing) {
			if (!hasRoom(placed)) continue;
			lay(placed.blocks());
			there++;
		}
		data.settle(scar.id(), there * 3 >= ground.pieces().size() && there > 0);
		return true;
	}

	private void lay(Map<BlockPos, BlockState> blocks) {
		int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
		// What grows on the ground goes first, or it would be left hanging.
		blocks.forEach((pos, state) -> {
			if (!level.getBlockState(pos.above()).isAir() && !blocks.containsKey(pos.above()) && Doorsteps.isNatural(level.getBlockState(pos.above())) && level.getBlockState(pos.above()).canBeReplaced())
				level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), flags);
		});
		blocks.forEach((pos, state) -> level.setBlock(pos, state, flags));
	}

	/** Judged by what stands above the ground, because most of the ground looks like any other. */
	private boolean isThere(Battleground.Placed placed) {
		int all = 0, right = 0;
		boolean flat = placed.piece().sort() == ScarPlan.Sort.TRACK && placed.blocks().keySet().stream().noneMatch(p -> isAbove(placed, p));
		for (Map.Entry<BlockPos, BlockState> block : placed.blocks().entrySet()) {
			if (block.getValue().isAir() || !flat && !isAbove(placed, block.getKey())) continue;
			all++;
			if (level.getBlockState(block.getKey()).is(block.getValue().getBlock())) right++;
		}
		return right * 2 > all;
	}

	private boolean isAbove(Battleground.Placed placed, BlockPos pos) {
		return pos.getY() > (placed.piece().follows() ? story().ground().at(pos.getX(), pos.getZ()) : placed.at().getY());
	}

	private boolean hasRoom(Battleground.Placed placed) {
		return placed.blocks().keySet().stream().allMatch(pos -> {
			BlockState state = level.getBlockState(pos);
			return level.getBlockEntity(pos) == null && (state.isAir() || Doorsteps.isNatural(state) || state.is(BlockTags.LEAVES)) && !story().isBuilt(pos) && !story().isStreet(pos, 0);
		});
	}

	// --- Reading and digging -----------------------------------------------------------------------------------------

	/** What a player finds out about the block they use with an empty hand, or with a shovel. False if it is nothing of this kind. */
	boolean read(ServerPlayer player, BlockPos pos) {
		ItemStack held = player.getMainHandItem();
		boolean shovel = held.is(ItemTags.SHOVELS);
		if (!held.isEmpty() && !shovel) return false;
		for (Scar scar : story().scarsIn(pos.getX() >> 4, pos.getZ() >> 4)) {
			if (!data.isThere(scar.id())) continue;
			Battleground.Placed placed = story().ground(scar).at(pos).orElse(null);
			if (placed == null) continue;
			int who = Battleground.isUnburied(placed.piece()) ? placed.piece().who() : -1;
			if (who >= 0 && data.isLifted(who)) {
				if (!level.getBlockState(pos).is(Blocks.MOSSY_COBBLESTONE) && !level.getBlockState(pos).is(Blocks.MOSSY_COBBLESTONE_SLAB)) continue;
				readCairn(player, who, shovel);
				return true;
			}
			// Somebody may have built something else here since.
			if (!level.getBlockState(pos).is(placed.blocks().get(pos).getBlock())) continue;
			if (shovel) {
				if (who < 0) return false;
				lift(player, scar, placed, who);
				return true;
			}
			List<String> lines = new ArrayList<>(story().remembrance().read(scar, placed.piece()));
			player.sendSystemMessage(Component.literal(lines.removeFirst()).withStyle(ChatFormatting.GOLD));
			lines.forEach(line -> player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.ITALIC)));
			if (placed.piece().who() >= 0) {
				waiting(placed.piece().who()).ifPresent(line -> player.sendSystemMessage(Component.literal(line).withStyle(ChatFormatting.GRAY)));
				if (who >= 0) player.sendSystemMessage(Component.literal("A shovel would free what is left.").withStyle(ChatFormatting.DARK_GRAY));
			}
			return true;
		}
		return false;
	}

	/** Those who would open the door to someone with news of the dead. Whoever hides stays hidden. */
	private List<HistoricalFigure> mourners(int dead) {
		return Mourning.of(story().world(), dead).stream().filter(f -> !Curses.isVampire(f) && !Curses.isHiding(f) && !Curses.isMask(f) && !Beasts.isBeast(f) && home(f) != null).toList();
	}

	private Site home(HistoricalFigure figure) { return story().history().homeOf(figure).orElse(null); }

	/** Such as "Their daughter, Urist Hammerfell, lives in Boatmurdered.". */
	private Optional<String> waiting(int dead) {
		DfWorld world = story().world();
		return mourners(dead).stream().findFirst().map(f -> Names.sentences(Kin.whose(world.figure(dead)) + " " + Mourning.relation(world, world.figure(dead), f) + ", " + Names.within(f.name()) + ", lives in "
			+ story().history().siteName(home(f).id()) + "."));
	}

	private void lift(ServerPlayer player, Scar scar, Battleground.Placed placed, int who) {
		int flags = Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS;
		BlockState earth = level.getBlockState(placed.at().below());
		placed.blocks().forEach((pos, state) -> {
			if (state.isAir() || !level.getBlockState(pos).is(state.getBlock())) return;
			level.setBlock(pos, pos.getY() > placed.at().getY() ? Blocks.AIR.defaultBlockState() : Doorsteps.isNatural(earth) && !earth.canBeReplaced() ? earth : Blocks.DIRT.defaultBlockState(), flags);
		});
		level.setBlock(placed.at(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), flags);
		level.setBlock(placed.at().above(), Blocks.MOSSY_COBBLESTONE_SLAB.defaultBlockState(), flags);
		level.playSound(null, placed.at(), SoundEvents.SHOVEL_FLATTEN, SoundSource.PLAYERS, 1, 0.8F);
		data.lift(who);
		player.giveExperiencePoints(3);
		Battle battle = placed.piece().battle();
		if (battle != null) {
			boolean attacker = battle.fallen().stream().anyMatch(f -> f.figure() == who && f.attacker());
			Standing.earn(player, Standing.peopleOf(level, attacker ? battle.attacker() : battle.defender()), RESPECT);
		}
		if (mourners(who).isEmpty()) {
			data.bringHome(who);
			player.sendSystemMessage(Component.literal("You lay " + story().history().figureName(who) + " to rest under a few stones. Nobody is left who waits for them.").withStyle(ChatFormatting.GRAY));
		} else {
			hand(player, who);
		}
	}

	private void hand(ServerPlayer player, int who) {
		ItemStack bones = bones(who);
		if (!player.addItem(bones)) player.spawnAtLocation(level, bones);
		waiting(who).ifPresent(line -> player.sendSystemMessage(Component.literal("You take what is left of " + story().history().figureName(who) + " with you. " + line).withStyle(ChatFormatting.GRAY)));
		ScarData.Search search = data.of(player.getUUID());
		if (search.sought().containsKey(who)) goHome(player, search, who);
	}

	/** Bones that were lost can be found again, as long as nobody has brought them home. */
	private void readCairn(ServerPlayer player, int who, boolean shovel) {
		boolean gone = data.isHome(who);
		player.sendSystemMessage(Component.literal(Names.title(story().world().figure(who).name())).withStyle(ChatFormatting.GOLD));
		if (!gone && shovel && !carries(player, who)) hand(player, who);
		else player.sendSystemMessage(Component.literal(gone ? "Lay here once, and has found rest." : "Lay here, and is on the way home.").withStyle(ChatFormatting.ITALIC));
	}

	private ItemStack bones(int who) {
		HistoricalFigure dead = story().world().figure(who);
		ItemStack stack = new ItemStack(Items.BONE);
		stack.set(DataComponents.CUSTOM_NAME, Component.literal("Bones of " + Names.title(dead.name())).withStyle(ChatFormatting.GOLD));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		List<Component> lore = new ArrayList<>();
		story().remembrance().restsAt(who).ifPresent(scar -> lore.add(Component.literal("Found at " + Names.within(story().remembrance().title(scar)))));
		waiting(who).ifPresent(line -> lore.add(Component.literal(line)));
		stack.set(DataComponents.LORE, new ItemLore(lore));
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(BONES, who));
		return stack;
	}

	/** Whose bones these are, or -1. */
	static int bonesOf(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(BONES, -1); }

	private static boolean carries(ServerPlayer player, int who) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) if (bonesOf(player.getInventory().getItem(slot)) == who) return true;
		return false;
	}

	// --- Talk --------------------------------------------------------------------------------------------------------

	/** Thanks from someone whose dead the player brings. */
	Optional<String> claim(ServerPlayer player, HistoricalFigure speaker, int site) {
		DfWorld world = story().world();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			HistoricalFigure dead = world.figure(bonesOf(stack));
			if (dead == null || !Mourning.closeTo(world, speaker).contains(dead) && !Mourning.closeTo(world, dead).contains(speaker)) continue;
			stack.shrink(1);
			ScarData.Search search = data.of(player.getUUID());
			boolean asked = search.sought().containsKey(dead.id());
			forget(player, search, dead.id());
			String word = Mourning.relation(world, speaker, dead), them = Kin.word(dead, "her", "him", "them");
			if (data.isHome(dead.id())) return Optional.of("My " + word + " is home already. Leave the dead alone.");
			data.bringHome(dead.id());
			StoryData.of(level).add(new Deed(Deed.Kind.BROUGHT_HOME, dead.id(), site, story().year(), Legends.nameOf(player)));
			Society.befriend(player, speaker.id(), THANKS, "You brought my " + word + " home.");
			Society.feel(level, speaker.id(), "bones:" + dead.id(), "My " + word + " is home at last.", 30, 8);
			Standing.earn(player, Standing.peopleOf(level, story().history().site(site).map(s -> s.ownerId() >= 0 ? s.ownerId() : s.civId()).orElse(-1)), STANDING);
			if (asked) EverydaySkills.keptPromise(player);
			player.giveExperiencePoints(40);
			Money.give(player, Coins.silver(asked ? Prices.BONES_ASKED : Prices.BONES));
			int years = story().year() - Math.max(0, dead.deathYear());
			return Optional.of((asked ? "You found " + them + "." : "Is that... my " + word + "?") + (dead.deathYear() >= 0 && years > 1 ? " After " + years + " years." : "")
				+ " I can bury " + them + " beside our own now. Take this. It is not enough, and I know it.");
		}
		return Optional.empty();
	}

	/** Those of someone's family who still lie where they fell. */
	private List<HistoricalFigure> missing(HistoricalFigure speaker) {
		Remembrance memory = story().remembrance();
		return Mourning.closeTo(story().world(), speaker).stream().filter(d -> !d.isAlive() && !data.isLifted(d.id()))
			.filter(d -> memory.restsAt(d.id()).filter(s -> data.isThere(s.id()) && story().ground(s).remainsOf(d.id()).isPresent()).isPresent()).toList();
	}

	/** What a player can ask or promise when someone talks about themselves. */
	List<TalkView.Reply> replies(ServerPlayer player, HistoricalFigure speaker) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!story().remembrance().of(speaker).isEmpty()) replies.add(new TalkView.Reply(TELL, told.containsKey(key(player, speaker)) ? "What else have you lived through?" : "What have you lived through?"));
		// They have to say first who is missing.
		if (told.containsKey(key(player, speaker))) {
			missing(speaker).stream().filter(d -> !data.of(player.getUUID()).sought().containsKey(d.id())).findFirst()
				.ifPresent(d -> replies.add(new TalkView.Reply(SEEK + d.id(), "I will look for your " + Mourning.relation(story().world(), speaker, d) + ".")));
		}
		return replies;
	}

	private static String key(ServerPlayer player, HistoricalFigure speaker) { return player.getUUID() + "/" + speaker.id(); }

	/** Null if it is about something else. */
	String answer(ServerPlayer player, HistoricalFigure speaker, String reply) {
		if (reply.equals(TELL)) return testify(player, speaker).orElse("Nothing that you would want to hear.");
		if (!reply.startsWith(SEEK)) return null;
		HistoricalFigure dead = missing(speaker).stream().filter(d -> reply.equals(SEEK + d.id())).findFirst().orElse(null);
		if (dead == null) return "It is too late for that.";
		Scar scar = story().remembrance().restsAt(dead.id()).orElseThrow();
		ScarData.Search search = data.of(player.getUUID());
		search.sought().put(dead.id(), speaker.id());
		follow(player, search, dead, scar.x(), scar.z());
		data.setDirty();
		String them = Kin.word(dead, "her", "him", "them");
		return "Would you? " + Names.sentences(story().remembrance().title(scar)) + ": it is " + Compass.describe(scar.x() - player.getBlockX(), scar.z() - player.getBlockZ())
			+ ". Many lie there. Look at each of them, and take a shovel. Bring " + them + " home to me.";
	}

	/** One thing after another, those that weigh most first. */
	private Optional<String> testify(ServerPlayer player, HistoricalFigure speaker) {
		List<Remembrance.Testimony> all = story().remembrance().of(speaker);
		if (all.isEmpty()) return Optional.empty();
		int next = told.merge(key(player, speaker), 1, Integer::sum) - 1;
		Remembrance.Testimony one = all.get(next % all.size());
		learn(player, one.event());
		if (one.scar() == null || !data.isThere(one.scar().id())) return Optional.of(one.words());
		boolean isNew = !data.of(player.getUUID()).known().contains(one.scar().id());
		mark(player, one.scar());
		return Optional.of(one.words() + (isNew ? " I will show you on your map where it was." : ""));
	}

	/** Now and then, instead of an old tale from their town. */
	Optional<String> gossip(ServerPlayer player, HistoricalFigure speaker) {
		return Math.floorMod(level.getGameTime() / 24_000 + speaker.id(), (long) SELDOM) == 0 ? testify(player, speaker) : Optional.empty();
	}

	// --- Promises ----------------------------------------------------------------------------------------------------

	/** Moves the marker of this search, which the compass points to. */
	private void follow(ServerPlayer player, ScarData.Search search, HistoricalFigure dead, int x, int z) {
		MapMarkers markers = MapMarkers.of(level);
		Integer old = search.marks().remove(dead.id());
		if (old != null) markers.remove(player.getUUID(), old);
		if (markers.save(player.getUUID(), new MapMarker(MapMarker.NEW, "For " + Names.title(dead.name()), x, story().dry().at(x, z) + 1, z, MapMarker.Color.LIGHT_BLUE, true))) {
			search.marks().put(dead.id(), markers.of(player.getUUID()).getLast().id());
		}
	}

	private void goHome(ServerPlayer player, ScarData.Search search, int dead) {
		giver(search, dead).flatMap(g -> story().history().homeOf(g)).flatMap(s -> story().place(s.id()))
			.ifPresent(place -> follow(player, search, story().world().figure(dead), place.centerX(), place.centerZ()));
		data.setDirty();
	}

	/** Whoever asked, or someone else who misses them if that one died. */
	private Optional<HistoricalFigure> giver(ScarData.Search search, int dead) {
		HistoricalFigure asked = story().world().figure(search.sought().getOrDefault(dead, -1));
		return asked != null && asked.isAlive() ? Optional.of(asked) : mourners(dead).stream().findFirst();
	}

	private void forget(ServerPlayer player, ScarData.Search search, int dead) {
		search.sought().remove(dead);
		Integer mark = search.marks().remove(dead);
		if (mark != null) MapMarkers.of(level).remove(player.getUUID(), mark);
		data.setDirty();
	}

	void forget(ServerPlayer player) {
		ScarData.Search search = data.of(player.getUUID());
		List.copyOf(search.sought().keySet()).forEach(dead -> forget(player, search, dead));
		data.forget(player.getUUID());
	}

	/** For the journal. */
	List<AdventurerView.Promise> promises(ServerPlayer player) {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		ScarData.Search search = data.of(player.getUUID());
		for (int dead : List.copyOf(search.sought().keySet())) {
			HistoricalFigure figure = story().world().figure(dead), giver = giver(search, dead).orElse(null);
			Scar scar = story().remembrance().restsAt(dead).orElse(null);
			// Another player was faster, or nobody waits any more.
			if (figure == null || giver == null || scar == null || data.isHome(dead)) {
				forget(player, search, dead);
				continue;
			}
			boolean found = carries(player, dead);
			Site home = home(giver);
			String town = home == null ? "" : story().history().siteName(home.id());
			StoryLevel.PlacedSite place = home == null ? null : story().place(home.id()).orElse(null);
			int x = found && place != null ? place.centerX() : scar.x(), z = found && place != null ? place.centerZ() : scar.z();
			promises.add(new AdventurerView.Promise("Bring " + Names.title(figure.name()) + " home", Names.title(giver.name()), town,
				"My " + Mourning.relation(story().world(), giver, figure) + " fell and was never buried. " + Names.sentences(story().remembrance().title(scar)) + " is where to look, with a shovel.",
				found ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, found && home != null ? home.id() : scar.site(), Compass.describe(x - player.getBlockX(), z - player.getBlockZ())));
		}
		return promises;
	}
}
