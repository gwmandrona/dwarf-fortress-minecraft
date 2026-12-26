package io.github.gwmandrona.dfworlds.creature;

import net.minecraft.server.level.ServerPlayer;

/** Something that is described to whoever sees it for the first time. */
interface Marvel {
	void showTo(ServerPlayer player);
}
