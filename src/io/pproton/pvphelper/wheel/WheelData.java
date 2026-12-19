package io.pproton.pvphelper.wheel;

import arc.*;
import arc.struct.*;
import arc.util.*;
import arc.util.serialization.*;
import mindustry.game.*;

import java.nio.charset.*;
import java.util.*;

import static mindustry.Vars.*;

/**
 * Schematic wheel data: groups of presets, and what each preset's 6 bundles hold.
 *
 * Groups are like folders, one per gamemode: every preset lives in exactly one group, and the
 * "next preset" key only cycles inside the active group. A group can be empty, but there is always at
 * least one preset somewhere, so the wheel always has an {@link #active()} preset. A group can also be
 * bound to server addresses (see {@link WheelServers}).
 *
 * The active preset is tracked as an object, not an index, so it stays the same preset when presets or
 * groups are moved around. Its group is the active group.
 *
 * Saved as UTF-8 JSON bytes in the setting {@link #setting} (bytes, because string settings are capped at 64 KB).
 * The pre-groups format (a flat "presets" list) is read as one group. A schematic is referenced by its
 * {@link #key(Schematic) key} (its file name), so renaming it in-game keeps it in its bundles.
 * Keys whose schematic no longer exists are skipped when resolving, but kept in the data, so a
 * schematic that is only missing for a while (e.g. a Workshop one still loading) comes back.
 *
 * Always edit through the methods here and call {@link #save()} after a change.
 */
public class WheelData{
    public static final String setting = "pvphelper-wheel-presets";
    public static final int bundleCount = 6;
    /** Longest preset or group name. */
    public static final int nameLength = 40;
    /** Longest server address (a DNS name is at most 253 characters, plus brackets and a port). */
    public static final int addressLength = 262;
    /** Most server addresses one group can have. */
    public static final int maxServers = 64;
    /** Each part of {@link #displayName()} is cut to this many characters, so the wheel's label stays short. */
    private static final int displayPart = 24;

    public static class Bundle{
        /** Icon id, see {@link WheelIcons}. Empty = no icon. */
        public String icon = "";
        /** Schematic keys in display order. */
        public Seq<String> schematics = new Seq<>();

        public Bundle copy(){
            Bundle out = new Bundle();
            out.icon = icon;
            out.schematics.addAll(schematics);
            return out;
        }
    }

    public static class Preset{
        public String name;
        public Bundle[] bundles = new Bundle[bundleCount];

        public Preset(String name){
            this.name = name;
            for(int i = 0; i < bundleCount; i++) bundles[i] = new Bundle();
        }

        public Preset copy(String name){
            Preset out = new Preset(name);
            for(int i = 0; i < bundleCount; i++) out.bundles[i] = bundles[i].copy();
            return out;
        }
    }

    public static class Group{
        public String name;
        /** Presets in list order. Don't add or remove directly; use the methods of {@link WheelData}. */
        public final Seq<Preset> presets = new Seq<>();
        /** Server addresses that switch to this group, as {@link #normalize normalized} strings. */
        public final Seq<String> servers = new Seq<>();
        /** Unfolded in the editor's list. */
        public boolean open = true;
        /** The preset that was active the last time this group was; may be null or no longer in the group. */
        @Nullable Preset last;

        public Group(String name){
            this.name = name;
        }

        public boolean contains(Preset preset){
            return presets.contains(preset, true);
        }
    }

    private static final Seq<Group> groups = new Seq<>();
    private static Preset active;
    private static boolean loaded;

    //region access

    /** All groups, in list order. Never empty. Don't add or remove directly; use the methods below. */
    public static Seq<Group> groups(){
        load();
        return groups;
    }

    public static Preset active(){
        load();
        return active;
    }

    public static Group activeGroup(){
        load();
        Group group = groupOf(active);
        //can't happen while the data is only edited through this class
        return group != null ? group : groups.first();
    }

    /** The group a preset is in, or null if it isn't in any (any more). */
    public static @Nullable Group groupOf(Preset preset){
        load();
        for(Group group : groups){
            if(group.contains(preset)) return group;
        }
        return null;
    }

    public static int presetCount(){
        load();
        int count = 0;
        for(Group group : groups) count += group.presets.size;
        return count;
    }

    /** "Preset", or "Group / Preset" once there is more than one group. Long names are shortened. */
    public static String displayName(){
        load();
        String preset = shorten(active.name);
        return groups.size > 1 ? shorten(activeGroup().name) + " / " + preset : preset;
    }

    private static String shorten(String text){
        return text.length() <= displayPart ? text : text.substring(0, displayPart - 3) + "...";
    }

    //endregion
    //region switching

