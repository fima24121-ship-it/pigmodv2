package dev.robotpig;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.world.biome.Biome;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.SpawnEggItem;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

public class RobotAngelPig implements ModInitializer {
    public static final String MOD_ID = "robot_angel_pig";
    public static final Identifier POSE_PACKET = new Identifier(MOD_ID, "flight_pose");
    public static EntityType<RobotPigEntity> ROBOT_PIG;

    public static Item TURBO_HELMET;

    @Override
    public void onInitialize() {
        ROBOT_PIG = Registry.register(Registry.ENTITY_TYPE, new Identifier(MOD_ID, "robot_pig"),
            FabricEntityTypeBuilder.<RobotPigEntity>create(SpawnGroup.CREATURE, RobotPigEntity::new)
                .dimensions(EntityDimensions.fixed(0.9f, 0.9f))
                .trackRangeBlocks(128).trackedUpdateRate(2).build());
        FabricDefaultAttributeRegistry.register(ROBOT_PIG, PigEntity.createPigAttributes());
        Registry.register(Registry.ITEM, new Identifier(MOD_ID, "robot_pig_spawn_egg"),
            new SpawnEggItem(ROBOT_PIG, 0xF2F4F7, 0x3D4B5C, new Item.Settings().group(ItemGroup.MISC)));

        TURBO_HELMET = Registry.register(Registry.ITEM, new Identifier(MOD_ID, "turbo_helmet"),
            new Item(new Item.Settings().group(ItemGroup.MISC).maxCount(1)));
        BiomeModifications.addSpawn(BiomeSelectors.categories(Biome.Category.PLAINS, Biome.Category.SAVANNA),
            SpawnGroup.CREATURE, ROBOT_PIG, 6, 1, 2);

        // The rider's client simulates flight (like vanilla mounts). The server only
        // relays the pose so that other players see the same animation.
        ServerPlayNetworking.registerGlobalReceiver(POSE_PACKET, (server, player, handler, buf, sender) -> {
            float pitch = buf.readFloat();
            float roll = buf.readFloat();
            float thrust = buf.readFloat();
            float boost = buf.readFloat();
            server.execute(() -> {
                if (player.getVehicle() instanceof RobotPigEntity pig && pig.getPrimaryPassenger() == player
                        && Float.isFinite(pitch) && Float.isFinite(roll) && Float.isFinite(thrust) && Float.isFinite(boost)) {
                    pig.setSyncedPose(pitch, roll, thrust, boost);
                }
            });
        });
    }
}
