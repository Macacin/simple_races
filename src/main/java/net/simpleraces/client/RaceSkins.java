package net.simpleraces.client;

import net.minecraft.resources.ResourceLocation;
import net.simpleraces.SimpleracesMod;
import org.jetbrains.annotations.Nullable;

/** Canonical 64x64 player skin textures for every selectable race. */
public final class RaceSkins {
    private RaceSkins() {}

    @Nullable
    public static ResourceLocation textureFor(@Nullable String raceId) {
        if (raceId == null || raceId.isEmpty()) return null;
        String path = switch (raceId) {
            case "dwarf" -> "textures/entities/2024_10_07_dwarf-22808312.png";
            case "elf" -> "textures/entities/2024_10_18_legolas-22827741.png";
            case "orc" -> "textures/entities/2024_10_07_orc-22808309.png";
            case "merfolk" -> "textures/entities/2023_10_18_kuno-thalassian-22053605.png";
            case "dragon" -> "textures/entities/2024_09_02_fantasy-mc-dragonborn--red---fixed-for-3d-pixels--22745241.png";
            case "fairy" -> "textures/entities/fairy.png";
            case "halfdead" -> "textures/entities/halfdead.png";
            case "serpentin" -> "textures/entities/serpentin.png";
            case "werewolf" -> "textures/entities/werewolf.png";
            case "aracha", "arachna" -> "textures/entities/arachna.png";
            case "gargoyle" -> "textures/entities/gargoyle.png";
            case "human" -> "textures/entities/human.png";
            case "warlock" -> "textures/entities/warlock.png";
            case "mechari" -> "textures/entities/mechari.png";
            case "selenite" -> "textures/entities/selenite.png";
            case "cyclops" -> "textures/entities/cyclops.png";
            default -> null;
        };
        return path == null ? null : ResourceLocation.fromNamespaceAndPath(SimpleracesMod.MODID, path);
    }
}
