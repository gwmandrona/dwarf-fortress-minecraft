package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.cavern.CavernPeople;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

/** What the animal peoples of the caverns look like. The pictures come from tools/make_plants.py. */
public final class TribeSkins {
	private static final RenderStateDataKey<CavernPeople> KEY = RenderStateDataKey.create(() -> "dfworlds cavern people");
	private static final Map<CavernPeople, Identifier> SKINS = new EnumMap<>(CavernPeople.class);

	static {
		for (CavernPeople people : CavernPeople.values()) {
			SKINS.put(people, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "textures/entity/tribe/" + people.name().toLowerCase(Locale.ROOT) + ".png"));
		}
	}

	private TribeSkins() {
	}

	/** @param people null for an ordinary illager */
	public static void remember(EntityRenderState state, CavernPeople people) {
		state.setData(KEY, people);
	}

	/** The skin of whoever this is, or null for an ordinary illager. */
	public static Identifier of(EntityRenderState state) {
		CavernPeople people = state.getData(KEY);
		return people == null ? null : SKINS.get(people);
	}
}
