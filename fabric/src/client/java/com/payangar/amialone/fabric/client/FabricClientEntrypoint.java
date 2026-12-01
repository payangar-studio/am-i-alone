package com.payangar.amialone.fabric.client;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.behaviour.BedOwnerInfo;
import com.payangar.amialone.behaviour.HomeInfo;
import com.payangar.amialone.client.ClientEntrypoint;
import com.payangar.amialone.client.behaviour.BedTooltip;
import com.payangar.amialone.client.behaviour.HomeGlow;
import com.payangar.amialone.companion.CompanionAttributeValues;
import com.payangar.amialone.companion.CompanionMenu;
import com.payangar.amialone.companion.CompanionViewMenu;
import com.payangar.amialone.vendor.network.FabricNetworkClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.resources.Identifier;

/** Fabric's client entrypoint, named in the generated fabric.mod.json. */
public final class FabricClientEntrypoint implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        FabricNetworkClient.register(CommonEntrypoint.NETWORK);
        ClientEntrypoint.init();
        // The companion's attribute values, for the screen open on it.
        ClientPlayNetworking.registerGlobalReceiver(CompanionAttributeValues.TYPE, (message, context) -> {
            if (context.player().containerMenu instanceof CompanionViewMenu menu) {
                menu.receive(message);
            }
        });
        // The companion's home, for its screen open on it; its bed shown in the world.
        ClientPlayNetworking.registerGlobalReceiver(HomeInfo.TYPE, (message, context) -> {
            if (context.player().containerMenu instanceof CompanionMenu menu) {
                menu.receive(message);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(HomeGlow.INSTANCE::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(HomeGlow.INSTANCE::submit);
        // Whose bed the crosshair is on.
        ClientTickEvents.END_CLIENT_TICK.register(BedTooltip.INSTANCE::tick);
        ClientPlayNetworking.registerGlobalReceiver(
                BedOwnerInfo.TYPE, (message, context) -> BedTooltip.INSTANCE.receive(context.client(), message));
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath(CommonEntrypoint.MOD_ID, "bed_tooltip"),
                BedTooltip.INSTANCE);
    }
}
