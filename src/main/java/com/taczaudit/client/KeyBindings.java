package com.taczaudit.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** 按键绑定：U 打开审计 GUI。 */
@Mod.EventBusSubscriber(modid = TaczAuditClient.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class KeyBindings {
    public static final KeyMapping OPEN_GUI = new KeyMapping(
            "key.taczaudit.gui", InputConstants.KEY_U, "TACZ Audit");

    private KeyBindings() {
    }

    @SubscribeEvent
    public static void onRegisterKeyBindings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_GUI);
    }
}
