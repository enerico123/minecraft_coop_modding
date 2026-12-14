package com.couscous.clone.entity;

public enum OrderType {
    NONE, MINE_FORWARD, FOLLOW, STAY, RETURN;

    public static OrderType byId(int id) {
        OrderType[] values = values();
        return id >= 0 && id < values.length ? values[id] : NONE;
    }
}
