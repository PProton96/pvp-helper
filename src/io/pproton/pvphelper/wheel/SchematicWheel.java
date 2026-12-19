package io.pproton.pvphelper.wheel;

import arc.*;
import arc.graphics.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.game.*;
import mindustry.input.*;
import mindustry.ui.*;

import static mindustry.Vars.*;

/**
 * The in-game schematic wheel (replaces Scheme Size's, which is broken in the current port), plus the polling of
 * the wheel's keybinds.
 *
 * Hold {@link WheelKeys#wheel} to show a {@link HexWheel} at the cursor; hovering one of its corners shows that
 * bundle's schematics in a scrolling panel beside it, and clicking a tile starts placing the schematic. The wheel
 * itself is not touchable (it never blocks the world), only the panel is.
 *
 * Keys are polled from {@link Trigger#update}, which Logic fires every frame, also in the main menu. That is
 * what lets the editor key work outside a game. It also runs before the UI acts, so the "freeze" below takes
 * effect on the same frame the mouse enters the panel.
 */
public class SchematicWheel{
    /** Margin around the panel in which the wheel stops following the mouse, unscaled. */
    private static final float freezeMargin = 8f;
    private static final float toastTime = 2f;

    private static WidgetGroup root;
    private static HexWheel wheel;
    private static @Nullable Table panel;

    private static boolean open;
    /** Bundle the panel currently shows; -1 for none, -2 to force a rebuild. */
    private static int shownBundle = -1;
    /** Frames until the wheel closes after a tile click. See {@link #pick}. */
    private static int closeDelay;

    /** Called once on ClientLoadEvent: builds the HUD wheel and starts polling the keybinds. */
    public static void init(){
        root = new WidgetGroup();
        root.name = "pvphelper/schematic-wheel";
        root.setFillParent(true);
        root.touchable = Touchable.childrenOnly;
        ui.hudGroup.addChild(root);

        wheel = new HexWheel();
        wheel.tracking = true;
        wheel.icons = i -> WheelData.active().bundles[i].icon;
        wheel.label = WheelData::displayName;
        //never blocks the world; the panel is the only clickable part
        wheel.touchable = Touchable.disabled;

        Events.run(Trigger.update, SchematicWheel::update);
    }

    private static void update(){
        if(root == null || WheelKeys.wheel == null) return;

        if(closeDelay > 0 && --closeDelay == 0) close();

        if(open && (!Core.input.keyDown(WheelKeys.wheel) || !canStayOpen())){
            //"release" selection mode: letting go of the key over a schematic picks it
            if(closeDelay == 0 && canStayOpen() && WheelSettings.selectOnRelease()){
                Schematic hovered = hoveredSchematic();
                if(hovered != null && state.rules.schematicsAllowed) control.input.useSchematic(hovered);
            }
            close();
        }

        boolean free = !Core.scene.hasField() && !Core.scene.hasDialog() && !(state.isGame() && ui.chatfrag.shown());

        if(free && Core.input.keyTap(WheelKeys.cycle)){
            WheelData.cyclePreset();
            switched();
        }

        if(free && Core.input.keyTap(WheelKeys.group)){
            WheelData.cycleGroup();
            switched();
        }

        if(free && Core.input.keyTap(WheelKeys.editor)){
            WheelEditor.open();
        }

        if(!open && !mobile && Core.input.keyTap(WheelKeys.wheel) && canOpen()){
            if(state.rules.schematicsAllowed){
                open();
            }else{
                ui.showInfoFade(Core.bundle.get("schematic.disabled"));
            }
        }

        if(open) updateOpen();
    }

    /** Conditions that must hold while the wheel is shown. Input locks (cutscenes, Punishment Learning) close it. */
    private static boolean canStayOpen(){
        return state.isGame() && ui.hudfrag.shown() && !Core.scene.hasDialog() && !Core.scene.hasField() && !control.input.locked()
            && !ui.chatfrag.shown() && !ui.minimapfrag.shown();
    }

    /**
     * Conditions to open the wheel. Command mode (Shift) is excluded on purpose: vanilla's "select all units" is
     * Shift + G, and the wheel must not pop up then.
     */
    private static boolean canOpen(){
        return canStayOpen() && !control.input.commandMode && !Core.input.keyDown(Binding.commandMode);
    }

    private static void open(){
        open = true;
        shownBundle = -1;
        wheel.hovered = -1;
        wheel.tracking = true;
        wheel.scale = WheelSettings.wheelFactor();

        float size = wheel.getPrefWidth();
        wheel.setSize(size);
        Vec2 pos = root.stageToLocalCoordinates(Tmp.v1.set(Core.input.mouseX(), Core.input.mouseY()));
        wheel.setPosition(pos.x - size / 2f, pos.y - size / 2f);
        root.addChild(wheel);
    }

    private static void close(){
        open = false;
        closeDelay = 0;
        shownBundle = -1;
        removePanel();
        wheel.remove();
    }

