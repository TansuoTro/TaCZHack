package com.tacz.guns.entity.shooter;

import com.tacz.guns.api.entity.ReloadState;

public class ShooterDataHolder {
    public long baseTimestamp;
    public long shootTimestamp;
    public long lastShootTimestamp;
    public long meleeTimestamp;
    public long drawTimestamp;
    public long boltTimestamp;
    public boolean isBolting;
    public float aimingProgress;
    public long aimingTimestamp;
    public boolean isAiming;
    public long reloadTimestamp;
    public ReloadState.StateType reloadStateType;
    public int shootCount;
    public long heatTimestamp;
    public boolean isCrawling;
    public float sprintTimeS;
    public long sprintTimestamp;
}
