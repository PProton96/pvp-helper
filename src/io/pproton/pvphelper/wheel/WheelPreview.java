package io.pproton.pvphelper.wheel;

import arc.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.*;

import static mindustry.Vars.*;

/**
 * A still copy of the in-game wheel at its real size, drawn over everything while the editor's size sliders
 * are dragged. The editor itself keeps its big hexagon and just fades out meanwhile, so the player sees the
 * size they will actually get in game.
 */
public class WheelPreview{
    private static @Nullable WidgetGroup root;
    private static @Nullable HexWheel wheel;
    private static @Nullable Table panel;
    private static final Vec2 tmp = new Vec2();

    //what the current panel was built for, so it's rebuilt only when something changed
    private static int builtBundle = -1, builtWheel = -1, builtTile = -1;
    private static boolean builtNames;
    private static int builtGrid = -1;

    /** Shows (or updates) the preview with this bundle's panel open. Call every frame while previewing. */
    public static void show(int bundle){
        if(root == null){
            root = new WidgetGroup();
            root.setFillParent(true);
            root.touchable = Touchable.disabled;
            wheel = new HexWheel();
            wheel.tracking = false;
            wheel.icons = i -> WheelData.active().bundles[i].icon;
            wheel.label = WheelData::displayName;
            root.addChild(wheel);
        }
        //on top of the editor dialog
        if(root.parent == null || root.getZIndex() != Core.scene.root.getChildren().size - 1) Core.scene.add(root);

        int wheelScale = Core.settings.getInt(WheelSettings.wheelScaleSetting, WheelSettings.uiScale());
        int tileScale = Core.settings.getInt(WheelSettings.tileScaleSetting, WheelSettings.uiScale());
        boolean names = WheelSettings.namesAlways();
        int grid = WheelSettings.columns() * 10 + WheelSettings.rows();

        wheel.scale = WheelSettings.wheelFactor();
        wheel.selected = wheel.hovered = bundle;
        float size = wheel.getPrefWidth();
        wheel.setSize(size);
        wheel.setPosition(Core.scene.getWidth() / 2f - size / 2f, Core.scene.getHeight() / 2f - size / 2f);

        if(panel == null || bundle != builtBundle || wheelScale != builtWheel || tileScale != builtTile || names != builtNames || grid != builtGrid){
            if(panel != null) panel.remove();
            panel = SchematicWheel.buildPanel(sample(bundle), null);
            panel.touchable = Touchable.disabled;
            root.addChild(panel);
            builtBundle = bundle;
            builtWheel = wheelScale;
            builtTile = tileScale;
            builtNames = names;
            builtGrid = grid;
        }
        panel.pack();
        wheel.panelOrigin(bundle, panel.getWidth(), panel.getHeight(), tmp);
        panel.setPosition(tmp.x, tmp.y);
    }

    public static void hide(){
        if(root != null) root.remove();
        if(panel != null){
            panel.remove();
            panel = null;
        }
        builtBundle = -1;
    }

    /** The bundle's schematics; an empty bundle borrows some, so there is still something to judge the size by. */
    private static Seq<Schematic> sample(int bundle){
        Seq<Schematic> list = WheelData.resolve(WheelData.active().bundles[bundle]);
        if(list.isEmpty()){
            for(WheelData.Bundle other : WheelData.active().bundles){
                list = WheelData.resolve(other);
                if(list.any()) break;
            }
        }
        if(list.isEmpty()) list = schematics.all().copy();
        int max = WheelTiles.columns() * WheelTiles.visibleRows();
        if(list.size > max) list.truncate(max);
        return list;
    }
}
