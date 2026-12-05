package com.tacz.guns.api.entity;

import com.tacz.guns.entity.shooter.ShooterDataHolder;
import net.minecraft.world.entity.LivingEntity;

public interface IGunOperator {
    static IGunOperator fromLivingEntity(LivingEntity entity) {
        return null;
    }

    long getSynShootCoolDown();
    long getSynMeleeCoolDown();
    float getSynAimingProgress();
    boolean getSynIsAiming();
    ShooterDataHolder getDataHolder();
}
