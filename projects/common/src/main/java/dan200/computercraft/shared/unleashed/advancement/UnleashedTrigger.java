// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed.advancement;

import com.google.gson.JsonObject;
import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.shared.unleashed.MachineBlockEntity;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public final class UnleashedTrigger extends SimpleCriterionTrigger<UnleashedTrigger.Instance> {
    private static final ResourceLocation ID = new ResourceLocation(ComputerCraftAPI.MOD_ID, "unleashed");
    public static final UnleashedTrigger INSTANCE = new UnleashedTrigger();

    private UnleashedTrigger() {
    }

    public static void register() {
        CriteriaTriggers.register(INSTANCE);
    }

    @Override
    public ResourceLocation getId() {
        return ID;
    }

    @Override
    protected Instance createInstance(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        return new Instance(player, GsonHelper.getAsString(json, "event"));
    }

    public static void award(ServerPlayer player, String event) {
        INSTANCE.trigger(player, instance -> instance.event.equals(event));
    }

    public static void award(ServerLevel level, @Nullable UUID player, String event) {
        if (player == null) return;
        var online = level.getServer().getPlayerList().getPlayer(player);
        if (online != null) award(online, event);
    }

    public static void award(ServerLevel level, MachineBlockEntity machine, String event) {
        award(level, machine.getOwner(), event);
    }

    public static final class Instance extends AbstractCriterionTriggerInstance {
        private final String event;

        public Instance(ContextAwarePredicate player, String event) {
            super(ID, player);
            this.event = event;
        }

        @Override
        public JsonObject serializeToJson(SerializationContext context) {
            var json = super.serializeToJson(context);
            json.addProperty("event", event);
            return json;
        }
    }
}
