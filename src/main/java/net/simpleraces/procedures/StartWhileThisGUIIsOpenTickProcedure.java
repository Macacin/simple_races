package net.simpleraces.procedures;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;

/** Legacy GUI-tick hook. Opening selection screens from a GUI tick is intentionally disabled. */
public final class StartWhileThisGUIIsOpenTickProcedure {
    private StartWhileThisGUIIsOpenTickProcedure() {}

    public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
        // RaceSelectionManager is the sole owner of opening selection sessions.
    }
}
