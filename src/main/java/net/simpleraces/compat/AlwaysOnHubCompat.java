package net.simpleraces.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.simpleraces.SimpleracesMod;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Optional bridge to Always On Hub.
 *
 * <p>The bridge deliberately uses reflection so Simple Races can still be
 * loaded without the server-only hub JAR. Always On Hub 1.1.x exposes the
 * current backend role through {@code HubConfig}; the field fallback keeps the
 * integration tolerant of small API changes inside that version line.</p>
 */
public final class AlwaysOnHubCompat {
    public static final String MOD_ID = "alwaysonhub";
    private static final ResourceLocation HUB_DIMENSION =
            ResourceLocation.fromNamespaceAndPath(MOD_ID, "hub");
    private static final String CONFIG_CLASS = "net.jabroni.alwaysonhub.config.HubConfig";
    private static boolean detectionFailureLogged;

    private AlwaysOnHubCompat() {
    }

    public static BackendRole backendRole(ServerPlayer player) {
        if (!ModList.get().isLoaded(MOD_ID)) {
            return BackendRole.ABSENT;
        }
        if (player != null && HUB_DIMENSION.equals(player.level().dimension().location())) {
            return BackendRole.HUB;
        }

        try {
            Class<?> configClass = Class.forName(CONFIG_CLASS, false, AlwaysOnHubCompat.class.getClassLoader());
            if (invokeBoolean(configClass, "isHubRole")) {
                return BackendRole.HUB;
            }
            if (invokeBoolean(configClass, "isGameplayRole")) {
                return BackendRole.GAMEPLAY;
            }

            String configuredRole = readRoleName(configClass);
            if ("HUB".equals(configuredRole)) {
                return BackendRole.HUB;
            }
            if ("GAMEPLAY".equals(configuredRole)) {
                return BackendRole.GAMEPLAY;
            }
            return BackendRole.OTHER;
        } catch (ReflectiveOperationException | LinkageError exception) {
            if (!detectionFailureLogged) {
                detectionFailureLogged = true;
                SimpleracesMod.LOGGER.warn(
                        "Always On Hub is present, but its backend role could not be detected; "
                                + "race selection will use the normal login flow",
                        exception
                );
            }
            return BackendRole.OTHER;
        }
    }

    private static boolean invokeBoolean(Class<?> configClass, String methodName)
            throws ReflectiveOperationException {
        try {
            Method method = configClass.getMethod(methodName);
            return Boolean.TRUE.equals(method.invoke(null));
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    private static String readRoleName(Class<?> configClass) throws ReflectiveOperationException {
        Field roleField = configClass.getField("ROLE");
        Object configValue = roleField.get(null);
        Method get = configValue.getClass().getMethod("get");
        Object role = get.invoke(configValue);
        return role == null ? "" : role.toString().toUpperCase(Locale.ROOT);
    }

    public enum BackendRole {
        ABSENT,
        HUB,
        GAMEPLAY,
        OTHER
    }
}
