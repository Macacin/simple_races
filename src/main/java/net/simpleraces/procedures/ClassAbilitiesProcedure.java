package net.simpleraces.procedures;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;

/**
 * Retained as a compatibility entry point for old generated calls.
 *
 * <p>The live mechanics previously duplicated Dwarf and Merfolk effects from
 * the race delegates every player tick. Those effects now have a single owner
 * in {@code DwarfRaceMechanics} and {@code MerfolkRaceMechanics}.</p>
 */
@Deprecated(forRemoval = false)
public final class ClassAbilitiesProcedure {
    private ClassAbilitiesProcedure() {
    }

    public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
        // Compatibility no-op. RaceMechanicsProcedure dispatches all live logic.
    }
}





