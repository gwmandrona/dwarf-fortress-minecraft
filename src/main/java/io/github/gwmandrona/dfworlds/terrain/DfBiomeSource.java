package io.github.gwmandrona.dfworlds.terrain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.NoiseBiomeResolver;

/** Gives each place the Minecraft biome that stands for its Dwarf Fortress biome. */
final class DfBiomeSource extends BiomeSource {
	static final MapCodec<DfBiomeSource> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		RegistryOps.retrieveGetter(Registries.BIOME),
		Codec.STRING.fieldOf("export").forGetter(source -> source.export),
		Codec.BOOL.optionalFieldOf("real_rock", false).forGetter(source -> source.realRock),
		Codec.INT.optionalFieldOf("land", DfTerrain.FIRST_LAND).forGetter(source -> source.land)
	).apply(i, DfBiomeSource::new));

	private final String export;
	private final boolean realRock;
	private final int land;
	private final Map<String, Holder<Biome>> biomes = new HashMap<>();

	DfBiomeSource(HolderGetter<Biome> registry, String export, boolean realRock, int land) {
		this.export = export;
		this.realRock = realRock;
		this.land = land;
		for (String id : BiomeMapper.of(land)) {
			biomes.put(id, registry.getOrThrow(ResourceKey.create(Registries.BIOME, Identifier.parse(id))));
		}
	}

	Holder<Biome> biome(String id) {
		return biomes.get(id);
	}

	@Override
	protected MapCodec<? extends BiomeSource> codec() {
		return CODEC;
	}

	@Override
	protected Stream<Holder<Biome>> collectPossibleBiomes() {
		return biomes.values().stream();
	}

	@Override
	public NoiseBiomeResolver createResolver(Climate.Sampler sampler) {
		DfTerrain terrain = ExportTerrain.load(export, realRock, land).terrain();
		// Biomes are asked for one height at a time, so remember the last column.
		ThreadLocal<Last> last = ThreadLocal.withInitial(Last::new);
		return (quartX, quartY, quartZ) -> {
			int x = QuartPos.toBlock(quartX) + 2;
			int y = QuartPos.toBlock(quartY) + 2;
			int z = QuartPos.toBlock(quartZ) + 2;
			Last memory = last.get();
			if (memory.column == null || memory.x != x || memory.z != z) {
				memory.x = x;
				memory.z = z;
				memory.column = terrain.column(x, z);
			}
			return biomes.get(terrain.biomeAt(x, y, z, memory.column));
		};
	}

	private static final class Last {
		int x;
		int z;
		Column column;
	}
}
