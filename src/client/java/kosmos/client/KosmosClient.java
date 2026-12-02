package kosmos.client;

import kosmos.Kosmos;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class KosmosClient implements ClientModInitializer {
	@Override public void onInitializeClient() { EntityRendererRegistry.register(Kosmos.BODY, BodyRenderer::new); }
}
