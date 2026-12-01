package id.yudistira.pocong.client;

import id.yudistira.pocong.JumpscarePayload;
import id.yudistira.pocong.PocongMod;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class PocongClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		EntityRendererRegistry.register(PocongMod.POCONG, PocongRenderer::new);
		EntityModelLayerRegistry.registerModelLayer(PocongModel.LAYER, PocongModel::createBodyLayer);

		ClientPlayNetworking.registerGlobalReceiver(JumpscarePayload.TYPE,
				(payload, context) -> JumpscareHud.trigger(payload.variant()));

		ClientTickEvents.END_CLIENT_TICK.register(client -> JumpscareHud.tick());
		HudRenderCallback.EVENT.register(JumpscareHud::render);
	}
}
