package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.season.SeasonPayload;
import io.github.gwmandrona.dfworlds.season.Seasons;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ColorResolverRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the time of the year looks like: the colors of leaves and grass, and what falls from the trees. The snow itself is
 * made of blocks, and comes from the server.
 */
public final class ClientSeason {
	/** White where the land knows winter, and black elsewhere. Minecraft blends it along the borders of biomes. */
	private static final ColorResolver TEMPERATE = (biome, x, z) -> Seasons.hasWinter(biome) ? 0xFFFFFF : 0;
	/** Parts of the land that are drawn again in each tick after the leaves turned. */
	private static final int SECTIONS = 12;
	/** Spots that are searched for leaves in each tick, and how far away. */
	private static final int SPOTS = 40, AROUND = 20;
	private static final int[] AUTUMN = {0xCC3420, 0xEE6A22, 0xF7992A, 0xF4C936, 0xA89A34};
	private static final int BLOSSOM = 0xFFA2D2, PALE_BLOSSOM = 0xFFCDE6, BARE = 0x8C7F6A, FROST = 0xC9D6D2;

	/** Read by the threads that draw the land, too. */
	private static volatile SeasonPayload now = SeasonPayload.NONE;
	private static final Queue<long[]> REDRAW = new ArrayDeque<>();

	private ClientSeason() {
	}