    private static void removePanel(){
        if(panel != null){
            panel.remove();
            panel = null;
        }
    }

    /** The active preset changed by a key: say which one it is now, and refresh an open wheel. */
    private static void switched(){
        toast();
        if(open) shownBundle = -2;
    }

    /** Shows "Schematic wheel: Group / Preset". Also used when a server binding switches the group. */
    static void toast(){
        String name = WheelData.displayName();
        String text = Core.bundle.has("pvphelper.wheel.cycled") ? Core.bundle.format("pvphelper.wheel.cycled", name) : "Schematic wheel: " + name;
        //the toast removes itself in the main menu, the fade works everywhere
        if(state.isGame()){
            ui.showInfoToast(text, toastTime);
        }else{
            ui.showInfoFade(text, toastTime);
        }
    }

    private static void updateOpen(){
        //Scheme Size's "freeze": don't switch bundles while the mouse is on its way into the panel
        wheel.tracking = true;
        if(panel != null){
            Vec2 origin = panel.localToStageCoordinates(Tmp.v1.set(0f, 0f));
            Tmp.r1.set(origin.x, origin.y, panel.getWidth(), panel.getHeight()).grow(Scl.scl(freezeMargin));
            if(Tmp.r1.contains(Core.input.mouseX(), Core.input.mouseY())) wheel.tracking = false;
        }

        if(wheel.hovered != shownBundle) showBundle(wheel.hovered);
    }

    private static void showBundle(int index){
        shownBundle = index;
        removePanel();
        if(index < 0) return;

        panel = buildPanel(WheelData.resolve(WheelData.active().bundles[index]), SchematicWheel::pick);
        root.addChild(panel);

        panel.pack();
        Vec2 pos = wheel.panelOrigin(index, panel.getWidth(), panel.getHeight(), Tmp.v1);
        root.stageToLocalCoordinates(pos);
        panel.setPosition(pos.x, pos.y);
    }

    /** A bundle's panel: a grid of tiles. {@code onPick} handles clicks; null makes it a still preview. */
    static Table buildPanel(Seq<Schematic> list, @Nullable arc.func.Cons<Schematic> onPick){
        Table table = new Table(Styles.black8);
        //a table with a background is not touchable by default, so clicks in its gaps would reach the world
        table.touchable = Touchable.enabled;

        if(list.isEmpty()){
            table.margin(8f);
            table.add(Core.bundle.get("pvphelper.wheel.empty", "Empty bundle"), Color.gray);
            return table;
        }

        //the pane is only as big as its content, up to the full size from WheelTiles
        float tile = WheelTiles.size() + WheelTiles.pad() * 2f;
        int cols = Math.min(list.size, WheelTiles.columns());
        int rows = Math.min((list.size + WheelTiles.columns() - 1) / WheelTiles.columns(), WheelTiles.visibleRows());
        boolean scrolls = list.size > WheelTiles.columns() * WheelTiles.visibleRows();
        //exactly the tiles, plus room for the scroll bar only when there is one; the table's margin equals a tile's
        //padding, so the gap at every edge matches the gap between two tiles
        float width = cols * tile + (scrolls ? WheelTiles.scrollbarRoom() : 0f);
        float height = rows * tile;
        table.margin(WheelTiles.pad());

        Table grid = new Table();
        grid.top().left();
        for(int i = 0; i < list.size; i++){
            Schematic schematic = list.get(i);

            Button button = new Button(Styles.clearNonei);
            WheelTiles.fill(button, schematic);
            button.userObject = schematic;
            if(onPick != null) button.clicked(() -> onPick.get(schematic));

            grid.add(button).size(WheelTiles.size()).pad(WheelTiles.pad());
            if((i + 1) % WheelTiles.columns() == 0) grid.row();
        }

        ScrollPane pane = new ScrollPane(grid, WheelTiles.paneStyle());
        //no scrolling at all when everything fits; otherwise rounding can make the grid a pixel taller than the
        //pane and bring up a scroll bar
        pane.setScrollingDisabled(true, !scrolls);
        pane.setFadeScrollBars(false);
        pane.setOverscroll(false, false);
        table.add(pane).size(width, height);
        return table;
    }

    /** The schematic of the panel tile under the mouse, or null. */
    private static @Nullable Schematic hoveredSchematic(){
        Element hit = Core.scene.hit(Core.input.mouseX(), Core.input.mouseY(), true);
        for(Element e = hit; e != null; e = e.parent){
            if(e.userObject instanceof Schematic schematic) return schematic;
        }
        return null;
    }

    /**
     * Starts placing a schematic. The wheel closes two frames later, not right now: the click's release would
     * otherwise reach the world input on the same frame (the UI no longer under the mouse) and act on it.
     */
    private static void pick(Schematic schematic){
        if(closeDelay > 0) return;

        if(state.rules.schematicsAllowed){
            control.input.useSchematic(schematic);
        }else{
            ui.showInfoFade(Core.bundle.get("schematic.disabled"));
        }
        closeDelay = 2;
    }
}