    /** Makes a preset active and remembers it as its group's last preset. */
    public static void setActive(Preset preset){
        load();
        Group group = groupOf(preset);
        if(group == null) return;
        active = preset;
        group.last = preset;
        save();
    }

    /** Makes a group active, on the preset it had last (or its first). Returns false if the group is empty. */
    public static boolean activate(Group group){
        load();
        if(group.presets.isEmpty()) return false;
        setActive(group.last != null && group.contains(group.last) ? group.last : group.presets.first());
        return true;
    }

    /** Makes the next preset of the active group active (wrapping around) and returns it. */
    public static Preset cyclePreset(){
        load();
        Seq<Preset> list = activeGroup().presets;
        setActive(list.get((list.indexOf(active, true) + 1) % list.size));
        return active;
    }

    /** Makes the next group that has presets active (wrapping around) and returns the new active preset. */
    public static Preset cycleGroup(){
        load();
        int index = groups.indexOf(activeGroup(), true);
        for(int i = 1; i <= groups.size; i++){
            if(activate(groups.get((index + i) % groups.size))) break;
        }
        return active;
    }

    /** After the active preset went away: the nearest preset in {@code group}, else another group's. */
    private static void reactivate(@Nullable Group group, int index){
        if(group != null && !group.presets.isEmpty()){
            setActive(group.presets.get(Math.min(index, group.presets.size - 1)));
            return;
        }
        int start = Math.max(group == null ? 0 : groups.indexOf(group, true), 0);
        for(int i = 0; i < groups.size; i++){
            if(activate(groups.get((start + i) % groups.size))) return;
        }
    }

    //endregion
    //region presets

    /** Adds a new empty preset at the end of a group and returns it. Does not change the active preset. */
    public static Preset add(Group group, String name){
        load();
        Preset preset = new Preset(name);
        group.presets.add(preset);
        save();
        return preset;
    }

    /** Adds a copy of {@code source} right after it, in the same group, and returns the copy. */
    public static Preset duplicate(Preset source, String name){
        load();
        Group group = groupOf(source);
        if(group == null) group = activeGroup();
        Preset copy = source.copy(name);
        int index = group.presets.indexOf(source, true);
        group.presets.insert(index < 0 ? group.presets.size : index + 1, copy);
        save();
        return copy;
    }

    /** Inserts an independent copy of {@code source} into a group (e.g. a paste) and returns it. */
    public static Preset insertCopy(Preset source, Group group, int index, String name){
        load();
        Preset copy = source.copy(name);
        group.presets.insert(Math.max(0, Math.min(index, group.presets.size)), copy);
        save();
        return copy;
    }

    /** The last preset can't be removed, so the wheel always has one. */
    public static boolean canRemove(Preset preset){
        return presetCount() > 1;
    }

    /** Removes a preset. Returns false if it is the last one. */
    public static boolean remove(Preset preset){
        load();
        Group group = groupOf(preset);
        if(group == null || !canRemove(preset)) return false;
        int index = group.presets.indexOf(preset, true);
        group.presets.remove(index);
        if(group.last == preset) group.last = null;
        if(active == preset) reactivate(group, index);
        save();
        return true;
    }

    /**
     * Moves a preset to {@code index} in {@code target}. The index counts the target's presets before the move,
     * the way a drop marker shows it. The active preset stays active, so its new group becomes the active one.
     */
    public static void move(Preset preset, Group target, int index){
        load();
        Group from = groupOf(preset);
        if(from == null) return;
        int old = from.presets.indexOf(preset, true);
        if(from == target && index > old) index--;
        if(from == target && index == old) return;
        from.presets.remove(old);
        if(from.last == preset) from.last = null;
        target.presets.insert(Math.max(0, Math.min(index, target.presets.size)), preset);
        if(active == preset) target.last = preset;
        save();
    }

    /** A name like "Preset 3" that no preset of the group uses yet. */
    public static String freeName(Group group){
        load();
        String base = Core.bundle.get("pvphelper.wheel.preset-default", "Preset");
        for(int i = group.presets.size + 1; ; i++){
            String name = base + " " + i;
            if(!group.presets.contains(p -> p.name.equals(name))) return name;
        }
    }

    //endregion
    //region groups

    /** Adds a new empty group at the end and returns it. */
    public static Group addGroup(String name){
        load();
        Group group = new Group(name);
        groups.add(group);
        save();
        return group;
    }

    /** A group can be removed unless it holds every preset there is. */
    public static boolean canRemove(Group group){
        return groups.size > 1 && (group.presets.isEmpty() || presetCount() > group.presets.size);
    }

