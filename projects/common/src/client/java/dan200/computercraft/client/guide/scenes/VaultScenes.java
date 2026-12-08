// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.client.guide.scenes;

import dan200.computercraft.client.guide.GuideScene;
import dan200.computercraft.shared.ModRegistry;
import dan200.computercraft.shared.unleashed.UnleashedRegistry;
import dan200.computercraft.shared.unleashed.sorter.AutoSorterBlock;
import dan200.computercraft.shared.unleashed.vault.VaultCoreBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dan200.computercraft.client.guide.GuideScene.at;
import static dan200.computercraft.client.guide.scenes.ComputerScenes.computer;
import static dan200.computercraft.client.guide.scenes.GuideContent.facing;
import static dan200.computercraft.client.guide.scenes.GuideContent.with;

final class VaultScenes {
    static final List<Supplier<? extends ItemLike>> ITEMS = List.of(
        UnleashedRegistry.Items.VAULT_CORE,
        UnleashedRegistry.Items.VAULT_LINK,
        UnleashedRegistry.Items.AUTO_SORTER
    );

    private static final int ITEM_FLOW = 0xFFC9B08A;

    private VaultScenes() {
    }

    static void register(Consumer<GuideScene> out) {
        out.accept(core());
        out.accept(link());
        out.accept(sorter());
    }

    private static BlockState barrel() {
        return facing(Blocks.BARREL, Direction.UP);
    }

    private static BlockState chest() {
        return facing(Blocks.CHEST, Direction.SOUTH);
    }

    private static BlockState solar() {
        return UnleashedRegistry.Blocks.PHOTOVOLTAIC_PANEL.get().defaultBlockState();
    }

    private static BlockState core(boolean on) {
        return with(UnleashedRegistry.Blocks.VAULT_CORE.get().defaultBlockState(), VaultCoreBlock.ON, on);
    }

    private static List<BlockPos> wall(int x0, int x1, int height) {
        var out = new ArrayList<BlockPos>();
        for (var y = 1; y <= height; y++) {
            for (var x = x0; x <= x1; x++) out.add(at(x, y, 1));
        }
        return out;
    }

    private static GuideScene core() {
        var b = GuideScene.create("vault/core", "The Vault", UnleashedRegistry.Items.VAULT_CORE.get())
            .floor(9, 6);
        var core = at(4, 1, 3);
        var pickup = at(4, 2, 3);
        var storage = wall(1, 7, 2);

        b.step("A list of everything you own");
        b.place(barrel(), storage);
        b.place(core(false), core);
        b.highlight(at(1, 1, 1), at(7, 2, 1), GuideScene.FOCUS);
        b.flow(GuideScene.DATA, at(2, 2, 1), at(3, 1, 2), core);
        b.flow(GuideScene.DATA, at(6, 2, 1), at(5, 1, 2), core);
        b.text("A Vault Core keeps a list of everything in the chests, barrels and shulker boxes within 16 blocks. Fill them any way you like: sorting stops mattering.", 4.5, 1.5, 3.5);
        b.wait(110);

        b.step("Give it a little power");
        b.place(solar(), at(5, 1, 3));
        b.flow(GuideScene.POWER, at(5, 1, 3), core);
        b.wait(10);
        b.set(core(true), core);
        b.text("Moving an item costs 1 FE, so a little power goes a long way: one solar panel or a hydro turbine beside the core is plenty. A light on its side shows it has power.", 5.5, 1.5, 3.5);
        b.wait(90);

        b.step("The pickup chest");
        b.place(chest(), pickup);
        b.highlight(pickup);
        b.text("Put a chest or barrel on top of the core. What you take arrives there.", 4.5, 2.5, 3.5);
        b.wait(80);

        b.step("Find anything, take it");
        b.place(computer(ModRegistry.Blocks.COMPUTER_ADVANCED.get(), true), at(3, 1, 3));
        b.terminal(3.5, 2.6, 3.5, "Find: iron", " Iron Ingot      412", " Raw Iron         96", " Iron Block        9");
        b.flow(ITEM_FLOW, at(2, 1, 1), at(3, 1, 2), core, pickup);
        b.text("Run the Vault app on a computer next to the core: it is on the home screen, or type vault. Type a few letters; Enter takes a stack, Tab takes one.", 3.5, 1.5, 3.5);
        b.wait(120);

        b.step("Put things away");
        b.use(Items.COBBLESTONE, "Drop things in the top chest", 4.5, 2.6, 3.6);
        b.flow(ITEM_FLOW, pickup, core, at(5, 1, 2), at(6, 1, 1));
        b.text("Choose Put away in the app's menu (Ctrl): everything in the top chest goes into storage, next to items of the same kind.", 4.5, 2.5, 3.5);
        b.wait(110);

        b.step("Programs do the rest");
        b.program("`vault.find(\"iron\")`, `vault.count(\"torch\")`, `vault.pull(\"coal\", 16, \"bottom\")` and `vault.store()`: keep stock topped up, feed machines, or warn you when something runs low.", 4.5, 1.5, 3.5);
        b.text("The Vault app itself is a short program to read and copy: rom/programs/vault.lua.");
        b.wait(120);
        return b.build();
    }

