// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import dan200.computercraft.test.shared.WithMinecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.*;

@WithMinecraft
class CollisionTest {
    private static Collision.Result collide(double energy, long seed) {
        return Collision.collide(energy, new SplittableRandom(seed), () -> new ItemStack(Items.NETHER_STAR));
    }

    @ParameterizedTest
    @ValueSource(doubles = { 1, 5, 12.5, 25, 40, 80 })
    void momentumAddsUpToZero(double energy) {
        for (var seed = 0; seed < 20; seed++) {
            var result = collide(energy, seed);
            double px = 0, py = 0, pz = 0;
            for (var particle : result.particles()) {
                px += particle.px();
                py += particle.py();
                pz += particle.pz();
                assertTrue(particle.energy() >= 0);
            }
            var scale = energy * 1000;
            assertEquals(0, px / scale, 1e-9);
            assertEquals(0, py / scale, 1e-9);
            assertEquals(0, pz / scale, 1e-9);
        }
    }

    @Test
    void lowEnergyOnlyScatters() {
        for (var seed = 0; seed < 50; seed++) {
            var result = collide(3, seed);
            assertEquals("elastic", result.kind());
            assertFalse(result.consumed());
            assertTrue(result.product().isEmpty());
            assertEquals(2, result.particles().size());
        }
    }

    @Test
    void exoticMatterNeedsHighEnergy() {
        for (var seed = 0; seed < 200; seed++) assertNotEquals("exotic", collide(19.9, seed).kind());

        var exotic = 0;
        for (var seed = 0; seed < 400; seed++) {
            var result = collide(40, seed);
            if (result.kind().equals("exotic")) {
                exotic++;
                assertEquals(Items.NETHER_STAR, result.product().getItem());
                assertEquals("exotic", result.particles().get(0).name());
            }
        }
        assertTrue(exotic > 180 && exotic < 300, "Made exotic matter " + exotic + " times in 400");
    }

    @Test
    void theResultReadsInLua() {
        var lua = collide(30, 5).toLua("minecraft:nether_star");
        assertTrue(lua.containsKey("kind"));
        assertTrue(lua.containsKey("particles"));
        assertEquals(30.0, lua.get("energy"));
    }
}
