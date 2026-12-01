package id.yudistira.pocong.client;

import com.mojang.blaze3d.vertex.PoseStack;
import id.yudistira.pocong.PocongEntity;
import id.yudistira.pocong.PocongMod;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

public class PocongRenderer extends MobRenderer<PocongEntity, PocongModel<PocongEntity>> {
	private static final ResourceLocation TEXTURE = PocongMod.id("textures/entity/pocong.png");

	public PocongRenderer(EntityRendererProvider.Context context) {
		super(context, new PocongModel<>(context.bakeLayer(PocongModel.LAYER)), 0.5f);
		this.addLayer(new PocongEyesLayer(this));
	}

	@Override
	public ResourceLocation getTextureLocation(PocongEntity entity) {
		return TEXTURE;
	}

	@Override
	protected void scale(PocongEntity entity, PoseStack poseStack, float partialTickTime) {
		poseStack.scale(0.9f, 0.9f, 0.9f);
	}

	/** Mata merah menyala (tetap terang di kegelapan). */
	private static class PocongEyesLayer extends EyesLayer<PocongEntity, PocongModel<PocongEntity>> {
		private static final RenderType EYES =
				RenderType.eyes(PocongMod.id("textures/entity/pocong_eyes.png"));

		PocongEyesLayer(RenderLayerParent<PocongEntity, PocongModel<PocongEntity>> parent) {
			super(parent);
		}

		@Override
		public RenderType renderType() {
			return EYES;
		}
	}
}
