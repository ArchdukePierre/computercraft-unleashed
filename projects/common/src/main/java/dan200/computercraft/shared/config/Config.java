// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dan200.computercraft.shared.config;

import dan200.computercraft.shared.computer.core.ComputerOwnership;
import dan200.computercraft.shared.peripheral.monitor.MonitorRenderer;

/**
 * ComputerCraft's global config.
 *
 * @see ConfigSpec The definition of our config values.
 */
public final class Config {
    public static int computerSpaceLimit = 1024 * 1024 * 1024;
    public static int floppySpaceLimit = 64 * 1024 * 1024;
    public static int uploadMaxSize = 16 * 1024 * 1024;
    public static boolean clipboardAccess = true;
    public static ComputerOwnership.Mode fileAccess = ComputerOwnership.Mode.OWNER;
    public static boolean privateComputers = true;
    public static int codeTabletRange = 256;
    public static boolean keepLoaded = true;
    public static int keepLoadedPerPlayer = 8;
    public static int keepLoadedPerWorld = 128;
    public static boolean keepLoadedOwnerOffline = true;
    public static boolean fissionMeltdown = true;
    public static boolean commandRequireCreative = true;

    public static boolean enableCommandBlock = false;
    public static int modemRange = 64;
    public static int modemHighAltitudeRange = 384;
    public static int modemRangeDuringStorm = 64;
    public static int modemHighAltitudeRangeDuringStorm = 384;
    public static int maxNotesPerTick = 8;
    public static MonitorRenderer monitorRenderer = MonitorRenderer.BEST;
    public static int monitorDistance = 65;
    public static long monitorBandwidth = 1_000_000;

    public static boolean turtlesNeedFuel = true;
    public static int turtleFuelLimit = 20000;
    public static int advancedTurtleFuelLimit = 100000;
    public static boolean turtlesCanPush = true;

    public static final int DEFAULT_COMPUTER_TERM_WIDTH = 51;
    public static final int DEFAULT_COMPUTER_TERM_HEIGHT = 19;

    public static final int TURTLE_TERM_WIDTH = 39;
    public static final int TURTLE_TERM_HEIGHT = 13;

    public static final int DEFAULT_POCKET_TERM_WIDTH = 26;
    public static final int DEFAULT_POCKET_TERM_HEIGHT = 20;

    public static int monitorWidth = 8;
    public static int monitorHeight = 6;

    public static int uploadNagDelay = 5;
    public static boolean clipboardFromComputers = true;

    public static long capacity(int limit) {
        return limit <= 0 ? Long.MAX_VALUE : limit;
    }

    private Config() {
    }
}
