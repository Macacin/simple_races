package net.simpleraces.procedures.race;

import net.minecraft.world.entity.player.Player;
import net.simpleraces.configuration.SimpleRPGRacesConfiguration;
import net.simpleraces.network.SimpleracesModVariables;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

public final class RaceCarryCapacityHandler {
    private static final String LAST_CAPACITY_TAG = "simpleraces.raceCarryCapacity";
    private static final String CAPACITY_SESSION_TAG = "simpleraces.raceCarryCapacitySession";
    private static final String NEXT_CAPACITY_RETRY_TAG = "simpleraces.raceCarryCapacityRetry";
    private static final long CAPACITY_SESSION = ThreadLocalRandom.current().nextLong();
    private static final CapacityAdapter UNAVAILABLE = (player, capacity) -> false;
    private static volatile CapacityAdapter capacityAdapter;

    private RaceCarryCapacityHandler() {
    }

    public static void apply(Player player, SimpleracesModVariables.PlayerVariables vars) {
        int capacity = getCarryCapacity(vars);
        CapacityAdapter adapter = getCapacityAdapter(player);
        if (adapter == UNAVAILABLE) {
            // Do not persist a successful initialization when WeightMod is absent.
            // A later server restart with the mod installed must perform the write.
            vars.raceCapacityInitialized = false;
            player.getPersistentData().remove(LAST_CAPACITY_TAG);
            player.getPersistentData().remove(CAPACITY_SESSION_TAG);
            player.getPersistentData().remove(NEXT_CAPACITY_RETRY_TAG);
            return;
        }

        if (vars.raceCapacityInitialized
                && player.getPersistentData().getInt(LAST_CAPACITY_TAG) == capacity
                && player.getPersistentData().getLong(CAPACITY_SESSION_TAG) == CAPACITY_SESSION) {
            return;
        }

        long gameTime = player.level().getGameTime();
        if (gameTime < player.getPersistentData().getLong(NEXT_CAPACITY_RETRY_TAG)) {
            return;
        }

        boolean applied = adapter.setCapacity(player, capacity);
        if (applied) {
            player.getPersistentData().putInt(LAST_CAPACITY_TAG, capacity);
            player.getPersistentData().putLong(CAPACITY_SESSION_TAG, CAPACITY_SESSION);
            player.getPersistentData().remove(NEXT_CAPACITY_RETRY_TAG);
            vars.raceCapacityInitialized = true;
        } else {
            // A capability can be temporarily unavailable while the player is
            // being attached. Retry at a low rate instead of reflecting every tick.
            player.getPersistentData().putLong(NEXT_CAPACITY_RETRY_TAG, gameTime + 20L);
        }
    }

    private static int getCarryCapacity(SimpleracesModVariables.PlayerVariables vars) {
        int capacity = 10;

        if (vars.elf) {
            capacity = SimpleRPGRacesConfiguration.ELF_CARRY_CAPACITY.get();
        } else if (vars.orc) {
            capacity = SimpleRPGRacesConfiguration.ORC_CARRY_CAPACITY.get();
        } else if (vars.dwarf) {
            capacity = SimpleRPGRacesConfiguration.DWARF_CARRY_CAPACITY.get();
        } else if (vars.merfolk) {
            capacity = SimpleRPGRacesConfiguration.MERFOLK_CARRY_CAPACITY.get();
        } else if (vars.dragon) {
            capacity = SimpleRPGRacesConfiguration.DRAKONID_CARRY_CAPACITY.get();
        } else if (vars.fairy) {
            capacity = SimpleRPGRacesConfiguration.FAIRY_CARRY_CAPACITY.get();
        } else if (vars.werewolf) {
            capacity = SimpleRPGRacesConfiguration.WEREWOLF_CARRY_CAPACITY.get();
        } else if (vars.serpentin) {
            capacity = SimpleRPGRacesConfiguration.SERPENTIN_CARRY_CAPACITY.get();
        } else if (vars.aracha) {
            capacity = SimpleRPGRacesConfiguration.ARACHA_CARRY_CAPACITY.get();
        } else if (vars.halfdead) {
            capacity = SimpleRPGRacesConfiguration.HALFDEAD_CARRY_CAPACITY.get();
        } else if (vars.selenite) {
            capacity = SimpleRPGRacesConfiguration.SELENITE_CARRY_CAPACITY.get();
        } else if (vars.cyclops) {
            capacity = SimpleRPGRacesConfiguration.CYCLOPS_CARRY_CAPACITY.get();
        }

        return capacity;
    }

