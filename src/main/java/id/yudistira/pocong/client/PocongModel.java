package id.yudistira.pocong.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import id.yudistira.pocong.PocongEntity;
import id.yudistira.pocong.PocongMod;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * Model 3D pocong: kain kafan tinggi, diikat di pergelangan, tengah, leher
 * dan atas kepala (simpul), dengan tangan menyilang di dada.
 * Tekstur 128x64.
 */
public class PocongModel<T extends PocongEntity> extends EntityModel<T> {
	public static final ModelLayerLocation LAYER =
			new ModelLayerLocation(PocongMod.id("pocong"), "main");

	private final ModelPart root;
	private final ModelPart body;
	private final ModelPart head;
	private final ModelPart knot;

	public PocongModel(ModelPart root) {
		this.root = root;
		this.body = root.getChild("body");
		this.head = body.getChild("head");
		this.knot = head.getChild("knot");
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition rootDef = mesh.getRoot();

		PartDefinition body = rootDef.addOrReplaceChild("body", CubeListBuilder.create()
				.texOffs(0, 0).addBox(-5.0f, -4.0f, -5.0f, 10.0f, 4.0f, 10.0f)       // ujung kain bawah (melebar)
				.texOffs(0, 14).addBox(-4.5f, -6.0f, -4.5f, 9.0f, 2.0f, 9.0f)        // ikatan pergelangan
				.texOffs(0, 25).addBox(-4.0f, -16.0f, -4.0f, 8.0f, 10.0f, 8.0f)      // badan bawah
				.texOffs(0, 43).addBox(-4.5f, -18.0f, -4.5f, 9.0f, 2.0f, 9.0f)       // ikatan tengah
				.texOffs(44, 0).addBox(-5.0f, -28.0f, -4.0f, 10.0f, 10.0f, 8.0f)     // dada
				.texOffs(44, 18).addBox(-4.5f, -30.0f, -4.5f, 9.0f, 2.0f, 9.0f)      // ikatan leher
				.texOffs(84, 8).addBox(-3.0f, -26.0f, -5.0f, 6.0f, 3.0f, 1.0f),      // tangan menyilang
				PartPose.offset(0.0f, 24.0f, 0.0f));

		PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create()
				.texOffs(44, 29).addBox(-4.0f, -8.0f, -4.0f, 8.0f, 8.0f, 8.0f)       // kepala
				.texOffs(44, 45).addBox(-3.0f, -10.0f, -3.0f, 6.0f, 2.0f, 6.0f),     // ikatan atas kepala
				PartPose.offset(0.0f, -30.0f, 0.0f));

		head.addOrReplaceChild("knot", CubeListBuilder.create()
				.texOffs(84, 0).addBox(-2.0f, -4.0f, -2.0f, 4.0f, 4.0f, 4.0f),       // simpul kain
				PartPose.offsetAndRotation(0.0f, -10.0f, 0.0f, 0.0f, 0.0f, 0.35f));

		return LayerDefinition.create(mesh, 128, 64);
	}

	@Override
	public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks,
						  float netHeadYaw, float headPitch) {
		int state = entity.getPocongState();
		float side = (entity.getId() % 2 == 0) ? 1.0f : -1.0f;
		float headYaw = Mth.clamp(netHeadYaw, -45.0f, 45.0f) * ((float) Math.PI / 180.0f);

		switch (state) {
			case PocongEntity.STATE_CHASE -> {
				// Condong ke depan saat melompat, kepala tersentak-sentak.
				float hop = (float) Mth.clamp(entity.getDeltaMovement().y, -0.5, 0.5);
				this.body.xRot = hop * 0.8f + 0.18f;
				this.body.zRot = Mth.sin(ageInTicks * 0.5f) * 0.05f;
				this.head.yRot = headYaw + Mth.sin(ageInTicks * 1.9f) * 0.10f;
				this.head.xRot = headPitch * ((float) Math.PI / 180.0f) * 0.5f + 0.25f;
				this.head.zRot = 0.2f * side + Mth.sin(ageInTicks * 2.3f) * 0.08f;
				this.knot.zRot = 0.35f + Mth.sin(ageInTicks * 0.6f) * 0.25f;
			}
			case PocongEntity.STATE_AMBUSH, PocongEntity.STATE_SCARED, PocongEntity.STATE_CURSE -> {
				// Kaku menatap lurus, kepala miring & gemetar.
				this.body.xRot = -0.08f;
				this.body.zRot = 0.0f;
				this.head.yRot = headYaw + Mth.sin(ageInTicks * 2.7f) * 0.05f;
				this.head.xRot = -0.12f;
				this.head.zRot = 0.45f * side + Mth.sin(ageInTicks * 3.1f) * 0.04f;
				this.knot.zRot = 0.35f;
			}
			default -> {
				// PEEK / BEDSIDE: badan miring seperti mengintip dari balik sesuatu, kepala miring ekstrem.
				this.body.xRot = 0.0f;
				this.body.zRot = 0.26f * side + Mth.sin(ageInTicks * 0.05f) * 0.01f;
				this.head.yRot = headYaw;
				this.head.xRot = 0.12f;
				this.head.zRot = 0.6f * side + Mth.sin(ageInTicks * 0.07f) * 0.03f;
				this.knot.zRot = 0.35f + Mth.sin(ageInTicks * 0.2f) * 0.1f;
			}
		}
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
		this.root.render(poseStack, buffer, packedLight, packedOverlay, color);
	}
}
