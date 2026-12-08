// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.material;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Radiation {
    private Radiation() {
    }

    public static DamageSource damage(Level level) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(MaterialRegistry.RADIATION_DAMAGE));
    }

    public static int expose(ServerLevel level, Vec3 centre, double radius, int amplifier, int duration) {
        var exposed = 0;
        var effect = MaterialRegistry.MobEffects.RADIATION.get();
        for (var entity : level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(radius))) {
            if (entity instanceof Player player && (player.isCreative() || player.isSpectator())) continue;
            var distance = entity.position().distanceTo(centre);
            if (distance > radius) continue;
            var level2 = distance <= radius / 2 ? amplifier : Math.max(0, amplifier - 1);
            var current = entity.getEffect(effect);
            if (current != null && current.getAmplifier() > level2 && current.getDuration() > duration / 2) continue;
            entity.addEffect(new MobEffectInstance(effect, duration, level2, false, true, true));
            exposed++;
        }
        return exposed;
    }
}
