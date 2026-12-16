package net.simpleraces.entity.mechari;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.simpleraces.init.SimpleracesModEntities;
import net.simpleraces.mechari.item.MechariInnateItemService;

import javax.annotation.Nullable;

/** Spawn and bulk-recall entry points for the Mechari item/network layer. */
public final class MechariFamiliarService {
    private MechariFamiliarService() {
    }

    @Nullable
    public static ClockworkMouseEntity spawnMouse(ServerPlayer owner, int tier) {
        ServerLevel level = owner.serverLevel();
        ClockworkMouseEntity mouse = SimpleracesModEntities.CLOCKWORK_MOUSE.get().create(level);
        if (mouse == null) {
            return null;
        }
        Vec3 look = owner.getLookAngle();
        mouse.setPos(owner.getX() + look.x * 0.8D, owner.getY() + 0.1D, owner.getZ() + look.z * 0.8D);
        mouse.setYRot(owner.getYRot());
        mouse.setOwnerUUID(owner.getUUID());
        mouse.command(owner, tier, "decoy");
        level.addFreshEntity(mouse);
        MechariInnateItemService.markConstructDeployed(owner, mouse);
        return mouse;
    }

    @Nullable
    public static SwiftOrnithopterEntity spawnSwift(ServerPlayer owner, int tier) {
        ServerLevel level = owner.serverLevel();
        SwiftOrnithopterEntity swift = SimpleracesModEntities.SWIFT_ORNITHOPTER.get().create(level);
        if (swift == null) {
            return null;
        }
        Vec3 look = owner.getLookAngle();
        swift.setPos(owner.getX() - look.z, owner.getEyeY() + 0.8D, owner.getZ() + look.x);
        swift.setYRot(owner.getYRot());
        swift.setOwnerUUID(owner.getUUID());
        swift.command(owner, tier, "patrol");
        level.addFreshEntity(swift);
        MechariInnateItemService.markConstructDeployed(owner, swift);
        return swift;
    }

    public static int recallOwned(ServerPlayer owner, double radius) {
        AABB area = owner.getBoundingBox().inflate(Math.max(1.0D, radius));
        int recalled = 0;
        for (ClockworkMouseEntity mouse : owner.serverLevel().getEntitiesOfClass(ClockworkMouseEntity.class, area, mouse -> mouse.isOwnedBy(owner))) {
            mouse.recall();
            recalled++;
        }
        for (SwiftOrnithopterEntity swift : owner.serverLevel().getEntitiesOfClass(SwiftOrnithopterEntity.class, area, swift -> swift.isOwnedBy(owner))) {
            swift.recall();
            recalled++;
        }
        return recalled;
    }
}