    private static CapacityAdapter getCapacityAdapter(Player player) {
        CapacityAdapter cached = capacityAdapter;
        if (cached != null) {
            return cached;
        }

        synchronized (RaceCarryCapacityHandler.class) {
            if (capacityAdapter == null) {
                capacityAdapter = discoverAdapter(player);
            }
            return capacityAdapter;
        }
    }

    private static CapacityAdapter discoverAdapter(Player player) {
        CapacityAdapter neoForge = discoverAdapter(
                player,
                "net.neoforged.neoforge.capabilities.EntityCapability",
                "com.jabroni.weightmod.capability.WeightCapabilities"
        );
        if (neoForge != null) {
            return neoForge;
        }

        CapacityAdapter forge = discoverAdapter(
                player,
                "net.minecraftforge.common.capabilities.Capability",
                "com.jabroni.weightmod.capability.WeightCapabilities"
        );
        return forge == null ? UNAVAILABLE : forge;
    }

    private static CapacityAdapter discoverAdapter(Player player, String capabilityClassName, String holderClassName) {
        try {
            Class<?> capabilityClass = Class.forName(capabilityClassName);
            Class<?> weightCapsClass = Class.forName(holderClassName);
            Object capability = weightCapsClass.getField("CAPABILITY").get(null);
            if (!capabilityClass.isInstance(capability)) {
                return null;
            }

            Method getCapability;
            try {
                getCapability = player.getClass().getMethod("getCapability", capabilityClass);
            } catch (NoSuchMethodException ignored) {
                Class<?> directionClass = net.minecraft.core.Direction.class;
                getCapability = player.getClass().getMethod("getCapability", capabilityClass, directionClass);
            }
            return new ReflectiveCapacityAdapter(getCapability, capability);
        } catch (ClassNotFoundException | NoSuchFieldException | NoSuchMethodException
                 | IllegalAccessException | SecurityException | LinkageError ignored) {
            return null;
        }
    }

    @FunctionalInterface
    private interface CapacityAdapter {
        boolean setCapacity(Player player, int capacity);
    }

    private static final class ReflectiveCapacityAdapter implements CapacityAdapter {
        private final Method getCapability;
        private final Object capability;
        private Method resolve;
        private Method orElse;
        private Method setCapacity;

        private ReflectiveCapacityAdapter(Method getCapability, Object capability) {
            this.getCapability = getCapability;
            this.capability = capability;
        }

        @Override
        public boolean setCapacity(Player player, int capacity) {
            try {
                Object capabilityResult = getCapability.getParameterCount() == 1
                        ? getCapability.invoke(player, capability)
                        : getCapability.invoke(player, capability, null);
                Object store = resolveStore(capabilityResult);
                if (store == null) {
                    return false;
                }

                if (setCapacity == null || !setCapacity.getDeclaringClass().isInstance(store)) {
                    setCapacity = store.getClass().getMethod("setCapacity", int.class);
                }
                setCapacity.invoke(store, capacity);
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                return false;
            }
        }

        private Object resolveStore(Object capabilityResult)
                throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
            if (capabilityResult == null) {
                return null;
            }

            try {
                capabilityResult.getClass().getMethod("setCapacity", int.class);
                return capabilityResult;
            } catch (NoSuchMethodException ignored) {
                // Forge exposes the store through LazyOptional.
            }

            if (resolve == null || !resolve.getDeclaringClass().isInstance(capabilityResult)) {
                try {
                    resolve = capabilityResult.getClass().getMethod("resolve");
                } catch (NoSuchMethodException ignored) {
                    resolve = null;
                }
            }
            if (resolve != null) {
                Object resolved = resolve.invoke(capabilityResult);
                if (resolved instanceof Optional<?> optional) {
                    return optional.orElse(null);
                }
                if (resolved != null) {
                    return resolved;
                }
            }

            if (orElse == null || !orElse.getDeclaringClass().isInstance(capabilityResult)) {
                orElse = capabilityResult.getClass().getMethod("orElse", Object.class);
            }
            return orElse.invoke(capabilityResult, new Object[]{null});
        }
    }

}




