package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.gwmandrona.dfworlds.ui.WorldSketch;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

/** The world map as a texture on the graphics card, for as long as the map is open. */
final class SketchTexture implements AutoCloseable {
	private static final Identifier LOCATION = Identifier.fromNamespaceAndPath("dfworlds", "world_sketch");
	private final TextureResources resources;

	SketchTexture(WorldSketch sketch) {
		try (NativeImage image = new NativeImage(sketch.width(), sketch.height(), false)) {
			for (int y = 0; y < sketch.height(); y++) {
				for (int x = 0; x < sketch.width(); x++) {
					image.setPixel(x, y, sketch.pixels()[y * sketch.width() + x]);
				}
			}
			resources = TextureResources.from2dImage(() -> "Dwarf Fortress world map", image);
		}
		Minecraft.getInstance().getTextureManager().registerProvider(LOCATION, new ExternalTextureProvider(resources));
	}

	Identifier location() {
		return LOCATION;
	}

	@Override
	public void close() {
		Minecraft.getInstance().getTextureManager().release(LOCATION);
		resources.close();
	}
}
