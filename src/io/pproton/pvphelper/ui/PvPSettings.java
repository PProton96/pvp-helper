package io.pproton.pvphelper.ui;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.util.*;
import io.pproton.pvphelper.features.*;
import io.pproton.pvphelper.punish.*;
import io.pproton.pvphelper.wheel.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.SettingsMenuDialog.*;
import mindustry.ui.dialogs.SettingsMenuDialog.SettingsTable.*;

import static mindustry.Vars.*;

/** PvP Helper page under PProton Mods. */
public class PvPSettings{
    private static @Nullable SettingsTable table;
    static mindustry.ui.dialogs.BaseDialog page;

    public static void init(){
        page = ModSettings.register(Core.bundle.get("pvphelper.settings.category", "PvP Helper"), Icon.modePvp, table -> {
            PvPSettings.table = table;

            table.sliderPref(MinimapScale.setting, MinimapScale.def, MinimapScale.min, MinimapScale.max, MinimapScale.step,
                value -> value + "%", MinimapScale::apply);

            table.checkPref(MinimapScrollZoom.setting, MinimapScrollZoom.def, MinimapScrollZoom::apply);

            table.checkPref(MinimapViewBox.setting, MinimapViewBox.def);
            table.checkPref(MinimapViewBox.liveSetting, MinimapViewBox.liveDef);

            table.sliderPref(MinimapUnits.scaleSetting, MinimapUnits.scaleDef, MinimapUnits.scaleMin, MinimapUnits.scaleMax, MinimapUnits.scaleStep, value -> value + "%");
            table.sliderPref(MinimapUnits.brightnessSetting, MinimapUnits.colorDef, MinimapUnits.colorMin, MinimapUnits.colorMax, MinimapUnits.colorStep, value -> value + "%");
            table.sliderPref(MinimapUnits.saturationSetting, MinimapUnits.colorDef, MinimapUnits.colorMin, MinimapUnits.colorMax, MinimapUnits.colorStep, value -> value + "%");
            table.checkPref(MinimapUnits.outlineSetting, MinimapUnits.outlineDef);
            table.pref(new ChoiceSetting(MinimapUnits.outlineColorSetting, MinimapUnits.outlineColorDef, MinimapUnits.outlineColors));
            table.checkPref(MinimapUnits.fixedZoomSetting, MinimapUnits.fixedZoomDef);

            table.checkPref(MinimapUnits.namesSetting, MinimapUnits.namesDef);
            table.sliderPref(MinimapUnits.nameSizeSetting, MinimapUnits.nameSizeDef, MinimapUnits.nameSizeMin, MinimapUnits.nameSizeMax, MinimapUnits.nameSizeStep, value -> value + "%");

            if(EuiSchematics.present()){
                table.checkPref(EuiSchematics.pinSetting, EuiSchematics.pinDef);
            }

            table.pref(new ButtonSetting("pvphelper-edit-hud", Icon.move, HudEditor::open));
            table.sliderPref(WheelSettings.wheelScaleSetting, WheelSettings.uiScale(), WheelSettings.scaleMin, WheelSettings.scaleMax, WheelSettings.scaleStep, value -> value + "%");
            table.sliderPref(WheelSettings.tileScaleSetting, WheelSettings.uiScale(), WheelSettings.scaleMin, WheelSettings.scaleMax, WheelSettings.scaleStep, value -> value + "%");
            table.sliderPref(WheelSettings.columnsSetting, WheelSettings.gridDef, WheelSettings.gridMin, WheelSettings.gridMax, 1, value -> value + "");
            table.sliderPref(WheelSettings.rowsSetting, WheelSettings.gridDef, WheelSettings.gridMin, WheelSettings.gridMax, 1, value -> value + "");
            table.checkPref(WheelSettings.scrollbarSetting, WheelSettings.scrollbarDef);
            table.pref(new ChoiceSetting(WheelSettings.namesSetting, WheelSettings.namesDef, WheelSettings.nameModes));
            table.pref(new ChoiceSetting(WheelSettings.selectSetting, WheelSettings.selectDef, WheelSettings.selectModes));
            table.pref(new ButtonSetting("pvphelper-edit-wheel", Icon.paste, WheelEditor::open));

            addPunishment(table);
        });
    }

