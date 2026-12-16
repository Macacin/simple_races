package net.simpleraces.client.gui;

import net.simpleraces.configuration.SimpleRPGRacesConfiguration;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Structured presentation catalog for all 16 races, including exact card stat
 * bar ratings (attack / health / defense out of 8), archetypes, and 48 unique
 * HD preview clips (3 per race: Features / Pros / Cons).
 */
public final class RaceCatalog {
    public enum AbilityKind {
        SIGNATURE(0xFFE8B465, 0xFF3A2D1E, "✦"),
        PASSIVE(0xFF6AD49B, 0xFF1A3128, "+"),
        WEAKNESS(0xFFE06B74, 0xFF341A21, "−");

        public final int accent;
        public final int badgeBg;
        public final String glyph;

        AbilityKind(int accent, int badgeBg, String glyph) {
            this.accent = accent;
            this.badgeBg = badgeBg;
            this.glyph = glyph;
        }
    }

    public record AbilityEntry(
            AbilityKind kind,
            String titleKey,
            String summaryKey,
            String legacyTooltipKey,
            RaceSkillPreviewRenderer.PreviewId previewId
    ) {}

    public record RaceEntry(
            String id,
            String uiName,
            int iconIndex,
            int accentColor,
            int difficulty,
            int atkStat,
            int hpStat,
            int defStat,
            String roleKey,
            String archetypeKey,
            String heartsText,
            String scaleText,
            List<AbilityEntry> abilities
    ) {
        public String nameKey() {
            return "race.simpleraces." + id;
        }

        public int carryCapacity() {
            return switch (id) {
                case "dwarf" -> SimpleRPGRacesConfiguration.DWARF_CARRY_CAPACITY.get();
                case "elf" -> SimpleRPGRacesConfiguration.ELF_CARRY_CAPACITY.get();
                case "orc" -> SimpleRPGRacesConfiguration.ORC_CARRY_CAPACITY.get();
                case "merfolk" -> SimpleRPGRacesConfiguration.MERFOLK_CARRY_CAPACITY.get();
                case "dragon" -> SimpleRPGRacesConfiguration.DRAKONID_CARRY_CAPACITY.get();
                case "fairy" -> SimpleRPGRacesConfiguration.FAIRY_CARRY_CAPACITY.get();
                case "halfdead" -> SimpleRPGRacesConfiguration.HALFDEAD_CARRY_CAPACITY.get();
                case "serpentin" -> SimpleRPGRacesConfiguration.SERPENTIN_CARRY_CAPACITY.get();
                case "werewolf" -> SimpleRPGRacesConfiguration.WEREWOLF_CARRY_CAPACITY.get();
                case "aracha" -> SimpleRPGRacesConfiguration.ARACHA_CARRY_CAPACITY.get();
                case "selenite" -> SimpleRPGRacesConfiguration.SELENITE_CARRY_CAPACITY.get();
                case "cyclops" -> SimpleRPGRacesConfiguration.CYCLOPS_CARRY_CAPACITY.get();
                default -> 18;
            };
        }
    }

    public static final List<String> RACE_ORDER = List.of(
            "dwarf", "elf", "merfolk", "orc",
            "dragon", "fairy", "serpentin", "werewolf",
            "halfdead", "warlock", "human", "mechari",
            "gargoyle", "aracha", "selenite", "cyclops"
    );

    private static final Map<String, RaceEntry> ENTRIES = new LinkedHashMap<>();

