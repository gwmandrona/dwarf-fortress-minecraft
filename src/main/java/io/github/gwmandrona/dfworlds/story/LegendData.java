package io.github.gwmandrona.dfworlds.story;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** What each player's character is called, who they were before, and where their statues and graves stand. History itself remembers the rest. */
final class LegendData extends SavedData {
	/**
	 * A character who is played no longer.
	 *
	 * @param figure who they are in history, or -1 if it stands still
	 * @param year   when their time as an adventurer ended
	 * @param died   false if they retired
	 * @param kept   what a retired one keeps for whoever comes after them
	 */
	record Past(String name, UUID account, int figure, int year, boolean died, List<ItemStack> kept) {
		static final Codec<Past> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.fieldOf("name").forGetter(Past::name),
			UUIDUtil.STRING_CODEC.fieldOf("account").forGetter(Past::account),
			Codec.INT.fieldOf("figure").forGetter(Past::figure),
			Codec.INT.fieldOf("year").forGetter(Past::year),
			Codec.BOOL.fieldOf("died").forGetter(Past::died),
			ItemStack.CODEC.listOf().optionalFieldOf("kept", List.of()).forGetter(Past::kept)
		).apply(i, Past::new));

		Past emptied() { return new Past(name, account, figure, year, died, List.of()); }
	}

	enum Kind { STATUE, GRAVE }

	/** @param pos  the block with the sign on it
	 *  @param site the town of a statue, or -1 */
	record Monument(Kind kind, String hero, int site, BlockPos pos) {
		static final Codec<Monument> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.xmap(Kind::valueOf, Kind::name).fieldOf("kind").forGetter(Monument::kind),
			Codec.STRING.fieldOf("hero").forGetter(Monument::hero),
			Codec.INT.optionalFieldOf("site", -1).forGetter(Monument::site),
			BlockPos.CODEC.fieldOf("pos").forGetter(Monument::pos)
		).apply(i, Monument::new));
	}

	private static final Codec<LegendData> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.STRING).optionalFieldOf("names", Map.of()).forGetter(d -> d.names),
		Past.CODEC.listOf().optionalFieldOf("past", List.of()).forGetter(d -> d.past),
		Monument.CODEC.listOf().optionalFieldOf("monuments", List.of()).forGetter(d -> d.monuments),
		Codec.unboundedMap(Codec.STRING, ResolvableProfile.CODEC).optionalFieldOf("faces", Map.of()).forGetter(d -> d.faces)
	).apply(i, LegendData::new));

	private static final SavedDataType<LegendData> TYPE = new SavedDataType<>(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "legends"), LegendData::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	/** Only for characters who are not called after their player's account. */
	private final Map<UUID, String> names;
	private final List<Past> past;
	private final List<Monument> monuments;
	/** By the name of the character, so that a statue looks like them even while nobody plays. */
	private final Map<String, ResolvableProfile> faces;

	private LegendData() { this(Map.of(), List.of(), List.of(), Map.of()); }

	private LegendData(Map<UUID, String> names, List<Past> past, List<Monument> monuments, Map<String, ResolvableProfile> faces) {
		this.names = new HashMap<>(names);
		this.past = new ArrayList<>(past);
		this.monuments = new ArrayList<>(monuments);
		this.faces = new HashMap<>(faces);
	}

	/** One for the whole save, whatever level is asked. */
	static LegendData of(ServerLevel level) { return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE); }

	Optional<String> name(UUID account) { return Optional.ofNullable(names.get(account)); }

	void name(UUID account, String name) {
		names.put(account, name);
		setDirty();
	}

	/** True for a name that somebody else goes by, or went by. */
	boolean isTaken(UUID account, String name) {
		return past.stream().anyMatch(p -> p.name().equalsIgnoreCase(name))
			|| names.entrySet().stream().anyMatch(e -> !e.getKey().equals(account) && e.getValue().equalsIgnoreCase(name));
	}

	/** Oldest first. */
	List<Past> past() { return List.copyOf(past); }
	List<Past> pastOf(UUID account) { return past.stream().filter(p -> p.account().equals(account)).toList(); }

	void add(Past character) {
		past.add(character);
		setDirty();
	}

	void change(Past before, Past after) {
		past.set(past.indexOf(before), after);
		setDirty();
	}

	List<Monument> monuments() { return List.copyOf(monuments); }

	void add(Monument monument) {
		monuments.add(monument);
		setDirty();
	}

	void face(String name, ResolvableProfile face) {
		if (!face.equals(faces.put(name, face))) setDirty();
	}

	Optional<ResolvableProfile> face(String name) { return Optional.ofNullable(faces.get(name)); }
}
