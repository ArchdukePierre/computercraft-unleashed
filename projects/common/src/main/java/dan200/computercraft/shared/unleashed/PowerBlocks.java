// SPDX-FileCopyrightText: 2026 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.unleashed;

import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class PowerBlocks {
    private PowerBlocks() {
    }

    public static final DirectionProperty FACING = MachineBlock.FACING;
    public static final DirectionProperty FACING6 = BlockStateProperties.FACING;
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final BooleanProperty SPINNING = BooleanProperty.create("spinning");
    public static final IntegerProperty GLOW = IntegerProperty.create("glow", 0, 3);
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 4);
    public static final IntegerProperty LEVEL = BlockStateProperties.LEVEL;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
}
