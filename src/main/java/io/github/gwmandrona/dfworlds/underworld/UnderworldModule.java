package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.Legends;
import io.github.gwmandrona.dfworlds.story.StoryData;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import io.github.gwmandrona.dfworlds.terrain.Spire;
import io.github.gwmandrona.dfworlds.terrain.Underworld;
import io.github.gwmandrona.dfworlds.terrain.UnderworldTerrain;
import io.github.gwmandrona.dfworlds.ui.CompassMark;
import io.github.gwmandrona.dfworlds.ui.MapMarker;
import io.github.gwmandrona.dfworlds.ui.MapMarkers;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.gamerule.v1.GameRuleBuilder;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;

/**
 * The way to the underworld. Spires of deep metal stand in the magma sea, and whoever digs one down to its root, past
 * several warnings, opens a shaft that leads there. Until someone seals it with obsidian, demons climb out.
 */
public final class UnderworldModule {
	/** Whether demons leave an open shaft. */
	public static final GameRule<Boolean> DEMONS = GameRuleBuilder.forBoolean(true).category(GameRuleCategory.MISC)
		.buildAndRegister(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "demons"));

	private static final int SECOND = 20;
	/** Between the last warning and the moment the way can open. */
	private static final int TIME_TO_THINK = 3 * SECOND;
	/** How near a spire, sideways, someone feels it, and from what height down. */
	private static final int FEELING = 28;
	private static final int DEEP = -110;
	private static final double COMPANY = 24;
	/** A seal has to stand this long, or stay broken this long, before history takes note. */
	private static final int LASTING = 30 * SECOND;
	private static final int THANKS = 15;
	private static final int TALE_REACH = 700;

	/** What a player has been warned of at one spire. Not saved: a warning too many does no harm. */
	private record Warned(int x, int z, Set<Omen> omens, long lastAt) {
	}

	private static final Map<UUID, Warned> WARNED = new HashMap<>();

	private UnderworldModule() {
	}

	public static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
			if (level instanceof ServerLevel land && player instanceof ServerPlayer digger) {
				ExportTerrain.of(land).flatMap(export -> export.terrain().spireAt(pos.getX(), pos.getZ()))
					.filter(spire -> pos.getY() <= Spire.TOP).ifPresent(spire -> dig(land, digger, pos, spire));
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (Underworld.is(level)) {
				below(level);
			} else if (ExportTerrain.isExport(level)) {
				above(level);
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> WARNED.remove(handler.player.getUUID()));
		Hosts.init();
	}

	// --- Digging -----------------------------------------------------------------------------------------------------

	private static void dig(ServerLevel land, ServerPlayer player, BlockPos pos, Spire spire) {
		if (UnderworldData.of(land).gateAt(spire.x(), spire.z()).isPresent()) {
			return;
		}
		Warned before = WARNED.get(player.getUUID());
		if (before == null || before.x() != spire.x() || before.z() != spire.z()) {
			before = new Warned(spire.x(), spire.z(), EnumSet.noneOf(Omen.class), 0);
		}
		long now = land.getGameTime();
		Omen omen = Omen.at(pos.getY());
		if (before.omens().add(omen)) {
			WARNED.put(player.getUUID(), new Warned(spire.x(), spire.z(), before.omens(), now));
			player.sendSystemMessage(Component.literal(omen.words()).withStyle(omen == Omen.LAST ? ChatFormatting.RED : ChatFormatting.LIGHT_PURPLE));
			if (omen != Omen.FIRST) {
				play(player, omen == Omen.WARMTH ? SoundEvents.WARDEN_HEARTBEAT : omen == Omen.SCRATCHING ? SoundEvents.WARDEN_NEARBY_CLOSE : SoundEvents.WARDEN_NEARBY_CLOSEST, 1);
			}
		} else if (Omen.opens(pos.getY()) && spire.isCore(pos.getX(), pos.getZ()) && now - before.lastAt() >= TIME_TO_THINK) {
			open(land, player, pos, spire);
		}
	}

	/** Opens a shaft where this player digs, and builds what is at its other end. */
	private static void open(ServerLevel land, ServerPlayer player, BlockPos dug, Spire spire) {
		ServerLevel underworld = Underworld.of(land).orElse(null);
		if (underworld == null) {
			DfWorldsMod.LOGGER.warn("The underworld is missing, so nothing can be opened. Is a data pack replacing it?");
			return;
		}
		WARNED.remove(player.getUUID());
		Shaft shaft = Shaft.at(land, spire.x(), spire.z(), dug);
		UnderworldTerrain terrain = new UnderworldTerrain(land.getSeed());
		BlockPos keep = Keep.site(terrain, shaft);
		// The keep first, in case the two ever meet: the way back matters more.
		Keep.build(underworld, keep, terrain, shaft);
		Keep.hoard(underworld, keep, shaft);
		shaft.openBelow(underworld, terrain);
		shaft.open(land, dug.below());
		String name = Legends.nameOf(player);
		UnderworldData data = UnderworldData.of(land);
		UnderworldData.Gate gate = new UnderworldData.Gate(shaft, keep, name);
		data.add(gate);
		Hosts.quietFor(player, 10 * SECOND);

		land.playSound(null, dug, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 8, 0.6F);
		player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 6 * SECOND));
		player.sendSystemMessage(Component.literal("The rock falls away into nothing. The underworld is open!").withStyle(ChatFormatting.DARK_RED));
		player.sendSystemMessage(Component.literal("Demons will climb out until a whole layer of the shaft is filled with obsidian.").withStyle(ChatFormatting.GRAY));
		for (ServerPlayer other : land.players()) {
			if (other != player) {
				other.sendSystemMessage(Component.literal("The ground shakes. Somewhere, something has been let out.").withStyle(ChatFormatting.DARK_RED));
			}
		}
		StoryModule.openUnderworld(land, name, shaft.x(), shaft.z(), (lord, site) -> {
			gate.lord = lord;
			gate.site = site;
			data.setDirty();
		});
	}

	// --- Up and down -------------------------------------------------------------------------------------------------

	private static void above(ServerLevel land) {
		UnderworldData data = UnderworldData.of(land);
		for (ServerPlayer player : List.copyOf(land.players())) {
			if (land.getGameTime() % (2 * SECOND) == 0) {
				feel(land, player, data);
			}
			if (player.getY() > Spire.TOP || player.isSpectator()) {
				continue;
			}
			for (UnderworldData.Gate gate : data.gates()) {
				if (gate.shaft.contains(player.getX(), player.getZ()) && player.getY() <= gate.shaft.top()) {
					if (player.getY() < Shaft.EXIT) {
						descend(land, player, gate);
						break;
					}
					soften(player);
				}
			}
		}
		if (land.getGameTime() % (2 * SECOND) == 0) {
			data.gates().forEach(gate -> watch(land, data, gate));
		}
		Hosts.above(land, data);
	}

	private static void below(ServerLevel underworld) {
		ServerLevel land = Underworld.landOf(underworld);
		if (land == underworld) {
			return;
		}
		UnderworldData data = UnderworldData.of(land);
		for (ServerPlayer player : List.copyOf(underworld.players())) {
			if (player.isSpectator()) {
				continue;
			}
			for (UnderworldData.Gate gate : data.gates()) {
				if (gate.shaft.contains(player.getX(), player.getZ())) {
					if (player.getY() > Shaft.MOUTH + 2) {
						gate.shaft.clearReturn(land);
						BlockPos rung = gate.shaft.ladder(Shaft.RETURN);
						go(player, land, rung.getX() + 0.5, rung.getY(), rung.getZ() + 0.5);
						break;
					}
					soften(player);
				}
			}
		}
		Hosts.below(underworld, land, data);
	}

	private static void descend(ServerLevel land, ServerPlayer player, UnderworldData.Gate gate) {
		ServerLevel underworld = Underworld.of(land).orElse(null);
		if (underworld == null) {
			return;
		}
		for (Companions.Member member : Companions.partyOf(player)) {
			if (member.body() != null && member.body().distanceTo(player) < COMPANY * 2 && !Companions.isWaiting(member.body())) {
				Companions.setWaiting(member.body(), true);
				player.sendSystemMessage(Component.literal(member.body().getName().getString() + " will not go down there, and waits for you above."));
			}
		}
		go(player, underworld, gate.shaft.x() + 0.5, Shaft.MOUTH, gate.shaft.z() + 0.5 - 0.6 * gate.shaft.side());
		soften(player);
		Hosts.quietFor(player, 20 * SECOND);
		int dx = gate.keep.getX() - gate.shaft.x();
		int dz = gate.keep.getZ() - gate.shaft.z();
		player.sendSystemMessage(Component.literal("You fall into the underworld. " + (gate.beaten ? "The black hall in the " + Compass.toward(dx, dz) + " is empty now."
			: "A hall of black stone stands in the " + Compass.toward(dx, dz) + ".") + " The ladder leads back up.").withStyle(ChatFormatting.DARK_PURPLE));
	}

	private static void go(ServerPlayer player, ServerLevel to, double x, double y, double z) {
		player.stopRiding();
		player.teleportTo(to, x, y, z, Set.of(), player.getYRot(), player.getXRot(), true);
		player.resetFallDistance();
	}

	/** Hot air rises from the underworld and carries those who fall. */
	private static void soften(ServerPlayer player) {
		MobEffectInstance now = player.getEffect(MobEffects.SLOW_FALLING);
		if (now == null || now.getDuration() < SECOND) {
			player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 3 * SECOND, 0, true, false));
		}
	}

	/** What the compass points to down there: the way up, and the hall while its master lives. */
	public static List<CompassMark> marks(ServerPlayer player) {
		List<CompassMark> marks = new ArrayList<>();
		for (UnderworldData.Gate gate : UnderworldData.of(Underworld.landOf(player.level())).gates()) {
			marks.add(new CompassMark("The way up", MapMarker.Color.PURPLE.rgb(), gate.shaft.x(), player.getBlockY(), gate.shaft.z()));
			if (!gate.beaten) {
				marks.add(new CompassMark("The black hall", MapMarker.Color.RED.rgb(), gate.keep.getX(), gate.keep.getY(), gate.keep.getZ()));
			}
		}
		return marks;
	}

	// --- Hints -------------------------------------------------------------------------------------------------------

	private static void feel(ServerLevel land, ServerPlayer player, UnderworldData data) {
		if (player.getY() > DEEP || player.isSpectator()) {
			return;
		}
		Spire spire = ExportTerrain.of(land).flatMap(export -> export.terrain().spireNear(player.getBlockX(), player.getBlockZ(), FEELING)).orElse(null);
		if (spire == null || !data.feel(player.getUUID(), spire.x(), spire.z())) {
			return;
		}
		int dx = spire.x() - player.getBlockX();
		int dz = spire.z() - player.getBlockZ();
		String where = Math.hypot(dx, dz) < 5 ? (player.getY() > Spire.TOP ? "right below you" : "right beside you") : Compass.nearby(dx, dz) + (player.getY() > Spire.TOP ? ", and deeper" : "");
		player.sendSystemMessage(Component.literal("You feel a hum in the rock. Something stands down there, " + where + ".").withStyle(ChatFormatting.LIGHT_PURPLE));
		play(player, SoundEvents.WARDEN_HEARTBEAT, 0.7F);
	}

	private static void play(ServerPlayer player, SoundEvent sound, float pitch) {
		player.level().playSound(null, player.blockPosition(), sound, SoundSource.AMBIENT, 2, pitch);
	}

	/**
	 * What someone in this town tells about the spires, once for each player. It marks the nearest one on their map.
	 *
	 * @return empty if the player has heard it, or no spire is near
	 */
	public static Optional<String> tale(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite town) {
		ServerLevel land = player.level();
		UnderworldData data = UnderworldData.of(land);
		DfTerrain terrain = ExportTerrain.of(land).map(ExportTerrain::terrain).orElse(null);
		if (terrain == null || data.knows(player.getUUID()) || !data.gates().isEmpty()) {
			return Optional.empty();
		}
		return terrain.spireNear(town.centerX(), town.centerZ(), TALE_REACH).map(spire -> {
			data.tell(player.getUUID());
			boolean marked = MapMarkers.of(land).save(player.getUUID(),
				new MapMarker(MapMarker.NEW, "Deep metal", spire.x(), Spire.TOP, spire.z(), MapMarker.Color.PURPLE, false));
			return Demons.tale(story.history()) + " The nearest spire is " + Compass.describe(spire.x() - player.getBlockX(), spire.z() - player.getBlockZ())
				+ ", " + -Spire.TOP + " blocks below the level of zero." + (marked ? " I will mark it on your map." : "");
		});
	}

	// --- Seals -------------------------------------------------------------------------------------------------------

	private static void watch(ServerLevel land, UnderworldData data, UnderworldData.Gate gate) {
		BlockPos middle = new BlockPos(gate.shaft.x(), gate.shaft.top(), gate.shaft.z());
		ServerPlayer near = land.players().stream().filter(p -> p.blockPosition().closerThan(middle, 64)).findFirst().orElse(null);
		long now = land.getGameTime();
		if (near != null && land.isLoaded(middle)) {
			boolean sealed = gate.shaft.isSealed(land);
			if (sealed != gate.sealed) {
				gate.sealed = sealed;
				gate.changedAt = now;
				gate.by = Legends.nameOf(near);
				data.setDirty();
				land.playSound(null, middle, sealed ? SoundEvents.RESPAWN_ANCHOR_DEPLETE.value() : SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 4, 0.6F);
				String words = sealed ? "The hum fades. The underworld is sealed." : "The seal is broken. The underworld is open again!";
				land.players().stream().filter(p -> p.blockPosition().closerThan(middle, 64)).forEach(p ->
					p.sendSystemMessage(Component.literal(words).withStyle(sealed ? ChatFormatting.GOLD : ChatFormatting.DARK_RED)));
			}
		}
		if (gate.sealed == gate.toldSealed || now - gate.changedAt < LASTING) {
			return;
		}
		gate.toldSealed = gate.sealed;
		data.setDirty();
		StoryLevel story = StoryModule.storyOf(land).orElse(null);
		if (story == null) {
			return;
		}
		StoryData.of(land).add(new Deed(gate.sealed ? Deed.Kind.SEALED : Deed.Kind.UNSEALED, gate.lord, gate.site, story.year(), gate.by));
		if (gate.sealed && !gate.thanked) {
			gate.thanked = true;
			int people = story.history().site(gate.site).map(site -> site.ownerId() >= 0 ? site.ownerId() : site.civId()).orElse(-1);
			land.players().stream().filter(p -> Legends.nameOf(p).equals(gate.by)).forEach(p -> Standing.earn(p, people, THANKS));
		}
	}

	// --- For the command and for tests -------------------------------------------------------------------------------

	/** Opens the nearest spire, and puts the player on the ledge. Gives false if there is none near, or it is open already. */
	public static boolean openNear(ServerPlayer player) {
		ServerLevel land = player.level();
		Spire spire = ExportTerrain.of(land).flatMap(export -> export.terrain().spireNear(player.getBlockX(), player.getBlockZ(), TALE_REACH)).orElse(null);
		if (spire == null || UnderworldData.of(land).gateAt(spire.x(), spire.z()).isPresent()) {
			return false;
		}
		BlockPos dug = new BlockPos(spire.x(), Spire.ROOT, spire.z());
		land.getChunk(dug);
		for (int y = 0; y < 4; y++) {
			land.destroyBlock(dug.above(y), false);
		}
		open(land, player, dug, spire);
		player.teleportTo(land, dug.getX() + 0.5, dug.getY(), dug.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
		return true;
	}
}
