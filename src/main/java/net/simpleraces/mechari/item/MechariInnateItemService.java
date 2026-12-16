package net.simpleraces.mechari.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.phys.AABB;
import net.simpleraces.entity.mechari.AbstractMechariConstructEntity;
import net.simpleraces.entity.mechari.MechariConstructEntity;
import net.simpleraces.entity.mechari.SwiftOrnithopterEntity;
import net.simpleraces.mechari.MechariModule;
import net.simpleraces.mechari.station.MechariStationRegistries;
import net.simpleraces.network.SimpleracesModVariables;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Keeps the physical First Mechanism in sync with the canonical Mechari state.
 * Progress remains on the player; item components are a bound visual mirror.
 */
public final class MechariInnateItemService {
    private static final String OWNER_TAG = "MechariOwner";
    private static final String TIER_TAG = "MechariTier";
    private static final String MODULES_TAG = "MechariModules";
    private static final String LEGACY_MODULE_TAG = "MechariModule";
    private static final String PREVIEW_TAG = "MechariPreview";
    private static final String VISUAL_STATE_TAG = "MechariVisualState";
    private static final String COOLDOWN_SECONDS_TAG = "MechariCooldownSeconds";
    private static final String COOLDOWN_TOTAL_SECONDS_TAG = "MechariCooldownTotalSeconds";
    private static final String OVERFLOW_TAG = "SimpleracesMechariOverflow";
    private static final int EMERGENCY_HOTBAR_SLOT = 8;
    private static final long RECOVERY_SCAN_INTERVAL = 100L;
    private static final double CONSTRUCT_RECOVERY_RADIUS = 48.0D;
    private static final Map<UUID, TrackedConstruct> ACTIVE_CONSTRUCTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_RECOVERY_SCANS = new ConcurrentHashMap<>();

    /** Live-state ids stored in custom NBT. The rendered CustomModelData also
     * includes the tier: {@code tier * 4 + stateId}. */
    public enum VisualState {
        READY(0),
        COOLDOWN(1),
        MOUSE_DEPLOYED(2),
        SWIFT_DEPLOYED(3);

        private final int customModelData;

        VisualState(int customModelData) {
            this.customModelData = customModelData;
        }

        public int customModelData() {
            return customModelData;
        }

        public static VisualState fromSerializedId(int id) {
            for (VisualState state : values()) {
                if (state.customModelData == id) {
                    return state;
                }
            }
            return READY;
        }
    }

    private record TrackedConstruct(UUID entityUuid) {
    }

    private MechariInnateItemService() {
    }

    public static boolean isMechanism(ItemStack stack) {
        return !stack.isEmpty() && stack.is(MechariStationRegistries.FIRST_MECHANISM.get());
    }

    public static boolean isBoundTo(ItemStack stack, Player player) {
        if (!isMechanism(stack) || player == null) {
            return false;
        }
        CompoundTag tag = customData(stack);
        return tag.hasUUID(OWNER_TAG) && player.getUUID().equals(tag.getUUID(OWNER_TAG));
    }

    public static boolean canUse(ServerPlayer player, ItemStack stack) {
        if (player == null || player.isSpectator() || !isBoundTo(stack, player)) {
            return false;
        }
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        return vars.selected && vars.mechari;
    }