    /** Removes a group and all of its presets. Returns false if it can't be removed. */
    public static boolean remove(Group group){
        load();
        if(!canRemove(group)) return false;
        int index = groups.indexOf(group, true);
        boolean hadActive = group.contains(active);
        groups.remove(index);
        if(hadActive) reactivate(groups.get(Math.min(index, groups.size - 1)), 0);
        save();
        return true;
    }

    /** Moves a group to {@code index}, counted before the move (see {@link #move(Preset, Group, int)}). */
    public static void move(Group group, int index){
        load();
        int old = groups.indexOf(group, true);
        if(old < 0) return;
        if(index > old) index--;
        if(index == old) return;
        groups.remove(old);
        groups.insert(Math.max(0, Math.min(index, groups.size)), group);
        save();
    }

    /** A name like "Group 3" that no group uses yet. */
    public static String freeGroupName(){
        load();
        String base = Core.bundle.get("pvphelper.wheel.group-default", "Group");
        for(int i = groups.size + 1; ; i++){
            String name = base + " " + i;
            if(!groups.contains(g -> g.name.equals(name))) return name;
        }
    }

    //endregion
    //region servers

    /**
     * Turns typed text into a stored address: {@code host} (matches every port) or {@code host:port}
     * (only that port), in lower case, with IPv6 hosts in brackets when there's a port.
     * Returns null if the text isn't an address.
     */
    public static @Nullable String normalize(String text){
        String s = text.trim().toLowerCase(Locale.ROOT);
        if(s.isEmpty() || s.length() > addressLength) return null;

        String host;
        int port = -1;
        if(s.startsWith("[")){
            int end = s.indexOf(']');
            if(end < 0) return null;
            host = s.substring(1, end);
            String rest = s.substring(end + 1);
            if(!rest.isEmpty()){
                if(!rest.startsWith(":") || (port = parsePort(rest.substring(1))) < 0) return null;
            }
        }else if(Strings.count(s, ':') > 1){
            //bare IPv6, no port
            host = s;
        }else{
            int colon = s.indexOf(':');
            host = colon < 0 ? s : s.substring(0, colon);
            if(colon >= 0 && (port = parsePort(s.substring(colon + 1))) < 0) return null;
        }

        if(host.isEmpty()) return null;
        for(int i = 0; i < host.length(); i++){
            char c = host.charAt(i);
            if(Character.isWhitespace(c) || c == '/' || c == '[' || c == ']' || c == '@') return null;
        }
        return address(host, port);
    }

    private static int parsePort(String text){
        int port = Strings.parseInt(text, -1);
        return port >= 1 && port <= 65535 ? port : -1;
    }

    /** The stored form of a host and port; {@code port < 0} means "any port". */
    public static String address(String host, int port){
        host = host.trim().toLowerCase(Locale.ROOT);
        if(host.startsWith("[") && host.endsWith("]")) host = host.substring(1, host.length() - 1);
        if(port < 0) return host;
        return host.indexOf(':') >= 0 ? "[" + host + "]:" + port : host + ":" + port;
    }

    /** The group bound to a server: an exact {@code host:port} binding wins over a bare {@code host}. */
    public static @Nullable Group groupFor(String host, int port){
        load();
        String exact = address(host, port), any = address(host, -1);
        for(Group group : groups){
            if(group.servers.contains(exact)) return group;
        }
        for(Group group : groups){
            if(group.servers.contains(any)) return group;
        }
        return null;
    }

    /** The group an address is bound to, or null. */
    public static @Nullable Group boundTo(String address){
        load();
        for(Group group : groups){
            if(group.servers.contains(address)) return group;
        }
        return null;
    }

    /**
     * Binds a normalized address to a group. An address belongs to one group only, so it is taken away from
     * any other group first; that group is returned (or null).
     */
    public static @Nullable Group bind(Group group, String address){
        load();
        Group previous = boundTo(address);
        if(previous == group) return null;
        if(previous != null) previous.servers.remove(address);
        group.servers.add(address);
        save();
        return previous;
    }

    public static void unbind(Group group, String address){
        load();
        group.servers.remove(address);
        save();
    }

    //endregion
    //region schematics

    /** The key a schematic is saved under. */
    public static String key(Schematic schematic){
        return schematic.file != null ? schematic.file.name() : "name:" + schematic.name();
    }

    /** The schematic with this key, or null if it doesn't exist (any more). */
    public static @Nullable Schematic find(String key){
        for(Schematic schematic : schematics.all()){
            if(key(schematic).equals(key)) return schematic;
        }
        return null;
    }

    /** The bundle's schematics that exist, in order. */
    public static Seq<Schematic> resolve(Bundle bundle){
        return resolve(bundle.schematics);
    }

