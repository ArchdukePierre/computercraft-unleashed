// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.material;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

public final class RadiationEffect extends MobEffect {
    RadiationEffect() {
        super(MobEffectCategory.HARMFUL, 0x9BE34B);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide) entity.hurt(Radiation.damage(entity.level()), 1.0f);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        var interval = 60 >> Math.min(amplifier, 5);
        return interval <= 0 || duration % interval == 0;
    }
}
