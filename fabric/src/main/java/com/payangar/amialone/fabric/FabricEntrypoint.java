package com.payangar.amialone.fabric;

import com.payangar.amialone.CommonEntrypoint;
import com.payangar.amialone.behaviour.Beds;
import com.payangar.amialone.behaviour.CompanionBrain;
import com.payangar.amialone.companion.Companions;
import com.payangar.amialone.debug.Debug;
import com.payangar.amialone.vendor.network.FabricNetwork;
import net.fabricmc.api.ModInitializer;

/** Fabric's entrypoint, named in the generated fabric.mod.json. */
public final class FabricEntrypoint implements ModInitializer {
    @Override
    public void onInitialize() {
        FabricNetwork.register(CommonEntrypoint.NETWORK);
        CommonEntrypoint.init();
        CompanionBrain.register();
        Companions.register();
        Beds.register();
        Debug.register();
        com.payangar.amialone.spike.BedWaypointSpike.register();
    }
}
