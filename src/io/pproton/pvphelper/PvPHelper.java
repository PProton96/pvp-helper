package io.pproton.pvphelper;

import arc.*;
import arc.util.*;
import io.pproton.pvphelper.features.*;
import io.pproton.pvphelper.punish.*;
import io.pproton.pvphelper.ui.*;
import io.pproton.pvphelper.wheel.*;
import mindustry.game.EventType.*;
import mindustry.mod.*;

/**
 * PvP Helper — a client-side training aid for Mindustry PvP.
 *
 * The mod is marked {@code hidden} in mod.hjson, so it never affects multiplayer
 * compatibility and works on vanilla servers. Because of that it must never
 * register content (blocks, units, items...): everything it does is UI, overlays
 * and analysis on the local client.
 */
public class PvPHelper extends Mod{

    public PvPHelper(){
        Log.info("[PvP Helper] Loaded.");

        //keybinds must exist before the game builds its Controls dialog
        WheelKeys.register();

        Events.on(ClientLoadEvent.class, e -> {
            EuiSchematics.init();
            WheelSettings.init();
            PvPSettings.init();
            MinimapUnits.install();
            MinimapScale.apply();
            MinimapScrollZoom.apply();
            MinimapPosition.init();
            WheelKeys.load();
            SchematicWheel.init();
            WheelServers.init();
            MinimapControl.init();
        });
    }
}
