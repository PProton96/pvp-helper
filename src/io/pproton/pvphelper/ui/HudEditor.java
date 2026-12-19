package io.pproton.pvphelper.ui;

import arc.*;
import arc.func.*;
import arc.graphics.g2d.*;
import arc.input.*;
import arc.math.*;
import arc.math.geom.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import io.pproton.pvphelper.features.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;

import static mindustry.Vars.*;

/**
 * HUD layout editor: a transparent full-screen dialog over the game where HUD elements can be
 * dragged around. Editable elements ("targets") are the minimap block and, when it is unpinned,
 * Extended UI's schematics table. Right-click a target for its options.
 *
 * Snapping pulls a target to the screen edges and centre lines, and to the edges of the other
 * targets. Holding Shift while dragging inverts the snap setting for that drag.
 */
public class HudEditor extends Dialog{
    public static final String snapSetting = "pvphelper-editor-snap";
    public static final boolean snapDef = true;

    /** How close, in UI units, a target has to get to a snap line before it sticks to it. */
    private static final float snapDistance = 16f;

    private static @Nullable HudEditor instance;

    /** Something that can be dragged: its full-screen block, the element you grab, its saved position, and its menu. */
    private static class Target{
        final String name;
        final Table block;
        final Element anchor;
        final BlockPosition position;
        final Cons<Table> menu;
        final Rect content = new Rect(), anchorBounds = new Rect();

        Target(String name, Table block, Element anchor, BlockPosition position, Cons<Table> menu){
            this.name = name;
            this.block = block;
            this.anchor = anchor;
            this.position = position;
            this.menu = menu;

            BlockPosition.contentBounds(block, content);
            anchorBounds.set(BlockPosition.stageX(anchor), BlockPosition.stageY(anchor), anchor.getWidth(), anchor.getHeight());
        }
    }

    private final Table toolbar;
    private boolean toolbarAtTop = true;

    private final Seq<Target> targets = new Seq<>();
    private @Nullable Target dragTarget;
    /** Pointer position relative to the grabbed element's top-left corner, when the drag started. */
    private float grabX, grabY;
    /** Stage coordinates of the snap guides to draw; NaN when not snapped on that axis. */
    private float guideX = Float.NaN, guideY = Float.NaN;
    private float snapBest, snapValue, snapGuide;

    private @Nullable Table menu;
    /** Where the current menu was opened, so a sub-menu can replace it in place. */
    private float menuX, menuY;

    public static void open(){
        if(!state.isGame()){
            ui.showInfoToast(Core.bundle.get("pvphelper.editor.ingame"), 3f);
            return;
        }
        if(!Core.settings.getBool("minimap")){
            ui.showInfoToast(Core.bundle.get("pvphelper.editor.minimapoff"), 4f);
            return;
        }
        if(HudElements.minimap() == null || HudElements.minimapBlock() == null){
            ui.showInfoToast(Core.bundle.get("pvphelper.editor.notfound"), 3f);
            return;
        }

        if(instance == null) instance = new HudEditor();

        PvPSettings.page.hide();
        ui.settings.hide();
        if(ui.paused.isShown()) ui.paused.hide();
        //the HUD can be hidden with a key; the editor is useless without it
        ui.hudfrag.shown = true;

        instance.show();
    }

