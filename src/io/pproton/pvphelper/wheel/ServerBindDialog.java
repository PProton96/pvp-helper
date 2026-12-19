package io.pproton.pvphelper.wheel;

import arc.*;
import arc.graphics.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/**
 * The servers a group is bound to (see {@link WheelServers}), with ways to add the current server,
 * one from the game's saved servers, or a typed address. An address belongs to one group only,
 * so adding it here takes it away from another group (with a note saying so).
 */
public class ServerBindDialog extends BaseDialog{
    private static final float width = 560f, rowHeight = 46f;

    private final WheelData.Group group;
    private final Runnable changed;
    private final Table list = new Table();

    /** {@code changed} runs after every change, so the editor can update its list. */
    public static void show(WheelData.Group group, Runnable changed){
        new ServerBindDialog(group, changed).show();
    }

    private ServerBindDialog(WheelData.Group group, Runnable changed){
        super(Core.bundle.format("pvphelper.wheel.servers.title", group.name));
        this.group = group;
        this.changed = changed;
        addCloseButton();

        cont.table(Styles.black6, t -> {
            t.margin(10f).top();
            t.add(Core.bundle.get("pvphelper.wheel.servers.hint")).color(Pal.lightishGray).width(width - 20f).wrap().left().padBottom(8f).row();

            list.top();
            ScrollPane pane = new ScrollPane(list, Styles.smallPane);
            pane.setScrollingDisabledX(true);
            t.add(pane).width(width - 20f).maxHeight(rowHeight * 6f + 12f).growY().row();

            t.defaults().growX().height(50f).padTop(4f);
            t.button(Core.bundle.get("pvphelper.wheel.servers.current"), Icon.play, Styles.flatt, this::addCurrent).marginLeft(12f).marginRight(12f)
                .disabled(b -> WheelServers.current() == null).padTop(10f).row();
            t.button(Core.bundle.get("pvphelper.wheel.servers.saved"), Icon.list, Styles.flatt, this::pickSaved).marginLeft(12f).marginRight(12f).row();
            t.button(Core.bundle.get("pvphelper.wheel.servers.type"), Icon.pencil, Styles.flatt, this::typeAddress).marginLeft(12f).marginRight(12f).row();
        }).width(width);

        rebuild();
    }

    private void rebuild(){
        list.clearChildren();
        if(group.servers.isEmpty()){
            list.add(Core.bundle.get("pvphelper.wheel.servers.none")).color(Color.gray).width(width - 44f).wrap().labelAlign(Align.center).pad(12f);
            return;
        }
        for(String address : group.servers){
            list.table(Tex.whiteui, row -> {
                row.setColor(Pal.darkestGray);
                Label label = row.add(address).growX().minWidth(0f).left().padLeft(12f).get();
                label.setEllipsis(true);
                row.button(Icon.trash, Styles.flati, 24f, () -> ui.showConfirm(Core.bundle.format("pvphelper.wheel.servers.remove-confirm", address, group.name), () -> {
                    WheelData.unbind(group, address);
                    rebuild();
                    changed.run();
                })).size(rowHeight).tooltip(Core.bundle.get("pvphelper.wheel.servers.remove"));
            }).growX().height(rowHeight).padBottom(2f).row();
        }
    }

    private void addCurrent(){
        String address = WheelServers.current();
        if(address != null) add(address);
    }

    private void typeAddress(){
        ui.showTextInput(Core.bundle.get("pvphelper.wheel.servers.type-title"), Core.bundle.get("pvphelper.wheel.servers.address"), WheelData.addressLength, "", text -> {
            if(text.trim().isEmpty()) return;
            String address = WheelData.normalize(text);
            if(address == null){
                ui.showInfo(Core.bundle.format("pvphelper.wheel.servers.invalid", text.trim()));
            }else{
                add(address);
            }
        });
    }

    private void add(String address){
        if(group.servers.contains(address)) return;
        if(group.servers.size >= WheelData.maxServers){
            ui.showInfo(Core.bundle.format("pvphelper.wheel.servers.full", WheelData.maxServers));
            return;
        }
        WheelData.Group previous = WheelData.bind(group, address);
        rebuild();
        changed.run();
        if(previous != null){
            ui.showInfoFade(Core.bundle.format("pvphelper.wheel.servers.moved", address, previous.name));
        }
    }

    /** The game's saved servers. Ones already bound here are disabled; ones bound elsewhere name their group. */
    private void pickSaved(){
        BaseDialog dialog = new BaseDialog(Core.bundle.get("pvphelper.wheel.servers.saved"));
        dialog.addCloseButton();
        Seq<String> saved = WheelServers.saved();

        dialog.cont.table(Styles.black6, t -> {
            t.margin(10f).top();
            if(saved.isEmpty()){
                t.add(Core.bundle.get("pvphelper.wheel.servers.saved-none")).color(Color.gray).width(width - 20f).wrap().labelAlign(Align.center).pad(12f);
                return;
            }
            Table items = new Table();
            items.top();
            for(String address : saved){
                WheelData.Group bound = WheelData.boundTo(address);
                items.button(b -> {
                    Label label = b.add(address).growX().minWidth(0f).left().padLeft(12f).get();
                    label.setEllipsis(true);
                    if(bound != null){
                        Label owner = b.add(bound.name).color(bound == group ? Pal.accent : Color.gray).padLeft(8f).padRight(12f).maxWidth(180f).get();
                        owner.setEllipsis(true);
                    }
                }, Styles.flatt, () -> {
                    dialog.hide();
                    add(address);
                }).growX().height(rowHeight).padBottom(2f).disabled(b -> bound == group).row();
            }
            ScrollPane pane = new ScrollPane(items, Styles.smallPane);
            pane.setScrollingDisabledX(true);
            t.add(pane).width(width - 20f).maxHeight(rowHeight * 8f + 16f).growY();
        }).width(width);

        dialog.show();
    }
}