    private static GuideScene link() {
        var link = UnleashedRegistry.Items.VAULT_LINK.get();
        var b = GuideScene.create("vault/link", "The Vault Link", link)
            .floor(12, 5);
        var core = at(1, 1, 2);
        var you = at(10, 1, 2);

        b.step("Tune a Vault Link");
        b.placeTogether(barrel(), wall(0, 2, 2));
        b.placeTogether(core(true), List.of(core));
        b.placeTogether(chest(), List.of(at(1, 2, 2)));
        b.placeTogether(solar(), List.of(at(2, 1, 2)));
        b.use(link, "Use it on your Vault Core", 1.5, 1.6, 3.1);
        b.text("Use a Vault Link on your Vault Core to tune it to that core. Then craft it onto a pocket computer.", 1.5, 1.5, 2.5);
        b.wait(100);

        b.step("Your storage in your pocket");
        b.use(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), "The Vault app", you.getX() + 0.5, 1.6, 2.5);
        b.flow(ITEM_FLOW, core, at(5, 3, 2), you);
        b.measure(new Vec3(1.5, 1.05, 3.4), new Vec3(10.5, 1.05, 3.4), "any distance");
        b.text("Open the Vault app on that pocket computer anywhere in the same dimension. What you take lands in your inventory.", you.getX() + 0.5, 1.5, 2.5);
        b.wait(110);

        b.step("Distance costs power");
        b.text("Each item costs the core 1 FE, plus 1 FE for every 64 blocks between you. The app shows the cost of each item.", 1.5, 1.5, 2.5);
        b.wait(90);

        b.step("Other dimensions");
        b.use(UnleashedRegistry.Items.ENTANGLED_CRYSTAL.get(), "An entangled crystal inside", 1.5, 1.6, 3.1);
        b.text("With an entangled crystal in it, the core reaches you in the Nether and the End too, for 64 FE an item.", 1.5, 1.5, 2.5);
        b.wait(100);

        b.step("Tune it again anywhere near");
        b.text("Standing near another Vault Core of yours? Press Ctrl in the app and choose Link.", you.getX() + 0.5, 1.5, 2.5);
        b.wait(80);
        return b.build();
    }
    private static BlockState sorter(boolean active) {
        return with(UnleashedRegistry.Blocks.AUTO_SORTER.get().defaultBlockState(), AutoSorterBlock.ACTIVE, active);
    }

    private static GuideScene sorter() {
        var b = GuideScene.create("storage/sorter", "The Auto Sorter", UnleashedRegistry.Items.AUTO_SORTER.get())
            .floor(9, 6);
        var sorter = at(4, 1, 3);
        var input = at(4, 2, 3);
        var storage = wall(1, 7, 2);

        b.step("Put it against your storage");
        b.place(barrel(), storage);
        b.place(barrel(), at(4, 1, 2));
        b.place(sorter(false), sorter);
        b.highlight(at(1, 1, 1), at(7, 2, 1), GuideScene.FOCUS);
        b.text("Put an Auto Sorter against your chests, barrels or shulker boxes, Sophisticated Storage's too. It looks after every container joined to it, and every container joined to those.", 4.5, 1.5, 3.5);
        b.wait(120);

        b.step("Give it a little power");
        b.place(solar(), at(5, 1, 3));
        b.flow(GuideScene.POWER, at(5, 1, 3), sorter);
        b.text("Moving an item costs 1 FE: one solar panel or a hydro turbine beside it is plenty.", 5.5, 1.5, 3.5);
        b.wait(80);

        b.step("Drop things on top");
        b.place(chest(), input);
        b.set(sorter(true), sorter);
        b.use(Items.COBBLESTONE, "Drop anything in", 4.5, 2.6, 3.6);
        b.flow(ITEM_FLOW, input, sorter, at(4, 1, 2), at(2, 1, 1));
        b.flow(ITEM_FLOW, input, sorter, at(4, 1, 2), at(6, 2, 1));
        b.text("Put a chest or barrel on top and drop anything in it. Each item goes to the container that already holds it, or else one with things of its kind, or else an empty one.", 4.5, 2.5, 3.5);
        b.wait(130);

        b.step("Empty a backpack");
        b.text("Carry a Sophisticated backpack? Place it on top instead of the chest, and the sorter empties it into your storage.", 4.5, 2.5, 3.5);
        b.wait(90);

        b.step("Tidy and gathered");
        b.highlight(at(1, 1, 1), at(7, 2, 1), GuideScene.GOOD);
        b.text("It also tidies each container, merging stacks and putting them in order, and moves an item scattered over several containers into one.", 4.5, 1.5, 1.5);
        b.wait(110);

        b.step("Choose what it does");
        b.text("Sneak and use it to choose: sort everything, only put away, only tidy, or off.", 4.5, 1.5, 3.5);
        b.program("`sorter.setMode(\"input\")`, `sorter.sortNow()` and `sorter.getCategory(\"iron_ingot\")` from a computer next to it.", 4.5, 2.5, 3.5);
        b.wait(110);
        return b.build();
    }
}