    private HudEditor(){
        super("", transparentStyle());
        setFillParent(true);
        //Dialog is movable by default, which would drag the whole overlay instead of the minimap
        setMovable(false);
        closeOnBack();

        clearChildren();
        toolbar = new Table(Styles.black6);
        toolbar.margin(10f);
        toolbar.defaults().pad(4f);
        toolbar.add("@pvphelper.editor.hint").color(Pal.lightishGray).padRight(12f);
        toolbar.check("@pvphelper.editor.snap", Core.settings.getBool(snapSetting, snapDef), value -> Core.settings.put(snapSetting, value)).padRight(8f);
        toolbar.button("@pvphelper.editor.reset", Icon.refresh, Styles.flatt, this::resetLayout).marginLeft(12f).marginRight(12f).height(44f).width(190f);
        toolbar.button("@pvphelper.editor.done", Icon.ok, Styles.flatt, this::hide).marginLeft(12f).marginRight(12f).height(44f).width(150f);
        add(toolbar).pad(12f);
        top();

        hidden(() -> {
            closeMenu();
            dragTarget = null;
            guideX = guideY = Float.NaN;
            //the menus here change settings, so the settings screen has to show the new values
            PvPSettings.refresh();
        });

        addListener(new InputListener(){
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, KeyCode button){
                //clicks on the toolbar and the menu are handled by their own widgets
                if(event.targetActor != HudEditor.this) return false;

                closeMenu();
                collectTargets();
                Target target = targetAt(x, y);
                if(target == null) return true;

                if(button == KeyCode.mouseRight){
                    openMenu(target, x, y);
                    return true;
                }

                if(pointer != 0 || dragTarget != null) return false;
                dragTarget = target;
                grabX = x - target.anchorBounds.x;
                grabY = y - (target.anchorBounds.y + target.anchorBounds.height);
                return true;
            }

            @Override
            public void touchDragged(InputEvent event, float x, float y, int pointer){
                if(dragTarget != null && pointer == 0) moveTo(dragTarget, x - grabX, y - grabY);
            }

            @Override
            public void touchUp(InputEvent event, float x, float y, int pointer, KeyCode button){
                if(pointer != 0) return;
                dragTarget = null;
                guideX = guideY = Float.NaN;
            }
        });
    }

    private void collectTargets(){
        targets.clear();

        Table minimapBlock = HudElements.minimapBlock();
        Minimap map = HudElements.minimap();
        if(minimapBlock != null && map != null && minimapBlock.visible){
            targets.add(new Target(Core.bundle.get("pvphelper.editor.minimap"), minimapBlock, map, MinimapPosition.position, this::minimapMenu));
        }

        Table schematics = EuiSchematics.table(), container = EuiSchematics.container();
        if(EuiSchematics.detached() && schematics.visible && container.visible){
            targets.add(new Target(Core.bundle.get("pvphelper.editor.schematics"), container, schematics, EuiSchematics.position, this::schematicsMenu));
        }
    }

    /** The topmost target under the given stage position. */
    private @Nullable Target targetAt(float x, float y){
        for(int i = targets.size - 1; i >= 0; i--){
            if(targets.get(i).content.contains(x, y)) return targets.get(i);
        }
        return null;
    }

    /**
     * Moves a target so the grabbed element's top-left corner lands at the given stage
     * coordinates, which keeps the point that was grabbed under the cursor. Everything else in
     * the target's block moves along, and the block's content is kept on screen.
     */
    private void moveTo(Target target, float anchorLeft, float anchorTop){
        Table block = target.block;
        float ox = BlockPosition.stageX(block), oy = BlockPosition.stageY(block);
        float areaW = block.getWidth(), areaH = block.getHeight(), blockTop = oy + areaH;
        float w = BlockPosition.contentWidth(block), h = BlockPosition.contentHeight(block);
        float freeW = BlockPosition.freeWidth(block), freeH = BlockPosition.freeHeight(block);

        //where the content has to go so the grabbed element lands under the cursor
        float left = anchorLeft - ox - BlockPosition.offsetLeft(block, target.anchor);
        float top = blockTop - anchorTop - BlockPosition.offsetTop(block, target.anchor);
        left = Mathf.clamp(left, 0f, freeW);
        top = Mathf.clamp(top, 0f, freeH);

        guideX = guideY = Float.NaN;

        boolean shift = Core.input.keyDown(KeyCode.shiftLeft) || Core.input.keyDown(KeyCode.shiftRight);
        if(Core.settings.getBool(snapSetting, snapDef) != shift){
            float range = Scl.scl(snapDistance);

            //horizontal: screen edges and centre, then the other targets' edges
            snapStart(left, range);
            trySnap(left, 0f, freeW, ox);
            trySnap(left, freeW, freeW, ox + areaW);
            trySnap(left, freeW / 2f, freeW, ox + areaW / 2f);
            for(Target other : targets){
                if(other.block == block) continue;
                float l = other.content.x, r = other.content.x + other.content.width;
                trySnap(left, l - ox, freeW, l);     //left edges line up
                trySnap(left, l - ox - w, freeW, l); //our right edge touches their left edge
                trySnap(left, r - ox, freeW, r);     //our left edge touches their right edge
                trySnap(left, r - ox - w, freeW, r); //right edges line up
            }
            left = snapValue;
            guideX = snapGuide;

            //vertical (measured down from the top): screen edges and centre, then the other targets' edges
            snapStart(top, range);
            trySnap(top, 0f, freeH, blockTop);
            trySnap(top, freeH, freeH, oy);
            trySnap(top, freeH / 2f, freeH, oy + areaH / 2f);
            for(Target other : targets){
                if(other.block == block) continue;
                float t = other.content.y + other.content.height, b = other.content.y;
                trySnap(top, blockTop - t, freeH, t);     //tops line up
                trySnap(top, blockTop - b, freeH, b);     //our top touches their bottom
                trySnap(top, blockTop - t - h, freeH, t); //our bottom touches their top
                trySnap(top, blockTop - b - h, freeH, b); //bottoms line up
            }
            top = snapValue;
            guideY = snapGuide;
        }

        target.position.set(
            freeW > 0f ? left / freeW : target.position.x(),
            freeH > 0f ? 1f - top / freeH : target.position.y()
        );
    }

    private void snapStart(float current, float range){
        snapBest = range;
        snapValue = current;
        snapGuide = Float.NaN;
    }

    /** Snaps to {@code candidate} if it is the closest so far, within range, and reachable (0..max). */
    private void trySnap(float current, float candidate, float max, float guide){
        if(candidate < 0f || candidate > max) return;
        float distance = Math.abs(current - candidate);
        if(distance < snapBest){
            snapBest = distance;
            snapValue = candidate;
            snapGuide = guide;
        }
    }

    private void resetLayout(){
        closeMenu();
        MinimapPosition.position.reset();
        EuiSchematics.position.reset();
        EuiSchematics.setPinned(EuiSchematics.pinDef);
    }

    //region context menus

    private void openMenu(Target target, float x, float y){
        openMenu(target.name, target.menu, x, y);
    }

    private void openMenu(String title, Cons<Table> builder, float x, float y){
        closeMenu();
        menuX = x;
        menuY = y;

        menu = new Table(Styles.black8);
        menu.margin(10f);
        menu.defaults().left().pad(3f);
        menu.add(title).color(Pal.accent).row();
        menu.image(Tex.whiteui, Pal.accent).height(2f).growX().padBottom(4f).row();
        builder.get(menu);
        menu.pack();

        //open down-right of the cursor, but stay on screen
        menu.setPosition(
            Mathf.clamp(x, 0f, Math.max(getWidth() - menu.getWidth(), 0f)),
            Mathf.clamp(y - menu.getHeight(), 0f, Math.max(getHeight() - menu.getHeight(), 0f))
        );
        addChild(menu);
    }

    /** A labelled slider for an int setting, e.g. "Unit size: 200%". */
    private void sliderRow(Table m, String setting, int def, int min, int max, int step, Intc changed){
        Label label = m.add("").get();
        m.row();

        Slider slider = new Slider(min, max, step, false);
        slider.setValue(Core.settings.getInt(setting, def));
        Runnable updateLabel = () -> label.setText(Core.bundle.get("setting." + setting + ".name") + ": " + (int)slider.getValue() + "%");
        updateLabel.run();
        slider.moved(value -> {
            Core.settings.put(setting, (int)value);
            if(changed != null) changed.get((int)value);
            updateLabel.run();
        });
        m.add(slider).width(260f).row();
    }

    private void closeMenu(){
        if(menu != null){
            menu.remove();
            menu = null;
        }
    }

    private void minimapMenu(Table m){
        sliderRow(m, MinimapScale.setting, MinimapScale.def, MinimapScale.min, MinimapScale.max, MinimapScale.step, MinimapScale::apply);

        m.check(Core.bundle.get("setting." + MinimapScrollZoom.setting + ".name"), Core.settings.getBool(MinimapScrollZoom.setting, MinimapScrollZoom.def), value -> {
            Core.settings.put(MinimapScrollZoom.setting, value);
            MinimapScrollZoom.apply(value);
        }).row();

        m.check(Core.bundle.get("setting." + MinimapViewBox.setting + ".name"), MinimapViewBox.enabled(),
            value -> Core.settings.put(MinimapViewBox.setting, value)).row();
        m.check(Core.bundle.get("setting." + MinimapViewBox.liveSetting + ".name"), MinimapViewBox.live(),
            value -> Core.settings.put(MinimapViewBox.liveSetting, value)).row();

        if(EuiSchematics.present()){
            m.check(Core.bundle.get("setting." + EuiSchematics.pinSetting + ".name"), EuiSchematics.pinned(), EuiSchematics::setPinned).row();
        }

        m.button("@pvphelper.editor.units", Icon.units, Styles.flatt, () -> {
            //replaces this menu, at the same spot
            openMenu(Core.bundle.get("pvphelper.editor.units"), this::unitsMenu, menuX, menuY);
        }).marginLeft(12f).marginRight(12f).growX().height(40f).padTop(6f).row();

        m.button("@pvphelper.editor.reset-position", Icon.refresh, Styles.flatt, () -> {
            MinimapPosition.position.reset();
            closeMenu();
        }).marginLeft(12f).marginRight(12f).growX().height(40f).row();
    }

    private void unitsMenu(Table m){
        sliderRow(m, MinimapUnits.scaleSetting, MinimapUnits.scaleDef, MinimapUnits.scaleMin, MinimapUnits.scaleMax, MinimapUnits.scaleStep, null);
        sliderRow(m, MinimapUnits.brightnessSetting, MinimapUnits.colorDef, MinimapUnits.colorMin, MinimapUnits.colorMax, MinimapUnits.colorStep, null);
        sliderRow(m, MinimapUnits.saturationSetting, MinimapUnits.colorDef, MinimapUnits.colorMin, MinimapUnits.colorMax, MinimapUnits.colorStep, null);

        m.check(Core.bundle.get("setting." + MinimapUnits.outlineSetting + ".name"), MinimapUnits.outline(),
            value -> Core.settings.put(MinimapUnits.outlineSetting, value)).row();
        m.add(PvPSettings.choiceRow(MinimapUnits.outlineColorSetting, MinimapUnits.outlineColorDef, MinimapUnits.outlineColors)).row();
        m.check(Core.bundle.get("setting." + MinimapUnits.fixedZoomSetting + ".name"), MinimapUnits.fixedZoom(),
            value -> Core.settings.put(MinimapUnits.fixedZoomSetting, value)).row();

        m.check(Core.bundle.get("setting." + MinimapUnits.namesSetting + ".name"), MinimapUnits.names(),
            value -> Core.settings.put(MinimapUnits.namesSetting, value)).padTop(6f).row();
        sliderRow(m, MinimapUnits.nameSizeSetting, MinimapUnits.nameSizeDef, MinimapUnits.nameSizeMin, MinimapUnits.nameSizeMax, MinimapUnits.nameSizeStep, null);

        m.button("@pvphelper.editor.back", Icon.left, Styles.flatt, () -> {
            openMenu(Core.bundle.get("pvphelper.editor.minimap"), this::minimapMenu, menuX, menuY);
        }).marginLeft(12f).marginRight(12f).growX().height(40f).padTop(6f).row();
    }

    private void schematicsMenu(Table m){
        m.check("@pvphelper.editor.pin", false, pinned -> {
            EuiSchematics.setPinned(pinned);
            //once pinned it is part of the minimap, so this menu no longer applies
            if(pinned) closeMenu();
        }).row();

        m.button("@pvphelper.editor.reset-position", Icon.refresh, Styles.flatt, () -> {
            EuiSchematics.position.reset();
            closeMenu();
        }).marginLeft(12f).marginRight(12f).growX().height(40f).padTop(6f).row();
    }

    //endregion

    @Override
    public void act(float delta){
        super.act(delta);

        if(!state.isGame()){
            hide();
            return;
        }

        //keep the toolbar out of the minimap's way
        Minimap map = HudElements.minimap();
        if(map != null){
            float mapCenterY = BlockPosition.stageY(map) + map.getHeight() / 2f;
            boolean wantTop = mapCenterY < Core.scene.getHeight() / 2f;
            if(wantTop != toolbarAtTop){
                toolbarAtTop = wantTop;
                if(wantTop) top(); else bottom();
                invalidate();
            }
        }
    }

    @Override
    public void draw(){
        collectTargets();

        Font font = Fonts.outline;
        for(Target target : targets){
            boolean active = dragTarget != null && dragTarget.block == target.block;
            Rect a = target.anchorBounds, c = target.content;

            //thin outline around everything that moves along (position label, other mods' tables)
            Draw.color(Pal.accent, 0.45f);
            Lines.stroke(Scl.scl(1f));
            Lines.rect(c.x, c.y, c.width, c.height);

            Draw.color(Pal.accent, active ? 0.25f : 0.12f);
            Fill.crect(a.x, a.y, a.width, a.height);

            Draw.color(Pal.accent);
            Lines.stroke(Scl.scl(2f));
            Lines.rect(a.x, a.y, a.width, a.height);
            Draw.reset();

            font.setColor(Pal.accent);
            font.draw(target.name, a.x + a.width / 2f, a.y + a.height / 2f + font.getCapHeight() / 2f, Align.center);
            font.setColor(1f, 1f, 1f, 1f);
        }

        Draw.color(Pal.accent, 0.6f);
        Lines.stroke(Scl.scl(1f));
        if(!Float.isNaN(guideX)) Lines.line(guideX, 0f, guideX, Core.scene.getHeight());
        if(!Float.isNaN(guideY)) Lines.line(0f, guideY, Core.scene.getWidth(), guideY);
        Draw.reset();

        super.draw();
    }

    private static DialogStyle transparentStyle(){
        DialogStyle style = new DialogStyle();
        style.background = Styles.none;
        style.stageBackground = Styles.none;
        style.titleFont = Fonts.def;
        style.titleFontColor = Pal.accent;
        return style;
    }
}
