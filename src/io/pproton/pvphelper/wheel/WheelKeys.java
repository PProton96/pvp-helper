package io.pproton.pvphelper.wheel;

import arc.input.*;

/**
 * Schematic wheel keybinds, shown in Settings → Controls under "PvP Helper".
 *
 * They must exist before the game builds its Controls dialog, so {@link #register()} is called
 * from the mod's constructor, not on ClientLoadEvent.
 */
public class WheelKeys{
    public static final String category = "pvphelper";

    /** Hold to show the wheel at the cursor. Ignored while the command-mode key (Shift) is held. */
    public static KeyBind wheel;
    /** Opens the wheel editor. */
    public static KeyBind editor;
    /** Switches to the next preset of the active group. */
    public static KeyBind cycle;
    /** Switches to the next group that has presets. */
    public static KeyBind group;

    private static boolean registered;

    public static void register(){
        if(registered) return;
        registered = true;
        wheel = KeyBind.add("pvphelper_wheel", KeyCode.g, category);
        editor = KeyBind.add("pvphelper_wheel_editor", KeyCode.unset, category);
        cycle = KeyBind.add("pvphelper_wheel_cycle", KeyCode.unset, category);
        group = KeyBind.add("pvphelper_wheel_group", KeyCode.unset, category);
        load();
    }

    /** Reads the player's saved bindings. */
    public static void load(){
        wheel.load();
        editor.load();
        cycle.load();
        group.load();
    }
}
