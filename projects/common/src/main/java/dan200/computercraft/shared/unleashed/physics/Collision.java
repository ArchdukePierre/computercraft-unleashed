// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.physics;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

public final class Collision {
    private static final String[] NAMES = { "photon", "electron", "muon", "pion", "kaon", "proton" };
    private static final double[] WEIGHTS = { 0.30, 0.15, 0.15, 0.25, 0.10, 0.05 };
    private static final Item[] TRANSMUTED = { Items.REDSTONE, Items.GLOWSTONE_DUST, Items.LAPIS_LAZULI, Items.QUARTZ };

    private Collision() {
    }

    public record Particle(String name, double px, double py, double pz, double energy) {
        Map<String, Object> toLua() {
            var out = new HashMap<String, Object>();
            out.put("name", name);
            out.put("px", round(px));
            out.put("py", round(py));
            out.put("pz", round(pz));
            out.put("energy", round(energy));
            return out;
        }
    }

    public record Result(double energy, String kind, ItemStack product, boolean consumed, List<Particle> particles) {
        public Map<String, Object> toLua(@Nullable String productName) {
            var out = new HashMap<String, Object>();
            out.put("energy", round(energy));
            out.put("kind", kind);
            if (productName != null) out.put("product", productName);
            out.put("consumed", consumed);
            var list = new ArrayList<Map<String, Object>>();
            for (var particle : particles) list.add(particle.toLua());
            out.put("particles", list);
            return out;
        }
    }

    public static Result collide(double energy, RandomGenerator random, Supplier<ItemStack> exotic) {
        String kind;
        var product = ItemStack.EMPTY;
        var consumed = true;
        if (energy < 5) {
            kind = "elastic";
            consumed = false;
        } else if (energy >= 20 && random.nextDouble() < Math.min(0.75, (energy - 20) / 40 + 0.1)) {
            kind = "exotic";
            product = exotic.get();
        } else if (random.nextDouble() < Math.min(0.5, (energy - 5) / 30)) {
            kind = "transmutation";
            product = new ItemStack(TRANSMUTED[random.nextInt(TRANSMUTED.length)], 1 + random.nextInt(2));
        } else {
            kind = "shower";
        }
        return new Result(energy, kind, product, consumed, particles(energy, kind, random));
    }

    private static List<Particle> particles(double energy, String kind, RandomGenerator random) {
        var total = energy * 1000;
        var count = kind.equals("elastic") ? 2 : Math.min(12, 3 + (int) (energy / 5));
        var out = new ArrayList<Particle>(count);
        double sx = 0, sy = 0, sz = 0;

        var shares = new double[count];
        var sum = 0.0;
        for (var i = 0; i < count; i++) {
            shares[i] = -Math.log(1 - random.nextDouble() * 0.999);
            sum += shares[i];
        }

        for (var i = 0; i < count - 1; i++) {
            var e = total * shares[i] / sum;
            var theta = Math.acos(2 * random.nextDouble() - 1);
            var phi = random.nextDouble() * Math.PI * 2;
            double px = e * Math.sin(theta) * Math.cos(phi), py = e * Math.sin(theta) * Math.sin(phi), pz = e * Math.cos(theta);
            var name = i == 0 && kind.equals("exotic") ? "exotic" : kind.equals("elastic") ? "proton" : pick(random);
            out.add(new Particle(name, px, py, pz, e));
            sx += px;
            sy += py;
            sz += pz;
        }

        var last = Math.sqrt(sx * sx + sy * sy + sz * sz);
        var lastName = kind.equals("elastic") ? "proton" : pick(random);
        out.add(new Particle(lastName, -sx, -sy, -sz, Math.max(last, total * shares[count - 1] / sum)));
        return out;
    }

    private static String pick(RandomGenerator random) {
        var roll = random.nextDouble();
        for (var i = 0; i < NAMES.length; i++) {
            roll -= WEIGHTS[i];
            if (roll <= 0) return NAMES[i];
        }
        return NAMES[NAMES.length - 1];
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