    public static ItemStack findBound(Player player) {
        if (player == null) {
            return ItemStack.EMPTY;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (isBoundTo(stack, player)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean hasBoundMechanism(ServerPlayer player) {
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        return vars.selected && vars.mechari && !findBound(player).isEmpty();
    }

    /** Ensures that a Mechari carries exactly one owner-bound mechanism. */
    public static void reconcile(ServerPlayer player) {
        boolean changed = restoreOverflow(player);
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        if (!vars.selected || !vars.mechari) {
            ACTIVE_CONSTRUCTS.remove(player.getUUID());
            LAST_RECOVERY_SCANS.remove(player.getUUID());
            if (changed) {
                syncInventory(player);
            }
            return;
        }

        changed |= recoverFromMenu(player, player.containerMenu);
        ItemStack canonical = isBoundTo(player.containerMenu.getCarried(), player)
                ? player.containerMenu.getCarried()
                : ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (!isMechanism(stack)) {
                continue;
            }
            if (!isBoundTo(stack, player)) {
                continue;
            }
            if (canonical.isEmpty()) {
                canonical = stack;
            } else {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                changed = true;
            }
        }

        VisualState visualState = resolveVisualState(player, shouldRunRecoveryScan(player));
        if (canonical.isEmpty()) {
            canonical = createBound(player);
            placeBoundInInventory(player, canonical, true);
            changed = true;
        } else {
            changed |= mirrorPlayerState(canonical, player, vars, visualState);
        }

        if (changed) {
            syncInventory(player);
        }
    }

    public static void refreshBoundStack(ServerPlayer player) {
        ItemStack stack = findBound(player);
        if (stack.isEmpty()) {
            reconcile(player);
            return;
        }
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        if (mirrorPlayerState(stack, player, vars, resolveVisualState(player, false))) {
            syncInventory(player);
        }
    }

    /** Re-evaluates only the item's live model state and syncs it immediately. */
    public static void refreshVisualState(ServerPlayer player) {
        ItemStack stack = findBound(player);
        if (stack.isEmpty()) {
            reconcile(player);
            return;
        }
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        if (mirrorPlayerState(stack, player, vars, resolveVisualState(player, false))) {
            syncInventory(player);
        }
    }

    /** Registers a freshly deployed construct without requiring an entity scan. */
    public static void markConstructDeployed(ServerPlayer owner, AbstractMechariConstructEntity construct) {
        if (owner == null || construct == null || construct.isRemoved()) {
            return;
        }
        ACTIVE_CONSTRUCTS.put(owner.getUUID(), new TrackedConstruct(construct.getUUID()));
        refreshVisualState(owner);
    }

    /**
     * Called when a construct begins returning. The item switches from deployed
     * to cooldown immediately, while the return animation may continue in-world.
     */
    public static void markConstructRecalled(AbstractMechariConstructEntity construct) {
        if (construct == null || construct.level().isClientSide()) {
            return;
        }
        UUID ownerUuid = construct.getOwnerUUID();
        if (ownerUuid == null) {
            return;
        }
        ACTIVE_CONSTRUCTS.computeIfPresent(ownerUuid, (ignored, tracked) ->
                tracked.entityUuid().equals(construct.getUUID()) ? null : tracked);
        Player owner = construct.getOwningPlayer();
        if (owner instanceof ServerPlayer serverPlayer) {
            SimpleracesModVariables.PlayerVariables vars =
                    SimpleracesModVariables.getPlayerVariables(serverPlayer);
            if (MechariModule.has(vars, MechariModule.RECOVERY_SPOOL)) {
                long now = serverPlayer.level().getGameTime();
                vars.mechariUpgradeCooldownUntil = Math.min(
                        vars.mechariUpgradeCooldownUntil, now + 40L);
                vars.syncPlayerVariables(serverPlayer);
            }
            refreshVisualState(serverPlayer);
        }
    }

    /** Fast tracked lookup with a one-off recovery scan for legacy/orphaned constructs. */
    @Nullable
    public static MechariConstructEntity findActiveConstruct(ServerPlayer player) {
        AbstractMechariConstructEntity construct = resolveTrackedConstruct(player);
        return construct != null ? construct : recoverOwnedConstruct(player);
    }

    public static void revoke(Player player) {
        ACTIVE_CONSTRUCTS.remove(player.getUUID());
        LAST_RECOVERY_SCANS.remove(player.getUUID());
        boolean changed = false;
        if (isBoundTo(player.containerMenu.getCarried(), player)) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        for (Slot slot : player.containerMenu.slots) {
            if (isBoundTo(slot.getItem(), player)) {
                slot.set(ItemStack.EMPTY);
                slot.setChanged();
                changed = true;
            }
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (isBoundTo(player.getInventory().getItem(slot), player)) {
                player.getInventory().setItem(slot, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (player instanceof ServerPlayer serverPlayer) {
            changed |= restoreOverflow(serverPlayer);
            if (changed) {
                syncInventory(serverPlayer);
            }
        }
    }

    /**
     * Pulls this player's mechanism out of a closing/open external menu. Foreign
     * mechanisms are deliberately left untouched.
     */
    public static boolean recoverFromMenu(ServerPlayer player, AbstractContainerMenu menu) {
        if (menu == null) {
            return false;
        }

        boolean changed = false;
        ItemStack canonical = null;
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (slot.container == player.getInventory() || !isBoundTo(stack, player)) {
                continue;
            }

            if (canonical == null) {
                canonical = findBound(player);
            }
            slot.set(ItemStack.EMPTY);
            slot.setChanged();
            if (canonical.isEmpty()) {
                placeBoundInInventory(player, stack, false);
                canonical = findBound(player);
            }
            changed = true;
        }
        return changed;
    }

    public static ItemStack createBound(ServerPlayer player) {
        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        ItemStack stack = new ItemStack(MechariStationRegistries.FIRST_MECHANISM.get());
        mirrorPlayerState(stack, player, vars, resolveVisualState(player, false));
        return stack;
    }

    /** Creates a non-usable stack for JEI and station previews. */
    public static ItemStack createPreview(int tier) {
        return createPreview(tier, 0);
    }

    /** Creates a non-usable preview with a specific module loadout. */
    public static ItemStack createPreview(int tier, int moduleMask) {
        ItemStack stack = new ItemStack(MechariStationRegistries.FIRST_MECHANISM.get());
        mirrorState(stack, null, tier, moduleMask, true, VisualState.READY,
                0, cooldownTotalSecondsForTier(tier));
        return stack;
    }

    public static int getTier(ItemStack stack) {
        return Math.max(0, Math.min(4, customData(stack).getInt(TIER_TAG)));
    }

    public static int getModuleMask(ItemStack stack) {
        CompoundTag tag = customData(stack);
        if (tag.contains(MODULES_TAG, Tag.TAG_INT)) {
            return MechariModule.sanitize(tag.getInt(MODULES_TAG));
        }
        return MechariModule.migrateLegacyModule(tag.getString(LEGACY_MODULE_TAG));
    }

    public static VisualState getVisualState(ItemStack stack) {
        return VisualState.fromSerializedId(customData(stack).getInt(VISUAL_STATE_TAG));
    }

    public static int getCooldownSeconds(ItemStack stack) {
        return Math.max(0, customData(stack).getInt(COOLDOWN_SECONDS_TAG));
    }

    public static int getCooldownTotalSeconds(ItemStack stack) {
        return Math.max(1, customData(stack).getInt(COOLDOWN_TOTAL_SECONDS_TAG));
    }

    public static boolean isPreview(ItemStack stack) {
        return customData(stack).getBoolean(PREVIEW_TAG);
    }

    public static boolean hasOwner(ItemStack stack) {
        return isMechanism(stack) && customData(stack).hasUUID(OWNER_TAG);
    }

    private static boolean mirrorState(
            ItemStack stack,
            UUID owner,
            int rawTier,
            int moduleMask,
            boolean preview,
            VisualState visualState,
            int cooldownSeconds,
            int cooldownTotalSeconds
    ) {
        int tier = Math.max(0, Math.min(4, rawTier));
        CompoundTag before = customData(stack);
        CompoundTag desired = before.copy();
        if (owner == null) {
            desired.remove(OWNER_TAG);
        } else {
            desired.putUUID(OWNER_TAG, owner);
        }
        desired.putInt(TIER_TAG, tier);
        desired.putInt(MODULES_TAG, MechariModule.sanitize(moduleMask));
        desired.remove(LEGACY_MODULE_TAG);
        desired.putBoolean(PREVIEW_TAG, preview);
        desired.putInt(VISUAL_STATE_TAG, visualState.customModelData());
        desired.putInt(COOLDOWN_SECONDS_TAG, Math.max(0, cooldownSeconds));
        desired.putInt(COOLDOWN_TOTAL_SECONDS_TAG, Math.max(1, cooldownTotalSeconds));

        int customModelData = tier * VisualState.values().length + visualState.customModelData();
        boolean changed = !desired.equals(before)
                || stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.DEFAULT).value()
                != customModelData;
        if (changed) {
            CustomData.set(DataComponents.CUSTOM_DATA, stack, desired);
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(customModelData));
        }
        return changed;
    }

    private static boolean mirrorPlayerState(
            ItemStack stack,
            ServerPlayer player,
            SimpleracesModVariables.PlayerVariables vars,
            VisualState visualState
    ) {
        long remainingTicks = Math.max(0L,
                vars.mechariUpgradeCooldownUntil - player.level().getGameTime());
        int remainingSeconds = (int) Math.min(Integer.MAX_VALUE,
                (remainingTicks + 19L) / 20L);
        return mirrorState(stack, player.getUUID(), vars.mechariUpgradeTier,
                vars.mechariInstalledModules, false, visualState,
                remainingSeconds, cooldownTotalSecondsForTier(vars.mechariUpgradeTier));
    }

    private static int cooldownTotalSecondsForTier(int tier) {
        if (tier >= 4) {
            return 22;
        }
        if (tier >= 3) {
            return 26;
        }
        return 30;
    }

    private static VisualState resolveVisualState(ServerPlayer player, boolean allowRecoveryScan) {
        AbstractMechariConstructEntity construct = resolveTrackedConstruct(player);
        if (construct == null && allowRecoveryScan) {
            construct = recoverOwnedConstruct(player);
        }
        if (construct != null) {
            return visualStateFor(construct);
        }

        SimpleracesModVariables.PlayerVariables vars = SimpleracesModVariables.getPlayerVariables(player);
        return vars.mechariUpgradeCooldownUntil > player.level().getGameTime()
                ? VisualState.COOLDOWN
                : VisualState.READY;
    }

    @Nullable
    private static AbstractMechariConstructEntity resolveTrackedConstruct(ServerPlayer player) {
        TrackedConstruct tracked = ACTIVE_CONSTRUCTS.get(player.getUUID());
        if (tracked == null) {
            return null;
        }
        Entity entity = player.serverLevel().getEntity(tracked.entityUuid());
        if (entity instanceof AbstractMechariConstructEntity construct
                && construct.isAlive()
                && !construct.isRemoved()
                && !construct.isRecalling()
                && construct.isOwnedBy(player)) {
            return construct;
        }
        ACTIVE_CONSTRUCTS.remove(player.getUUID(), tracked);
        return null;
    }

    @Nullable
    private static AbstractMechariConstructEntity recoverOwnedConstruct(ServerPlayer player) {
        LAST_RECOVERY_SCANS.put(player.getUUID(), player.level().getGameTime());
        AABB area = player.getBoundingBox().inflate(CONSTRUCT_RECOVERY_RADIUS);
        for (AbstractMechariConstructEntity construct : player.serverLevel().getEntitiesOfClass(
                AbstractMechariConstructEntity.class, area,
                entity -> entity.isAlive() && !entity.isRecalling() && entity.isOwnedBy(player))) {
            ACTIVE_CONSTRUCTS.put(player.getUUID(), new TrackedConstruct(construct.getUUID()));
            return construct;
        }
        return null;
    }

    private static boolean shouldRunRecoveryScan(ServerPlayer player) {
        long now = player.level().getGameTime();
        Long last = LAST_RECOVERY_SCANS.get(player.getUUID());
        return last == null || now - last >= RECOVERY_SCAN_INTERVAL;
    }

    private static VisualState visualStateFor(AbstractMechariConstructEntity construct) {
        return construct instanceof SwiftOrnithopterEntity
                ? VisualState.SWIFT_DEPLOYED
                : VisualState.MOUSE_DEPLOYED;
    }

    private static CompoundTag customData(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void storeOverflow(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        CompoundTag persisted = persistedData(player);
        ListTag overflow = persisted.getList(OVERFLOW_TAG, Tag.TAG_COMPOUND);
        overflow.add(stack.saveOptional(player.registryAccess()));
        persisted.put(OVERFLOW_TAG, overflow);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void placeBoundInInventory(ServerPlayer player, ItemStack mechanism, boolean notify) {
        ItemStack inserted = mechanism.copy();
        if (player.getInventory().add(inserted)) {
            return;
        }

        ItemStack displaced = player.getInventory().getItem(EMERGENCY_HOTBAR_SLOT);
        if (!displaced.isEmpty()) {
            storeOverflow(player, displaced.copy());
        }
        player.getInventory().setItem(EMERGENCY_HOTBAR_SLOT, mechanism.copy());
        if (notify) {
            player.displayClientMessage(Component.translatable(
                    "message.simpleraces.mechari.item_reserved_slot"), true);
        }
    }

    private static boolean restoreOverflow(ServerPlayer player) {
        CompoundTag persisted = persistedData(player);
        ListTag overflow = persisted.getList(OVERFLOW_TAG, Tag.TAG_COMPOUND);
        if (overflow.isEmpty()) {
            return false;
        }

        boolean changed = false;
        ListTag remaining = new ListTag();
        for (Tag entry : overflow) {
            if (!(entry instanceof CompoundTag stackTag)) {
                continue;
            }
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), stackTag);
            if (stack.isEmpty()) {
                continue;
            }
            // A bound mechanism is recreated from canonical race state; it must
            // never survive in the overflow escrow after a race reset.
            if (isBoundTo(stack, player)) {
                changed = true;
                continue;
            }
            int previousCount = stack.getCount();
            boolean fullyRestored = player.getInventory().add(stack);
            if (fullyRestored || stack.getCount() != previousCount) {
                changed = true;
            }
            if (!stack.isEmpty()) {
                remaining.add(stack.saveOptional(player.registryAccess()));
            }
        }

        if (remaining.isEmpty()) {
            persisted.remove(OVERFLOW_TAG);
        } else {
            persisted.put(OVERFLOW_TAG, remaining);
        }
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        return changed;
    }

    private static CompoundTag persistedData(Player player) {
        CompoundTag root = player.getPersistentData();
        return root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)
                ? root.getCompound(Player.PERSISTED_NBT_TAG)
                : new CompoundTag();
    }

    private static void syncInventory(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        if (player.containerMenu != player.inventoryMenu) {
            player.containerMenu.broadcastChanges();
        }
    }
}
