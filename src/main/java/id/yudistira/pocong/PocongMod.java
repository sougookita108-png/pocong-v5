package id.yudistira.pocong;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;

public class PocongMod implements ModInitializer {
	public static final String MOD_ID = "pocong_horror";

	public static ResourceLocation id(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}

	public static final EntityType<PocongEntity> POCONG = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			id("pocong"),
			EntityType.Builder.of(PocongEntity::new, MobCategory.MONSTER)
					.sized(0.65f, 2.5f)
					.clientTrackingRange(10)
					.build("pocong"));

	public static final Item POCONG_SPAWN_EGG = Registry.register(
			BuiltInRegistries.ITEM,
			id("pocong_spawn_egg"),
			new SpawnEggItem(POCONG, 0xE8E3CF, 0x2B1B12, new Item.Properties()));

	@Override
	public void onInitialize() {
		FabricDefaultAttributeRegistry.register(POCONG, PocongEntity.createAttributes());

		// Pocong TIDAK spawn alami seperti mob biasa. Kemunculannya diatur HauntDirector (malam hari).
		HauntDirector.init();

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.SPAWN_EGGS)
				.register(entries -> entries.accept(POCONG_SPAWN_EGG));

		// Ritual doa: ucapan di chat dihitung saat pemain sedang terkena Kutukan Pocong.
		ServerMessageEvents.CHAT_MESSAGE.register((message, sender, params) ->
				PocongEntity.onPlayerChat(sender, message.signedContent()));

		PayloadTypeRegistry.playS2C().register(JumpscarePayload.TYPE, JumpscarePayload.CODEC);
	}
}