    static {
        reg("dwarf", "dwarf", 0, 0xFFD99A4E, 1, 4, 3, 7, "5", "80%", List.of(
                ab(AbilityKind.SIGNATURE, "dwarf", "smith", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.DWARF_SMITH),
                ab(AbilityKind.PASSIVE, "dwarf", "underground", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.DWARF_MINE),
                ab(AbilityKind.WEAKNESS, "dwarf", "nobow", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.DWARF_NOBOW)
        ));
        reg("elf", "elf", 1, 0xFF6DD47E, 1, 7, 7, 1, "8", "95%", List.of(
                ab(AbilityKind.SIGNATURE, "elf", "spirits", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.ELF_SPIRITS),
                ab(AbilityKind.PASSIVE, "elf", "bow", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.ELF_BOW),
                ab(AbilityKind.WEAKNESS, "elf", "meat", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.ELF_MEAT)
        ));
        reg("merfolk", "merfolk", 2, 0xFF4CC9E6, 3, 7, 5, 3, "5 / 10", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "merfolk", "depths", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.MERFOLK_SWIM),
                ab(AbilityKind.PASSIVE, "merfolk", "combat", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.MERFOLK_COMBAT),
                ab(AbilityKind.WEAKNESS, "merfolk", "dry", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.MERFOLK_LAND)
        ));
        reg("orc", "orc", 3, 0xFFE06458, 3, 7, 7, 5, "10", "120%", List.of(
                ab(AbilityKind.SIGNATURE, "orc", "fervor", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.ORC_FERVOR),
                ab(AbilityKind.PASSIVE, "orc", "warcry", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.ORC_WARCRY),
                ab(AbilityKind.WEAKNESS, "orc", "stupor", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.ORC_WEAKNESS)
        ));
        reg("dragon", "dragon", 4, 0xFFFF8542, 3, 7, 8, 1, "10", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "dragon", "overheat", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.DRAGON_HEAT),
                ab(AbilityKind.PASSIVE, "dragon", "flame", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.DRAGON_FLAME),
                ab(AbilityKind.WEAKNESS, "dragon", "water", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.DRAGON_WATER)
        ));
        reg("fairy", "fairy", 5, 0xFFE78EEB, 4, 5, 1, 1, "4", "50%", List.of(
                ab(AbilityKind.SIGNATURE, "fairy", "flight", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.FAIRY_FLIGHT),
                ab(AbilityKind.PASSIVE, "fairy", "nature", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.FAIRY_CROPS),
                ab(AbilityKind.WEAKNESS, "fairy", "fragile", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.FAIRY_FRAGILE)
        ));
        reg("serpentin", "serpentin", 6, 0xFF5BD18B, 4, 7, 5, 2, "10", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "serpentin", "alchemy", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.SERPENTIN_POTIONS),
                ab(AbilityKind.PASSIVE, "serpentin", "exploit", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.SERPENTIN_DEBUFF),
                ab(AbilityKind.WEAKNESS, "serpentin", "clean", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.SERPENTIN_CLEAN)
        ));
        reg("werewolf", "werewolf", 7, 0xFFC75B63, 2, 6, 5, 2, "8 / 12", "125%", List.of(
                ab(AbilityKind.SIGNATURE, "werewolf", "beast", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.WEREWOLF_NIGHT),
                ab(AbilityKind.PASSIVE, "werewolf", "bleed", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.WEREWOLF_BLEED),
                ab(AbilityKind.WEAKNESS, "werewolf", "day", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.WEREWOLF_DAY)
        ));
        reg("halfdead", "halfdead", 8, 0xFF9C7CB8, 1, 5, 7, 2, "13", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "halfdead", "devour", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.HALFDEAD_AURA),
                ab(AbilityKind.PASSIVE, "halfdead", "mark", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.HALFDEAD_MARK),
                ab(AbilityKind.WEAKNESS, "halfdead", "noregen", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.HALFDEAD_NOREGEN)
        ));
        reg("warlock", "warlock", 9, 0xFFB86BFF, 3, 8, 4, 2, "8", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "warlock", "harvest", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.WARLOCK_HARVEST),
                ab(AbilityKind.PASSIVE, "warlock", "souls", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.WARLOCK_SOULS),
                ab(AbilityKind.WEAKNESS, "warlock", "holy", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.WARLOCK_PENALTY)
        ));
        reg("human", "human", 10, 0xFFD9D6E6, 2, 4, 7, 2, "10", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "human", "mastery", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.HUMAN_MASTERY),
                ab(AbilityKind.PASSIVE, "human", "stamina", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.HUMAN_SPRINT),
                ab(AbilityKind.WEAKNESS, "human", "blank", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.HUMAN_BLANK)
        ));
        reg("mechari", "mechari", 11, 0xFFE5B35B, 3, 4, 4, 6, "8", "85%", List.of(
                ab(AbilityKind.SIGNATURE, "mechari", "familiars", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.MECHARI_FAMILIARS),
                ab(AbilityKind.PASSIVE, "mechari", "calibrator", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.MECHARI_CALIBRATOR),
                ab(AbilityKind.WEAKNESS, "mechari", "fragile", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.MECHARI_FRAGILE)
        ));
        reg("gargoyle", "gargoyle", 12, 0xFF9EA8BE, 4, 7, 7, 7, "8", "100%", List.of(
                ab(AbilityKind.SIGNATURE, "gargoyle", "stances", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.GARGOYLE_STANCES),
                ab(AbilityKind.PASSIVE, "gargoyle", "parry", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.GARGOYLE_PARRY),
                ab(AbilityKind.WEAKNESS, "gargoyle", "petrify", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.GARGOYLE_PETRIFY)
        ));
        reg("aracha", "arachna", 13, 0xFFB06BE0, 2, 6, 5, 2, "8", "75%", List.of(
                ab(AbilityKind.SIGNATURE, "arachna", "fangs", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.ARACHA_FANGS),
                ab(AbilityKind.PASSIVE, "arachna", "climb", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.ARACHA_CLIMB),
                ab(AbilityKind.WEAKNESS, "arachna", "fire", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.ARACHA_WEAKNESS)
        ));
        reg("selenite", "selenite", 14, 0xFF8BB8FF, 2, 5, 3, 2, "7", "90%", List.of(
                ab(AbilityKind.SIGNATURE, "selenite", "stars", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.SELENITE_STARS),
                ab(AbilityKind.PASSIVE, "selenite", "sickness", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.SELENITE_SICKNESS),
                ab(AbilityKind.WEAKNESS, "selenite", "shatter", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.SELENITE_SHATTER)
        ));
        reg("cyclops", "cyclops", 15, 0xFFF09D42, 2, 7, 6, 4, "11", "110%", List.of(
                ab(AbilityKind.SIGNATURE, "cyclops", "focus", "tooltip_dwarves_are_stout_skilled_craft", RaceSkillPreviewRenderer.PreviewId.CYCLOPS_FOCUS),
                ab(AbilityKind.PASSIVE, "cyclops", "heavy", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.CYCLOPS_HEAVY),
                ab(AbilityKind.WEAKNESS, "cyclops", "blindspot", "tooltip_passive_mine_faster_in_dark", RaceSkillPreviewRenderer.PreviewId.CYCLOPS_BLINDSPOT)
        ));
    }

    private RaceCatalog() {}

    private static void reg(String id, String uiName, int iconIndex, int accentColor,
                            int difficulty, int atkStat, int hpStat, int defStat,
                            String heartsText, String scaleText, List<AbilityEntry> abilities) {
        ENTRIES.put(id, new RaceEntry(id, uiName, iconIndex, accentColor, difficulty,
                atkStat, hpStat, defStat,
                "gui.simpleraces.role." + uiName, "gui.simpleraces.archetype." + uiName,
                heartsText, scaleText, abilities));
    }

    private static AbilityEntry ab(AbilityKind kind, String uiRace, String slot, String legacyKey,
                                   RaceSkillPreviewRenderer.PreviewId previewId) {
        return new AbilityEntry(
                kind,
                "gui.simpleraces.ability." + uiRace + "." + slot + ".title",
                "gui.simpleraces.ability." + uiRace + "." + slot + ".summary",
                "gui.simpleraces." + uiRace + "_select." + legacyKey,
                previewId
        );
    }

    public static RaceEntry get(String id) {
        RaceEntry entry = ENTRIES.get(id);
        return entry != null ? entry : ENTRIES.get("human");
    }
}
