package io.pproton.pvphelper.wheel;

import arc.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.EventType.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

/**
 * Server bindings: joining a server that a group is bound to makes that group active.
 *
 * Only joining a bound server switches anything. Joining an unbound server, or playing offline, keeps the
 * current group, so a binding never fights a group picked by hand. Addresses are compared as typed, without
 * DNS lookups: a group bound to a host name doesn't match the same server joined by its IP.
 */
public class WheelServers{
    private static @Nullable String lastHost;
    private static int lastPort;
    /** A binding switched the group while connecting; the toast waits until the world is shown. */
    private static boolean pendingToast;

    public static void init(){
        //fired for every join: server list, typed address, reconnect
        Events.on(ClientServerConnectEvent.class, e -> {
            lastHost = e.ip;
            lastPort = e.port;
            if(e.ip == null) return;
            WheelData.Group group = WheelData.groupFor(e.ip, e.port);
            if(group != null && group != WheelData.activeGroup() && WheelData.activate(group)){
                pendingToast = true;
            }
        });

        Events.run(Trigger.update, () -> {
            //a join that failed or was cancelled: no toast later in some other game
            if(pendingToast && !net.active()) pendingToast = false;
            //the toast removes itself while still in the menu, so wait for the game
            if(pendingToast && state.isGame() && net.client()){
                pendingToast = false;
                SchematicWheel.toast();
            }
        });
    }

    /** The address of the server we're playing on ({@code host:port}), or null when not on a server. */
    public static @Nullable String current(){
        return net.client() && lastHost != null && !lastHost.isEmpty() ? WheelData.address(lastHost, lastPort) : null;
    }

    /** The servers in the game's Join Game list, as {@code host:port} addresses, without duplicates. */
    public static Seq<String> saved(){
        Seq<String> out = new Seq<>();
        try{
            Seq<JoinDialog.Server> servers = Core.settings.getJson("servers", Seq.class, JoinDialog.Server.class, Seq::new);
            for(JoinDialog.Server server : servers){
                if(server == null || server.ip == null || server.ip.trim().isEmpty()) continue;
                String address = WheelData.normalize(WheelData.address(server.ip, server.port));
                if(address != null && !out.contains(address)) out.add(address);
            }
        }catch(Throwable t){
            Log.err("[PvP Helper] Couldn't read the saved server list.", t);
        }
        return out;
    }
}
