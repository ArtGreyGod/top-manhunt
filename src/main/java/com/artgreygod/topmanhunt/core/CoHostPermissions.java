package com.artgreygod.topmanhunt.core;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;

public class CoHostPermissions {
    private final EnumSet<HostPermission> granted;

    public CoHostPermissions() {
        this.granted = EnumSet.noneOf(HostPermission.class);
    }

    private CoHostPermissions(EnumSet<HostPermission> granted) {
        this.granted = granted;
    }

    public static CoHostPermissions allGranted() {
        return new CoHostPermissions(EnumSet.allOf(HostPermission.class));
    }

    public boolean has(HostPermission permission) {
        return permission != null && granted.contains(permission);
    }

    public void set(HostPermission permission, boolean value) {
        if (permission == null) {
            return;
        }
        if (value) {
            granted.add(permission);
        } else {
            granted.remove(permission);
        }
    }

    public CoHostPermissions copy() {
        return new CoHostPermissions(EnumSet.copyOf(granted));
    }

    public Map<String, Boolean> toKeyMap() {
        Map<String, Boolean> map = new LinkedHashMap<String, Boolean>();
        for (HostPermission perm : HostPermission.values()) {
            map.put(perm.getKey(), Boolean.valueOf(has(perm)));
        }
        return map;
    }

    public static CoHostPermissions fromKeyMap(Map<String, Boolean> map) {
        CoHostPermissions perms = allGranted();
        if (map == null) {
            return perms;
        }
        for (Map.Entry<String, Boolean> entry : map.entrySet()) {
            HostPermission perm = HostPermission.fromKey(entry.getKey());
            if (perm != null && entry.getValue() != null) {
                perms.set(perm, entry.getValue().booleanValue());
            }
        }
        return perms;
    }
}
