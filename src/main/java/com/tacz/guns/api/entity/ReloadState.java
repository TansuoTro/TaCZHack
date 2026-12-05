package com.tacz.guns.api.entity;

public class ReloadState {
    public enum StateType {
        NOT_RELOADING, EMPTY_RELOAD_FEEDING, EMPTY_RELOAD_FINISHING,
        TACTICAL_RELOAD_FEEDING, TACTICAL_RELOAD_FINISHING
    }
}
