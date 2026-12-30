package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.cavern.TribeData.Fate;
import io.github.gwmandrona.dfworlds.cavern.TribeData.Tie;
import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.TribeLaw;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * The animal peoples of the caverns. A tribe settles when a player first comes near the place where it lives, whether that
 * cavern was made just now or long ago. From then on it remembers every player it met.
 */
public final class Tribes {
	static final int DAY = 24_000;
	private static final int CHECK_TICKS = 20;
	/** From this far, sideways, a camp is built and its people move about. */
	private static final int WAKES = 72;
	/** Lairs are farther from the fire than that. */
	private static final int HUNTS = 170;
	private static final int SEEN = 20;
	private static final int WITNESS = 20;
	private static final int ANGER_TICKS = 1200;
	/** Blows that fall close together count as one. */
	private static final int BLOW_TICKS = 60;
	/** Whoever is hated more than this cannot calm them with a gift in the hand. */
	private static final int BEYOND_GIFTS = -70;
	private static final String TERROR_TAG = "dfworlds.terror.";
	private static final int LAIR_WAKES = 44;

	private static final Pattern KEY = Pattern.compile("[0-2](\\.-?\\d{1,8}){2}");

	private static final Map<ServerLevel, Map<String, Optional<Tribe>>> FOUND = new WeakHashMap<>();

	private Tribes() {
	}