    /** "Punishment Learning" and its functions, as collapsible sections. */
    private static void addPunishment(SettingsTable table){
        Section punish = new Section("pvphelper-section-punish", 0, () -> true, null);
        Section minimap = new Section("pvphelper-section-minimapctl", 1, punish::isOpen,
            () -> Core.bundle.get(MinimapControl.enabled() ? "pvphelper.state.on" : "pvphelper.state.off"));
        table.pref(punish);
        table.pref(minimap);

        Boolp inMinimap = () -> punish.isOpen() && minimap.isOpen();
        Boolp screamer = () -> inMinimap.get() && MinimapControl.screamer();
        Boolp dimming = () -> inMinimap.get() && !MinimapControl.screamer();

        Core.settings.defaults(MinimapControl.enabledSetting, MinimapControl.enabledDef);
        nest(table, 2, inMinimap, new CheckSetting(MinimapControl.enabledSetting, MinimapControl.enabledDef, null));
        nest(table, 2, inMinimap, new ChoiceSetting(MinimapControl.modeSetting, MinimapControl.modeDef, MinimapControl.modes, PvPSettings::refreshLater));
        nest(table, 2, inMinimap, slider(MinimapControl.intervalSetting, MinimapControl.intervalDef, MinimapControl.intervalMin, MinimapControl.intervalMax, 1, PvPSettings::seconds));

        nest(table, 2, screamer, new FileSetting(MinimapControl.imageSetting, true));
        nest(table, 2, screamer, new FileSetting(MinimapControl.soundSetting, false));
        nest(table, 2, screamer, slider(MinimapControl.volumeSetting, MinimapControl.volumeDef, MinimapControl.volumeMin, MinimapControl.volumeMax, MinimapControl.volumeStep, value -> value + "%"));

        nest(table, 2, dimming, slider(MinimapControl.fadeSetting, MinimapControl.fadeDef, MinimapControl.fadeMin, MinimapControl.fadeMax, 1, PvPSettings::seconds));
    }

    private static String seconds(int value){
        return Core.bundle.format("pvphelper.seconds", value);
    }

    private static SliderSetting slider(String name, int def, int min, int max, int step, StringProcessor text){
        Core.settings.defaults(name, def);
        return new SliderSetting(name, def, min, max, step, text, null);
    }

    /** Adds {@code setting} inside a section: indented, and only shown while {@code visible} holds. */
    private static void nest(SettingsTable table, int level, Boolp visible, Setting setting){
        table.pref(new Nested(setting, level, visible));
    }

    /** Rebuilds the category, so it shows settings that were changed elsewhere (e.g. in the HUD editor). */
    public static void refresh(){
        if(table != null) table.rebuild();
    }

    /** {@link #refresh()} on the next frame, for buttons inside the table: rebuilding mid-click would remove them. */
    static void refreshLater(){
        Core.app.post(PvPSettings::refresh);
    }

    /** Settings width used by vanilla's own rows. */
    static float rowWidth(){
        return Math.min(Core.graphics.getWidth() / 1.2f / Scl.scl(1f), 500f);
    }

    /** Indent per nesting level, unscaled. Each level draws a faint guide line, so nested rows read as a group. */
    static final float indent = 18f;
    static final Color guideColor = Pal.accent.cpy().a(0.35f);

    /** Adds {@code content} to {@code table}, indented by {@code level} with a guide line per level. */
    static void indented(SettingsTable table, int level, Cons<SettingsTable> content){
        if(level <= 0){
            content.get(table);
            return;
        }
        SettingsTable sub = new SettingsTable();
        content.get(sub);

        //rows are full settings width (vanilla rows too); shrink them by the indent so right edges line up
        float shrink = 6f + level * indent, full = Scl.scl(rowWidth()) - 1f;
        for(Cell<?> cell : sub.getCells()){
            if(cell.minWidth() >= full) cell.minWidth(rowWidth() - shrink);
            if(cell.maxWidth() >= full) cell.maxWidth(rowWidth() - shrink);
        }

        Table wrap = new Table();
        wrap.left();
        for(int i = 0; i < level; i++){
            wrap.image(Tex.whiteui).color(guideColor).width(2f).growY().padLeft(i == 0 ? 6f : 0f).padRight(indent - 2f);
        }
        wrap.add(sub).left().top();
        table.add(wrap).left().growX();
        table.row();
    }
    /**
     * A row of toggle buttons, one per value, for a string setting. Button labels come from
     * {@code pvphelper.choice.<value>}. Also used by the HUD editor's menus.
     */
    public static Table choiceRow(String setting, String def, String... values){
        return choiceRow(setting, def, null, values);
    }

    /** A {@link #choiceRow} that runs {@code changed} after the player picks a different value. */
    public static Table choiceRow(String setting, String def, @Nullable Runnable changed, String... values){
        Table row = new Table();
        row.left();
        row.add(Core.bundle.get("setting." + setting + ".name")).left().padRight(10f);
        for(String value : values){
            row.button(Core.bundle.get("pvphelper.choice." + value), Styles.flatTogglet, () -> {
                    boolean differs = !Core.settings.getString(setting, def).equals(value);
                    Core.settings.put(setting, value);
                    if(differs && changed != null) changed.run();
                })
                .checked(b -> Core.settings.getString(setting, def).equals(value)).size(90f, 38f).padLeft(2f);
        }
        return row;
    }

    /** A {@link #choiceRow} in the settings menu. "Reset to Defaults" puts it back to {@code def}. */
    static class ChoiceSetting extends Setting{
        final String def;
        final String[] values;
        final @Nullable Runnable changed;

        ChoiceSetting(String name, String def, String[] values){
            this(name, def, values, null);
        }

        ChoiceSetting(String name, String def, String[] values, @Nullable Runnable changed){
            super(name);
            this.def = def;
            this.values = values;
            this.changed = changed;
            Core.settings.defaults(name, def);
        }

        @Override
        public void add(SettingsTable table){
            addDesc(table.add(choiceRow(name, def, changed, values))
                .width(rowWidth()).left().padTop(6f).get());
            table.row();
        }
    }

