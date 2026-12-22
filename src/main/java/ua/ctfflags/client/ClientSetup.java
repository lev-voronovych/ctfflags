package ua.ctfflags.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import ua.ctfflags.CtfFlags;
import ua.ctfflags.FlagBlock;
import ua.ctfflags.FlagColor;
import ua.ctfflags.Network;

@Mod.EventBusSubscriber(modid = CtfFlags.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CtfFlags.FLAG_ENTITY.get(), FlagRenderer::new);
    }

    @SubscribeEvent
    public static void colors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> tint == 0 ? state.getValue(FlagBlock.COLOR).rgb : -1,
                CtfFlags.FLAG.get());
    }

    @SubscribeEvent
    public static void overlays(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("capture", (gui, graphics, partialTick, width, height) -> drawHud(graphics, width));
    }

    private static void drawHud(GuiGraphics g, int width) {
        Network.Hud hud = ClientHandlers.hud;
        if (!hud.visible() || Minecraft.getInstance().options.hideGui) return;
        Font font = Minecraft.getInstance().font;
        int color = 0xFF000000 | FlagColor.byId(hud.color()).rgb;
        int w = 182, x = (width - w) / 2, y = 24;
        g.fill(x - 4, y - 4, x + w + 4, y + 34, 0xA0000000);
        g.drawCenteredString(font, Component.translatable("ctfflags.hud.title", hud.name(), hud.owner()),
                width / 2, y, 0xFFFFFF);
        g.fill(x, y + 12, x + w, y + 18, 0xFF404040);
        g.fill(x, y + 12, x + w * hud.percent() / 100, y + 18, color);
        g.renderOutline(x - 1, y + 11, w + 2, 8, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("ctfflags.hud." + hud.state(), hud.percent()),
                width / 2, y + 22, 0xDDDDDD);
    }

    /** Окремий клас для ігрової шини: скидає HUD після виходу з сервера. */
    @Mod.EventBusSubscriber(modid = CtfFlags.ID, value = Dist.CLIENT)
    public static final class Game {
        @SubscribeEvent
        public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
            ClientHandlers.hud = Network.Hud.hidden();
        }
    }
}