	static void init() {
		TribeLaw.setOpinion(new TribeLaw.Opinion() {
			@Override
			public boolean isEnemy(ServerPlayer player, String tribe) {
				return Tribes.isEnemy(player, tribe);
			}

			@Override
			public boolean isFriend(ServerPlayer player, String tribe) {
				Tie tie = tieOf(player, tribe);
				return tie != null && tie.trust >= Trust.FRIEND;
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % CHECK_TICKS == 0) {
				ExportTerrain.of(level).ifPresent(export -> {
					for (ServerPlayer player : List.copyOf(level.players())) {
						if (!player.isSpectator() && player.isAlive()) {
							look(player, export.terrain());
						}
					}
				});
			}
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			String key = entity instanceof Mob ? CavernBodies.tribeOf((Mob) entity) : null;
			Tribe tribe = key == null ? null : byKey(level, key).orElse(null);
			if (tribe != null) {
				CavernBodies.settle((Mob) entity, fireOf(tribe));
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (source.getEntity() instanceof ServerPlayer player && CavernBodies.tribeOf(victim) instanceof String key && taken > 0) {
				struck(player, key, victim);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity.level() instanceof ServerLevel level) {
				died(level, entity, source.getEntity() instanceof ServerPlayer player ? player : null);
			}
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer visitor) || player.isSpectator() || !(entity instanceof Mob mob)
					|| !mob.isAlive() || Surrender.hasSurrendered(mob)) {
				return InteractionResult.PASS;
			}
			return greet(visitor, mob) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
			player instanceof ServerPlayer visitor && !player.isSpectator() && !mayOpen(visitor, hit.getBlockPos()) ? InteractionResult.FAIL : InteractionResult.PASS);
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> !(player instanceof ServerPlayer visitor) || mayOpen(visitor, pos));
	}

	// --- Where they are ----------------------------------------------------------------------------------------------

	/** The tribe of a square of land, if there is one. */
	static Optional<Tribe> in(ServerLevel level, DfTerrain terrain, int layer, int cellX, int cellZ) {
		return FOUND.computeIfAbsent(level, l -> new HashMap<>())
			.computeIfAbsent(layer + "." + cellX + "." + cellZ, key -> Optional.ofNullable(Tribe.in(terrain, layer, cellX, cellZ)));
	}

	/** Empty as well for a key that no tribe can have. */
	static Optional<Tribe> byKey(ServerLevel level, String key) {
		if (!KEY.matcher(key).matches()) {
			return Optional.empty();
		}
		String[] parts = key.split("\\.");
		return ExportTerrain.of(level).flatMap(export -> in(level, export.terrain(), Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])));
	}

	/** The nearest tribe of a layer that is, or could still be, in its camp. */
	static Optional<Tribe> nearest(ServerLevel level, DfTerrain terrain, int layer, int x, int z, int reach, Tribe except) {
		Tribe best = null;
		for (int[] cell : Tribe.cellsNear(x, z, reach)) {
			Tribe tribe = in(level, terrain, layer, cell[0], cell[1]).orElse(null);
			if (tribe != null && !tribe.equals(except) && !isGone(level, tribe) && distance(tribe, x, z) <= reach && (best == null || distance(tribe, x, z) < distance(best, x, z))) {
				best = tribe;
			}
		}
		return Optional.ofNullable(best);
	}

	/** True if a tribe lives this close, so that beasts keep away from it. */
	static boolean isNearCamp(ServerLevel level, DfTerrain terrain, int layer, int x, int z, int reach) {
		return nearest(level, terrain, layer, x, z, reach, null).isPresent();
	}

	private static boolean isGone(ServerLevel level, Tribe tribe) {
		Fate fate = TribeData.of(level).fate(tribe.key());
		return fate != null && (!fate.camp || fate.alive <= 0);
	}

	private static double distance(Tribe tribe, double x, double z) {
		return Math.hypot(tribe.x() - x, tribe.z() - z);
	}

	static BlockPos fireOf(Tribe tribe) {
		return new BlockPos(tribe.x(), tribe.floor() + 1, tribe.z());
	}

	// --- Waking up ---------------------------------------------------------------------------------------------------

	private static void look(ServerPlayer player, DfTerrain terrain) {
		ServerLevel level = player.level();
		int layer = CavernModule.layerAt(terrain, player.blockPosition());
		if (layer < 0) {
			return;
		}
		Progress.did(player, Milestone.IN_CAVERN);
		for (int[] cell : Tribe.cellsNear(player.getBlockX(), player.getBlockZ(), HUNTS)) {
			Tribe tribe = in(level, terrain, layer, cell[0], cell[1]).orElse(null);
			if (tribe != null) {
				hunt(player, terrain, tribe);
			}
			if (tribe == null || distance(tribe, player.getX(), player.getZ()) > WAKES) {
				continue;
			}
			Fate fate = wake(level, terrain, tribe);
			if (fate == null || !fate.camp || fate.alive <= 0) {
				continue;
			}
			grow(level, terrain, tribe, fate);
			BlockPos fire = fireOf(tribe);
			Tie tie = tie(level, tribe, player);
			if (!tie.met && Math.abs(player.getBlockY() - fire.getY()) < 14 && distance(tribe, player.getX(), player.getZ()) < SEEN) {
				meet(player, tribe, tie);
			}
		}
	}

	/** Lets a tribe settle if it has not yet. Null while the land around their place is not loaded. */
	static Fate wake(ServerLevel level, DfTerrain terrain, Tribe tribe) {
		TribeData data = TribeData.of(level);
		Fate fate = data.fate(tribe.key());
		if (fate != null) {
			return fate;
		}
		if (!CampBuilder.isLoaded(level, tribe)) {
			return null;
		}
		boolean free = CampBuilder.isFree(level, tribe, terrain);
		fate = new Fate(free, free ? tribe.size() : 0, level.getGameTime());
		data.begin(tribe.key(), fate);
		if (free) {
			CampBuilder.build(level, tribe, terrain);
			for (int i = 0; i < tribe.size(); i++) {
				join(level, terrain, tribe, i, i == 0);
			}
		}
		return fate;
	}

	/** Puts one more of them beside the fire or in a hut. */
	private static Mob join(ServerLevel level, DfTerrain terrain, Tribe tribe, int number, boolean elder) {
		List<Camp.Spot> homes = Camp.of(tribe, terrain).homes();
		BlockPos home = CampBuilder.at(homes.get(number % homes.size()));
		if (elder) {
			for (int k = 0; k < 8; k++) {
				BlockPos beside = fireOf(tribe).offset(k % 3 - 1 == 0 ? 2 : (k % 3 - 1) * 2, 0, k / 3 * 2 - 2);
				if (level.noCollision(new AABB(beside).inflate(0.2, 0, 0.2).expandTowards(0, 1, 0)) && level.getBlockState(beside.below()).isSolidRender()) {
					home = beside;
					break;
				}
			}
		}
		return CavernBodies.spawnTribesman(level, home, tribe.people(), tribe.key(), elder);
	}

	/** Children grow up: whoever died is replaced after some days, as long as anyone is left. */
	private static void grow(ServerLevel level, DfTerrain terrain, Tribe tribe, Fate fate) {
		if (fate.alive >= tribe.size()) {
			fate.born = level.getGameTime();
		} else if (level.getGameTime() - fate.born >= DAY && CampBuilder.isLoaded(level, tribe)) {
			boolean elder = people(level, tribe).stream().noneMatch(Tribes::isElder);
			if (join(level, terrain, tribe, fate.alive, elder) != null) {
				fate.alive++;
			}
			fate.born = level.getGameTime();
			TribeData.of(level).setDirty();
		}
	}

	private static boolean isElder(Mob mob) {
		return mob.getName().getString().endsWith(" Elder");
	}

	private static void meet(ServerPlayer player, Tribe tribe, Tie tie) {
		tie.met = true;
		Progress.did(player, Milestone.MET_TRIBE);
		TribeData.of(player.level()).setDirty();
		String how = isEnemy(player, tribe.key()) ? " They raise their spears. A gift in your hand might calm them." : tie.trust >= Trust.TRADES ? " They wave you closer." : " They watch you closely.";
		player.sendSystemMessage(Component.literal(tribe.people().plural() + " live here: " + tribe.title() + "." + how).withStyle(ChatFormatting.GOLD));
		MapMarkers.of(player.level()).save(player.getUUID(), new MapMarker(MapMarker.NEW, "Camp of the " + tribe.name(), tribe.x(), tribe.floor() + 1, tribe.z(), MapMarker.Color.ORANGE, false));
	}

	// --- What they think ---------------------------------------------------------------------------------------------

	/** What is between a tribe and a player. Begins with what this tribe thinks of strangers. */
	static Tie tie(ServerLevel level, Tribe tribe, ServerPlayer player) {
		return TribeData.of(level).fate(tribe.key()).ties.computeIfAbsent(player.getUUID(), id -> new Tie(tribe.temper().trust()));
	}

	/** Null if there is no such tribe. */
	private static Tie tieOf(ServerPlayer player, String key) {
		Fate fate = TribeData.of(player.level()).fate(key);
		return fate == null ? null : byKey(player.level(), key).map(tribe -> tie(player.level(), tribe, player)).orElse(null);
	}

	static boolean isEnemy(ServerPlayer player, String key) {
		Tie tie = tieOf(player, key);
		if (tie == null) {
			return false;
		}
		if (player.level().getGameTime() < tie.angryUntil) {
			return true;
		}
		if (tie.trust > Trust.HOSTILE || !tie.quarrel && !player.level().getGameRules().get(WorldSettings.CAVERN_CREATURES)) {
			return false;
		}
		return tie.trust <= BEYOND_GIFTS || worthOf(player.getMainHandItem(), byKey(player.level(), key).orElseThrow().people()) < 2;
	}

	/** See {@link Barter#worth}. */
	static int worthOf(ItemStack stack, CavernPeople people) {
		return stack.isEmpty() ? 0 : Barter.worth(people, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.has(DataComponents.FOOD));
	}

	static void change(ServerPlayer player, Tribe tribe, int by) {
		Tie tie = tie(player.level(), tribe, player);
		int before = tie.trust;
		tie.trust = Trust.change(before, by);
		TribeData.of(player.level()).setDirty();
		String news = crossed(before, tie.trust, Trust.FRIEND) ? tie.trust > before ? " now see you as a friend." : " no longer see you as a friend."
			: crossed(before, tie.trust, Trust.TRADES) ? tie.trust > before ? " will trade with you now." : " will not trade with you any more."
			: crossed(before, tie.trust, Trust.HOSTILE + 1) ? tie.trust > before ? " will leave you alone now." : " now see you as an enemy." : null;
		if (news != null) {
			player.sendSystemMessage(Component.literal("The people of " + tribe.title() + news).withStyle(tie.trust > before ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
	}

	private static boolean crossed(int before, int after, int line) {
		return before < line != after < line;
	}

	private static void struck(ServerPlayer player, String key, LivingEntity victim) {
		Tribe tribe = byKey(player.level(), key).orElse(null);
		if (tribe == null || TribeData.of(player.level()).fate(key) == null) {
			return;
		}
		Tie tie = tie(player.level(), tribe, player);
		long now = player.level().getGameTime();
		// Fighting back against those who attacked first costs nothing until someone dies.
		boolean provoked = victim instanceof Mob mob && mob.getTarget() == player || isEnemy(player, key) && now >= tie.angryUntil;
		if (!provoked && now - tie.hitAt > BLOW_TICKS) {
			tie.quarrel = true;
			change(player, tribe, Trust.HIT);
		}
		tie.hitAt = now;
		if (!provoked || now < tie.angryUntil) {
			tie.angryUntil = now + ANGER_TICKS;
		}
	}

	private static void died(ServerLevel level, LivingEntity entity, ServerPlayer killer) {
		String key = CavernBodies.tribeOf(entity);
		Tribe tribe = key == null ? null : byKey(level, key).orElse(null);
		Fate fate = tribe == null ? null : TribeData.of(level).fate(key);
		if (fate != null) {
			fate.alive--;
			fate.born = level.getGameTime();
			TribeData.of(level).setDirty();
			if (killer != null) {
				tie(level, tribe, killer).quarrel = true;
				change(killer, tribe, Trust.KILLED);
				if (fate.alive <= 0) {
					killer.sendSystemMessage(Component.literal("Nobody is left of " + tribe.title() + ".").withStyle(ChatFormatting.GRAY));
				}
			}
		}
		entity.entityTags().stream().filter(tag -> tag.startsWith(TERROR_TAG)).findFirst()
			.flatMap(tag -> byKey(level, tag.substring(TERROR_TAG.length()))).ifPresent(grateful -> slain(level, grateful));
	}

	/** Everyone of a tribe who is near its camp. */
	static List<Mob> people(ServerLevel level, Tribe tribe) {
		return level.getEntitiesOfClass(Mob.class, new AABB(fireOf(tribe)).inflate(40, 16, 40), mob -> mob.isAlive() && tribe.key().equals(CavernBodies.tribeOf(mob)));
	}

	// --- Their stores ------------------------------------------------------------------------------------------------

	/** False if someone stops the player from touching this. Whoever sneaks takes it anyway, and is a thief if seen. */
	private static boolean mayOpen(ServerPlayer player, BlockPos pos) {
		ServerLevel level = player.level();
		DfTerrain terrain = ExportTerrain.of(level).map(ExportTerrain::terrain).orElse(null);
		if (terrain == null || pos.getY() > DfTerrain.SEA_LEVEL || level.getBlockEntity(pos) == null) {
			return true;
		}
		for (int layer = 0; layer < 3; layer++) {
			Tribe tribe = nearest(level, terrain, layer, pos.getX(), pos.getZ(), Tribe.RADIUS, null).orElse(null);
			if (tribe == null || TribeData.of(level).fate(tribe.key()) == null || !CampBuilder.at(Camp.of(tribe, terrain).stores()).equals(pos)) {
				continue;
			}
			Mob witness = people(level, tribe).stream().filter(mob -> mob.distanceTo(player) < WITNESS && mob.hasLineOfSight(player)).findFirst().orElse(null);
			if (witness == null || isEnemy(player, tribe.key())) {
				return true;
			}
			if (!player.isShiftKeyDown()) {
				player.sendOverlayMessage(Component.literal("These stores belong to " + tribe.title() + ", and they are watching. Sneak to take from them anyway."));
				return false;
			}
			Tie tie = tie(level, tribe, player);
			tie.quarrel = true;
			tie.angryUntil = level.getGameTime() + ANGER_TICKS;
			change(player, tribe, Trust.ROBBED);
			return true;
		}
		return true;
	}

	// --- The beast they fear -----------------------------------------------------------------------------------------

	/** Picks a lair for the beast that troubles a tribe. False if there is no room for one. */
	static boolean sendAfterTerror(ServerPlayer player, DfTerrain terrain, Tribe tribe) {
		var random = tribe.random(4);
		for (int attempt = 0; attempt < 60; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2;
			double far = 55 + random.nextDouble() * 60;
			int x = tribe.x() + (int) (Math.cos(angle) * far);
			int z = tribe.z() + (int) (Math.sin(angle) * far);
			if (terrain.cavernFloor(tribe.layer(), x, z).isEmpty() || terrain.cavernHeight(tribe.layer(), x, z) < 6) {
				continue;
			}
			BlockPos lair = new BlockPos(x, terrain.cavernFloor(tribe.layer(), x, z).getAsInt() + 1, z);
			TribeData.of(player.level()).fate(tribe.key()).hunt = new TribeData.Hunt(player.getUUID(), lair);
			TribeData.of(player.level()).setDirty();
			MapMarkers.of(player.level()).save(player.getUUID(), new MapMarker(MapMarker.NEW, lairName(tribe), x, lair.getY(), z, MapMarker.Color.RED, true));
			return true;
		}
		return false;
	}

	private static String lairName(Tribe tribe) {
		return CavernBeast.terrorOf(tribe.layer()).title() + ", " + tribe.name();
	}

	/** The beast is there once the player comes near its lair. */
	private static void hunt(ServerPlayer player, DfTerrain terrain, Tribe tribe) {
		ServerLevel level = player.level();
		Fate fate = TribeData.of(level).fate(tribe.key());
		TribeData.Hunt hunt = fate == null ? null : fate.hunt;
		if (hunt == null || hunt.awake || level.getDifficulty() == Difficulty.PEACEFUL || !player.blockPosition().closerThan(hunt.lair, LAIR_WAKES)) {
			return;
		}
		CavernBeast kind = CavernBeast.terrorOf(tribe.layer());
		for (int reach = 0; reach < 10; reach++) {
			BlockPos pos = CavernLife.room(level, terrain, tribe.layer(), hunt.lair.getX() + level.getRandom().nextInt(2 * reach + 1) - reach,
				hunt.lair.getZ() + level.getRandom().nextInt(2 * reach + 1) - reach, kind);
			Mob beast = pos == null ? null : CavernBodies.spawnBeast(level, pos, kind);
			if (beast != null) {
				beast.addTag(TERROR_TAG + tribe.key());
				beast.setPersistenceRequired();
				hunt.awake = true;
				TribeData.of(level).setDirty();
				return;
			}
		}
	}

	private static void slain(ServerLevel level, Tribe tribe) {
		Fate fate = TribeData.of(level).fate(tribe.key());
		if (fate == null || fate.hunt == null || fate.hunt.done) {
			return;
		}
		fate.hunt.done = true;
		TribeData.of(level).setDirty();
		MapMarkers markers = MapMarkers.of(level);
		markers.of(fate.hunt.hunter).stream().filter(marker -> marker.name().equals(MapMarker.clean(lairName(tribe)))).toList()
			.forEach(marker -> markers.remove(fate.hunt.hunter, marker.id()));
		if (level.getPlayerByUUID(fate.hunt.hunter) instanceof ServerPlayer hunter) {
			change(hunter, tribe, Trust.TERROR_SLAIN);
			hunter.sendSystemMessage(Component.literal("The beast that " + tribe.title() + " feared is dead. They will want to thank you.").withStyle(ChatFormatting.GOLD));
		}
	}

	// --- Talking -----------------------------------------------------------------------------------------------------

	/** Begins a conversation. False if this is nobody who would talk now. */
	static boolean greet(ServerPlayer player, Mob speaker) {
		TribeTalk talk = talk(player, speaker);
		if (talk != null) {
			talk.begin();
		}
		return talk != null;
	}

	/** Null if this is nobody who would talk now. */
	private static TribeTalk talk(ServerPlayer player, Entity speaker) {
		String key = speaker instanceof Mob mob ? CavernBodies.tribeOf(mob) : null;
		Tribe tribe = key == null ? null : byKey(player.level(), key).orElse(null);
		if (tribe == null || TribeData.of(player.level()).fate(key) == null || isEnemy(player, key) || ((Mob) speaker).getTarget() == player) {
			return null;
		}
		return new TribeTalk(player, (Mob) speaker, tribe, ExportTerrain.of(player.level()).orElseThrow().terrain());
	}

	/** Answers what a player said to one of a tribe. False if it was someone else. */
	public static boolean replied(ServerPlayer player, Entity speaker, String reply) {
		if (!(speaker instanceof LivingEntity living) || CavernBodies.tribeOf(living) == null) {
			return false;
		}
		TribeTalk talk = talk(player, speaker);
		if (talk != null) {
			talk.reply(reply);
		}
		return true;
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerLevel land, ServerPlayer player) {
		TribeData.of(land).forget(player.getUUID());
	}
}