	static void init() {
		ColorResolverRegistry.register(TEMPERATE);
		BlockTintSource foliage = BlockTintSources.foliage();
		tint(foliage, false, Blocks.OAK_LEAVES, Blocks.DARK_OAK_LEAVES, Blocks.ACACIA_LEAVES, Blocks.JUNGLE_LEAVES, Blocks.VINE);
		tint(BlockTintSources.constant(-8345771), false, Blocks.BIRCH_LEAVES);
		tint(BlockTintSources.constant(-10380959), true, Blocks.SPRUCE_LEAVES);
		ClientPlayNetworking.registerGlobalReceiver(SeasonPayload.TYPE, (season, context) -> change(context.client(), season));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			now = SeasonPayload.NONE;
			REDRAW.clear();
		}));
		ClientTickEvents.END_LEVEL_TICK.register(level -> {
			redraw(level);
			if (!Minecraft.getInstance().isPaused()) fall(level);
		});
	}

	// --- For others --------------------------------------------------------------------------------------------------

	/** The name of the festival in the town that the player is in, or an empty string. */
	public static String festival() {
		return now.festival();
	}

	/** The time of the year, or null if seasons are turned off here. */
	public static Season season() {
		return now.on() ? now.season() : null;
	}

	/** True where the snow lies deep this year. */
	public static boolean isHardWinter() {
		return now.hard();
	}

	/** Called by the mixins. */
	public static boolean isWinter() {
		return now.on() && now.season() == Season.WINTER;
	}

	// --- Drawing the land again --------------------------------------------------------------------------------------

	private static void change(Minecraft client, SeasonPayload next) {
		SeasonPayload before = now;
		now = next;
		ClientLevel level = client.level;
		if (level == null || client.player == null || before.on() == next.on() && before.season() == next.season() && before.half() == next.half()) return;
		level.clearTintCaches();
		REDRAW.clear();
		// The nearest land first, so that it looks as if the change spreads.
		ChunkPos middle = client.player.chunkPosition();
		int reach = client.options.getEffectiveRenderDistance() + 1;
		List<long[]> all = new ArrayList<>();
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				for (int y = level.getMinSectionY(); y <= level.getMaxSectionY(); y++) {
					// Nothing below the ground has a season.
					if (y >= (level.getSeaLevel() >> 4) - 1) all.add(new long[] {middle.x() + x, y, middle.z() + z, x * x + z * z});
				}
			}
		}
		all.sort(Comparator.comparingLong(s -> s[3]));
		REDRAW.addAll(all);
	}

	private static void redraw(ClientLevel level) {
		for (int drawn = 0; drawn < SECTIONS && !REDRAW.isEmpty();) {
			long[] at = REDRAW.poll();
			int x = (int) at[0], y = (int) at[1], z = (int) at[2];
			if (!level.getChunkSource().hasChunk(x, z) || level.getChunk(x, z).getSection(level.getSectionIndexFromSectionY(y)).hasOnlyAir()) continue;
			level.setSectionRangeDirty(x, y, z, x, y, z);
			drawn++;
		}
	}

	// --- Colors ------------------------------------------------------------------------------------------------------

	private static void tint(BlockTintSource usual, boolean evergreen, Block... leaves) {
		BlockColorRegistry.register(List.of(new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return usual.color(state);
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				int green = usual.colorInWorld(state, level, pos);
				if (!now.on()) return green;
				float temperate = (level.getBlockTint(pos, TEMPERATE) & 0xFF) / 255F;
				return temperate == 0 ? green : mix(green, leaf(green, evergreen, pos), temperate);
			}
		}), leaves);
	}

	private static int leaf(int green, boolean evergreen, BlockPos pos) {
		SeasonPayload time = now;
		boolean late = time.half() > 0;
		// Trees that stand together look alike, but not quite.
		float hue = noise(pos.getX() / 9F, pos.getZ() / 9F), more = noise(pos.getX() / 5F + 400, pos.getZ() / 5F - 300);
		if (evergreen) return time.season() == Season.WINTER ? mix(green, FROST, 0.25F) : green;
		return switch (time.season()) {
			case SPRING -> {
				int fresh = mix(green, 0x9BD04A, late ? 0.2F : 0.4F);
				float blossom = Math.clamp((more - 0.62F) * 9, 0F, 1F) * (late ? 0.35F : 1);
				yield mix(fresh, hue < 0.5F ? BLOSSOM : PALE_BLOSSOM, blossom);
			}
			case SUMMER -> late ? mix(green, 0x8A9A3A, 0.15F) : green;
			case AUTUMN -> {
				float place = Math.clamp((hue - 0.2F) / 0.6F, 0F, 0.999F) * (AUTUMN.length - 1);
				int gold = mix(AUTUMN[(int) place], AUTUMN[(int) place + 1], place - (int) place);
				// Some trees turn sooner than others.
				yield mix(green, gold, late ? 0.95F : Math.clamp((more - 0.3F) * 3, 0.15F, 0.9F));
			}
			case WINTER -> mix(mix(green, BARE, 0.75F), FROST, 0.3F * more);
		};
	}

	/** Called by the mixin for every biome. */
	public static int grass(int usual) {
		SeasonPayload time = now;
		if (!time.on()) return usual;
		boolean late = time.half() > 0;
		return switch (time.season()) {
			case SPRING -> mix(usual, 0x7FD044, late ? 0.18F : 0.32F);
			case SUMMER -> late ? mix(usual, 0xB0A848, 0.15F) : usual;
			case AUTUMN -> mix(usual, 0xB08D3C, late ? 0.55F : 0.3F);
			case WINTER -> mix(usual, 0xA8AD94, 0.65F);
		};
	}

	private static int mix(int from, int to, float share) {
		int red = Math.round(Mth.lerp(share, from >> 16 & 0xFF, to >> 16 & 0xFF)), green = Math.round(Mth.lerp(share, from >> 8 & 0xFF, to >> 8 & 0xFF)),
			blue = Math.round(Mth.lerp(share, from & 0xFF, to & 0xFF));
		return from & 0xFF000000 | red << 16 | green << 8 | blue;
	}

	/** From 0 to 1, and without edges. */
	private static float noise(float x, float z) {
		int cx = Mth.floor(x), cz = Mth.floor(z);
		float fx = x - cx, fz = z - cz;
		fx = fx * fx * (3 - 2 * fx);
		fz = fz * fz * (3 - 2 * fz);
		return Mth.lerp(fz, Mth.lerp(fx, roll(cx, cz), roll(cx + 1, cz)), Mth.lerp(fx, roll(cx, cz + 1), roll(cx + 1, cz + 1)));
	}

	private static float roll(int x, int z) {
		int h = x * 0x9E3779B1 ^ z * 0x85EBCA77;
		h = (h ^ h >>> 15) * 0x2C1B3C6D;
		return ((h ^ h >>> 13) & 0xFFFF) / 65535F;
	}

	// --- What falls from the trees -----------------------------------------------------------------------------------

	private static void fall(ClientLevel level) {
		Minecraft client = Minecraft.getInstance();
		if (!now.on() || client.player == null || now.season() != Season.AUTUMN && now.season() != Season.SPRING) return;
		RandomSource random = level.getRandom();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < SPOTS; i++) {
			pos.set(client.player.getBlockX() + random.nextInt(2 * AROUND + 1) - AROUND, client.player.getBlockY() + random.nextInt(AROUND) - 2,
				client.player.getBlockZ() + random.nextInt(2 * AROUND + 1) - AROUND);
			BlockState state = level.getBlockState(pos);
			if (!(state.getBlock() instanceof LeavesBlock) || state.is(Blocks.SPRUCE_LEAVES) || !level.getBlockState(pos.below()).isAir() || !Seasons.hasWinter(level.getBiome(pos))) continue;
			double x = pos.getX() + random.nextDouble(), y = pos.getY() - 0.05, z = pos.getZ() + random.nextDouble();
			if (now.season() == Season.AUTUMN) {
				level.addParticle(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, level.getClientLeafTintColor(pos)), x, y, z, 0, 0, 0);
			} else if (now.half() == 0 && noise(pos.getX() / 5F + 400, pos.getZ() / 5F - 300) > 0.68F) {
				level.addParticle(ParticleTypes.CHERRY_LEAVES, x, y, z, 0, 0, 0);
			}
		}
	}
}
