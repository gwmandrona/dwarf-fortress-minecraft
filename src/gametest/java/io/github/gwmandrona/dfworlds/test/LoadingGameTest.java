package io.github.gwmandrona.dfworlds.test;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Runs inside a real Minecraft server, so it also proves that the mod loads. */
public class LoadingGameTest {
	@GameTest
	public void worldIsLoaded(GameTestHelper helper) {
		DfWorld world = DfWorldsMod.world();
		if (world.width() <= 0 || world.sites().isEmpty()) {
			throw new IllegalStateException("The Dwarf Fortress world did not load");
		}
		helper.succeed();
	}
}
