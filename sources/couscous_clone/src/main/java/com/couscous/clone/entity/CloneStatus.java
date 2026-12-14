package com.couscous.clone.entity;

public enum CloneStatus {
    IDLE, MINING, MINING_VEIN, FOLLOWING, STAYING, NEEDS_TOOL, BLOCKED, RETURNING;

    public static CloneStatus byId(int id) {
        CloneStatus[] values = values();
        return id >= 0 && id < values.length ? values[id] : IDLE;
    }

    public String translationKey() {
        return "status.couscous_clone." + name().toLowerCase();
    }
}