    /** The existing schematics for these keys, in order. */
    public static Seq<Schematic> resolve(Seq<String> keys){
        ObjectMap<String, Schematic> byKey = new ObjectMap<>();
        for(Schematic schematic : schematics.all()) byKey.put(key(schematic), schematic);

        Seq<Schematic> out = new Seq<>();
        for(String key : keys){
            Schematic schematic = byKey.get(key);
            if(schematic != null) out.add(schematic);
        }
        return out;
    }

    //endregion
    //region saving

    private static void load(){
        if(loaded) return;
        loaded = true;
        groups.clear();
        active = null;
        int activeGroup = 0;

        byte[] bytes = Core.settings.getBytes(setting);
        String json = bytes == null ? "" : new String(bytes, StandardCharsets.UTF_8);
        if(!json.isEmpty()){
            try{
                Jval root = Jval.read(json);
                if(root.has("groups")){
                    for(Jval g : root.get("groups").asArray()){
                        Group group = new Group(clip(g.getString("name", "?")));
                        group.open = g.getBool("open", true);
                        if(g.has("servers")){
                            for(Jval s : g.get("servers").asArray()){
                                String address = normalize(s.asString());
                                //an address belongs to one group; the first one wins
                                if(address != null && group.servers.size < maxServers && boundTo(address) == null && !group.servers.contains(address)){
                                    group.servers.add(address);
                                }
                            }
                        }
                        readPresets(g, group);
                        int last = g.getInt("active", -1);
                        if(last >= 0 && last < group.presets.size) group.last = group.presets.get(last);
                        groups.add(group);
                    }
                    activeGroup = root.getInt("group", 0);
                }else{
                    //before groups: one flat list of presets
                    Group group = new Group(Core.bundle.get("pvphelper.wheel.group-first", "General"));
                    readPresets(root, group);
                    int last = root.getInt("active", 0);
                    if(last >= 0 && last < group.presets.size) group.last = group.presets.get(last);
                    groups.add(group);
                }
            }catch(Throwable t){
                Log.err("[PvP Helper] Couldn't read the schematic wheel presets; starting fresh.", t);
                groups.clear();
            }
        }

        if(groups.isEmpty()) groups.add(new Group(Core.bundle.get("pvphelper.wheel.group-first", "General")));
        boolean any = false;
        for(Group group : groups) any |= !group.presets.isEmpty();
        if(!any) groups.first().presets.add(new Preset(Core.bundle.get("pvphelper.wheel.preset-first", "Default")));

        //the saved active group, or else the first one that has presets
        Group start = activeGroup >= 0 && activeGroup < groups.size ? groups.get(activeGroup) : groups.first();
        if(start.presets.isEmpty()) start = groups.find(g -> !g.presets.isEmpty());
        active = start.last != null ? start.last : start.presets.first();
        start.last = active;
    }

    private static void readPresets(Jval parent, Group group){
        Jval list = parent.get("presets");
        if(list == null) return;
        for(Jval p : list.asArray()){
            Preset preset = new Preset(clip(p.getString("name", "?")));
            Jval bundles = p.get("bundles");
            for(int i = 0; i < bundleCount && bundles != null && i < bundles.asArray().size; i++){
                Jval b = bundles.asArray().get(i);
                preset.bundles[i].icon = b.getString("icon", "");
                Jval keys = b.get("schematics");
                if(keys != null) for(Jval s : keys.asArray()) preset.bundles[i].schematics.add(s.asString());
            }
            group.presets.add(preset);
        }
    }

    private static String clip(String name){
        return name.length() > nameLength ? name.substring(0, nameLength) : name;
    }

    public static void save(){
        load();
        Jval root = Jval.newObject();
        Jval list = Jval.newArray();
        for(Group group : groups){
            Jval g = Jval.newObject();
            g.put("name", group.name);
            g.put("open", group.open);
            Jval servers = Jval.newArray();
            for(String address : group.servers) servers.add(address);
            g.put("servers", servers);
            g.put("active", group.last == null ? -1 : group.presets.indexOf(group.last, true));

            Jval presets = Jval.newArray();
            for(Preset preset : group.presets){
                Jval p = Jval.newObject();
                p.put("name", preset.name);
                Jval bundles = Jval.newArray();
                for(Bundle bundle : preset.bundles){
                    Jval b = Jval.newObject();
                    b.put("icon", bundle.icon);
                    Jval keys = Jval.newArray();
                    for(String key : bundle.schematics) keys.add(key);
                    b.put("schematics", keys);
                    bundles.add(b);
                }
                p.put("bundles", bundles);
                presets.add(p);
            }
            g.put("presets", presets);
            list.add(g);
        }
        root.put("version", 2);
        root.put("groups", list);
        root.put("group", groups.indexOf(activeGroup(), true));
        Core.settings.put(setting, root.toString().getBytes(StandardCharsets.UTF_8));
    }

    //endregion
}