    /** A settings row that is just a button. It stores nothing, so "Reset to Defaults" leaves it alone. */
    static class ButtonSetting extends Setting{
        final arc.scene.style.Drawable icon;
        final Runnable action;

        ButtonSetting(String name, arc.scene.style.Drawable icon, Runnable action){
            super(name);
            this.icon = icon;
            this.action = action;
        }

        @Override
        public void add(SettingsTable table){
            addDesc(table.button(title, icon, action)
                .width(rowWidth()).height(54f).left().padTop(8f).get());
            table.row();
        }
    }

    /**
     * A collapsible header. Its open state is stored under its own name, so "Reset to Defaults" collapses it.
     * It hides itself while {@code visible} is false (its parent section is closed).
     */
    static class Section extends Setting{
        final int level;
        final Boolp visible;
        final @Nullable Prov<String> status;

        Section(String name, int level, Boolp visible, @Nullable Prov<String> status){
            super(name);
            this.level = level;
            this.visible = visible;
            this.status = status;
            Core.settings.defaults(name, false);
        }

        boolean isOpen(){
            return visible.get() && Core.settings.getBool(name, false);
        }

        @Override
        public void add(SettingsTable table){
            if(!visible.get()) return;
            boolean open = Core.settings.getBool(name, false);

            indented(table, level, t -> {
                Button button = t.button(b -> {
                    b.left();
                    b.image(open ? Icon.downOpen : Icon.rightOpen).color(Pal.accent).size(24f).padRight(10f);
                    b.add(title).color(Pal.accent).left().growX().wrap();
                    if(status != null) b.label(status::get).color(Color.lightGray).padLeft(10f);
                }, Styles.flatt, () -> {
                    Core.settings.put(name, !open);
                    refreshLater();
                }).width(rowWidth()).height(50f).left().padTop(level == 0 ? 14f : 6f).marginLeft(12f).marginRight(12f).get();
                addDesc(button);
                t.row();
            });
        }
    }

    /**
     * Wraps a setting that lives in a section. It takes over the inner setting's name and title, so the
     * table's "Reset to Defaults" (which only walks its own list) still resets it.
     */
    static class Nested extends Setting{
        final Setting inner;
        final int level;
        final Boolp visible;

        Nested(Setting inner, int level, Boolp visible){
            super(inner.name);
            this.inner = inner;
            this.level = level;
            this.visible = visible;
            title = inner.title;
            description = inner.description;
        }

        @Override
        public void add(SettingsTable table){
            if(visible.get()) indented(table, level, inner::add);
        }
    }

    /**
     * Picks a file for the minimap control's screamer: a picture ({@code image}) or a sound. Shows the file's
     * name, a thumbnail or play button, and Choose / Clear. "Reset to Defaults" clears the setting, and the
     * feature unloads the file on its own.
     */
    static class FileSetting extends Setting{
        final boolean image;

        FileSetting(String name, boolean image){
            super(name);
            this.image = image;
            Core.settings.defaults(name, "");
        }

        @Override
        public void add(SettingsTable table){
            float width = rowWidth(), preview = 40f, button = 90f, gap = 6f;
            String file = Core.settings.getString(name, "");
            boolean present = image ? MinimapControl.image() != null : MinimapControl.hasSound();

            Table box = new Table();
            box.left();
            box.add(title).left().colspan(4).padBottom(4f).row();

            if(image){
                Table thumb = new Table(Tex.pane);
                if(present){
                    Image img = thumb.image(MinimapControl.image()).grow().pad(3f).get();
                    img.setScaling(Scaling.fit);
                }else{
                    thumb.image(Icon.image).color(Color.gray).size(20f);
                }
                box.add(thumb).size(preview);
            }else{
                box.button(Icon.play, Styles.flati, MinimapControl::previewSound).size(preview).disabled(b -> !MinimapControl.hasSound());
            }

            Label label = new Label(file.isEmpty() ? Core.bundle.get("pvphelper.punish.none") : PunishMedia.display(file));
            label.setColor(file.isEmpty() ? Color.gray : Color.lightGray);
            label.setEllipsis(true);
            //no fixed width: the row may be shrunk when nested; the ellipsis shortens long names instead
            box.add(label).growX().minWidth(0f).padLeft(gap).left();

            box.button(Core.bundle.get("pvphelper.punish.choose"), Styles.flatt, () -> {
                if(image){
                    MinimapControl.chooseImage(PvPSettings::refreshLater);
                }else{
                    MinimapControl.chooseSound(PvPSettings::refreshLater);
                }
            }).size(button, preview).padLeft(gap);

            box.button(Core.bundle.get("pvphelper.punish.clear"), Styles.flatt, () -> {
                if(image){
                    MinimapControl.clearImage();
                }else{
                    MinimapControl.clearSound();
                }
                refreshLater();
            }).size(button, preview).padLeft(gap).disabled(b -> Core.settings.getString(name, "").isEmpty());

            addDesc(table.add(box).width(width).left().padTop(8f).get());
            table.row();
        }
    }
}
