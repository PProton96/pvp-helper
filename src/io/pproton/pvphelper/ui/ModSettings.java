package io.pproton.pvphelper.ui;

import arc.Core;
import arc.func.Cons;
import arc.scene.style.Drawable;
import arc.scene.ui.layout.Scl;
import mindustry.gen.Icon;
import mindustry.ui.dialogs.BaseDialog;
import mindustry.ui.dialogs.SettingsMenuDialog.SettingsCategory;
import mindustry.ui.dialogs.SettingsMenuDialog.SettingsTable;

import static mindustry.Vars.ui;

/** Each JAR can be installed alone. Share only the game's category table across mod class loaders. */
final class ModSettings{
    private static final String group = "PProton Mods";

    static BaseDialog register(String title, Drawable icon, Cons<SettingsTable> build){
        SettingsCategory category = ui.settings.getCategories().find(c -> group.equals(c.name));
        if(category == null){
            ui.settings.addCategory(group, Icon.grid, table -> {});
            category = ui.settings.getCategories().peek();
        }

        SettingsTable options = new SettingsTable();
        build.get(options);
        BaseDialog page = new BaseDialog(title);
        page.cont.pane(options).scrollX(false).growY().minWidth(0f);
        page.addCloseButton();
        float width = Math.min(460f, Core.graphics.getWidth() / Scl.scl(1f) * 0.8f);
        category.table.button(title, icon, page::show).size(width, 60f).pad(3f).row();
        return page;
    }
}
