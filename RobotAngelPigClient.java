package dev.robotpig.client;

import dev.robotpig.RobotAngelPig;
import dev.robotpig.RobotPigEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.option.KeyBinding;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import java.util.Random;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import org.lwjgl.glfw.GLFW;

public class RobotAngelPigClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyBinding flip = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.robot_angel_pig.flip",
            InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.robot_angel_pig"));
        EntityModelLayerRegistry.registerModelLayer(RobotPigModel.LAYER, RobotPigModel::getTexturedModelData);
        EntityRendererRegistry.register(RobotAngelPig.ROBOT_PIG, RobotPigRenderer::new);

        // Screen effect while the rockets are on: streaks and darkened edges.
        HudRenderCallback.EVENT.register((matrices, tickDelta) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (mc.player == null || !(mc.player.getVehicle() instanceof RobotPigEntity pig) || pig.boost < 0.1f) return;
            int w = mc.getWindow().getScaledWidth(), h = mc.getWindow().getScaledHeight();
            float power = pig.boost * (pig.hasTurbo() ? 1f : 0.6f);
            for (int i = 0; i < 8; i++) {
                int edge = (int) (power * (8 - i) * 6) << 24;
                int a = i * 5, b = a + 5;
                DrawableHelper.fill(matrices, a, 0, b, h, edge);
                DrawableHelper.fill(matrices, w - b, 0, w - a, h, edge);
            }
            Random random = new Random(mc.player.age);
            int color = ((int) (power * 110) << 24) | 0xFFFFFF;
            for (int i = 0; i < 40; i++) {
                int length = 20 + random.nextInt(w / 6 + 1);
                int x = random.nextBoolean() ? 0 : w - length;
                int y = random.nextInt(h);
                DrawableHelper.fill(matrices, x, y, x + length, y + 1, color);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean flipPressed = false;
            while (flip.wasPressed()) flipPressed = true;
            if (client.player == null || !(client.player.getVehicle() instanceof RobotPigEntity pig)
                    || pig.getPrimaryPassenger() != client.player) return;
            boolean free = client.currentScreen == null;
            pig.setInput(free && client.options.forwardKey.isPressed(), free && client.options.backKey.isPressed(),
                free && client.options.leftKey.isPressed(), free && client.options.rightKey.isPressed(),
                free && client.options.jumpKey.isPressed(), free && client.options.sneakKey.isPressed(),
                free && flipPressed);
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeFloat(pig.pose);
            buf.writeFloat(pig.roll);
            buf.writeFloat(pig.thrust);
            buf.writeFloat(pig.boost);
            ClientPlayNetworking.send(RobotAngelPig.POSE_PACKET, buf);
        });
    }
}
