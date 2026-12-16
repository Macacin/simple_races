package net.simpleraces.configuration;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;


public class SimpleRPGRacesConfiguration {
	public static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();
	public static final ModConfigSpec SPEC;
	public static final ModConfigSpec.ConfigValue<Boolean> FORCE_PICK;
	public static final ModConfigSpec.ConfigValue<Boolean> JOIN_MESSAGE;
	public static final ModConfigSpec.ConfigValue<Boolean> DESELECT;
	public static final ModConfigSpec.ConfigValue<String> JOIN_MESSAGE_TEXT;
	public static final ModConfigSpec.ConfigValue<List<? extends String>> ENABLED_RACES;
	public static final ModConfigSpec.IntValue RACE_LIST_VERSION;
	public static final ModConfigSpec.ConfigValue<Double> ELF_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Boolean> ELF_BOW_SIGHT;
	public static final ModConfigSpec.ConfigValue<Double> ELF_BOW_BONUS_DAMAGE;
	public static final ModConfigSpec.ConfigValue<Boolean> ELF_MEAT_RESTRICT;
	public static final ModConfigSpec.ConfigValue<Double> ELF_FOREST_SPEED_BUFF;
	public static final ModConfigSpec.ConfigValue<Integer> ELF_MAX_FOREST_SPIRITS;
	public static final ModConfigSpec.ConfigValue<Double> ELF_DODGE_CHANCE_PER_SPIRIT;
	public static final ModConfigSpec.ConfigValue<Integer> ELF_SPIRIT_COOLDOWN_SECONDS;
	public static final ModConfigSpec.ConfigValue<Double> ELF_FOREST_COOLDOWN_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Boolean> DWARF_HASTE;
	public static final ModConfigSpec.ConfigValue<Double> DWARF_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> DWARF_RES_LEVEL;
	public static final ModConfigSpec.ConfigValue<Boolean> DWARF_SUBZERO_EFFECTS;
	public static final ModConfigSpec.ConfigValue<Boolean> DWARF_BOW_RESTRICT;
	public static final ModConfigSpec.ConfigValue<Double> MERFOLK_SWIM_SPEED;
	public static final ModConfigSpec.ConfigValue<Boolean> MERFOLK_CONDUIT_EFFECT;
	public static final ModConfigSpec.ConfigValue<Double> MERFOLK_DAMAGE_PENALTY_SURFACE;
	public static final ModConfigSpec.ConfigValue<Double> MERFOLK_ATTACK_DAMAGE_WATER;
	public static final ModConfigSpec.ConfigValue<Double> MERFOLK_SURFACE_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> MERFOLK_SURFACE_SPEED_PENALTY;
	public static final ModConfigSpec.ConfigValue<Boolean> DRAK_FIRE;
	public static final ModConfigSpec.ConfigValue<Boolean> DRAK_FIRE_RES;
	public static final ModConfigSpec.ConfigValue<Boolean> DRAKONID_ARMOR_MELT;
	public static final ModConfigSpec.ConfigValue<Boolean> DRAKONID_WATER_HURT;
	public static final ModConfigSpec.ConfigValue<Integer> DRAKONID_HEAT_PER_ATTACK;
	public static final ModConfigSpec.ConfigValue<Integer> DRAKONID_MAX_HEAT;
	public static final ModConfigSpec.ConfigValue<Integer> DRAKONID_OVERHEAT_TIME;
	public static final ModConfigSpec.ConfigValue<Double> DRAKONID_FALL_MULTIPLY;
	public static final ModConfigSpec.ConfigValue<Integer> DRAKONID_OVERHEAT_FIRE_TIME;
	public static final ModConfigSpec.ConfigValue<Double> FAIRY_FALL_MULTIPLY;
	public static final ModConfigSpec.ConfigValue<Double> FAIRY_FLY_SPEED_MULTIPLY;
	public static final ModConfigSpec.ConfigValue<Double> FAIRY_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Boolean> ELF_EARS;
	public static final ModConfigSpec.ConfigValue<Boolean> ORC_TUSKS;
	public static final ModConfigSpec.ConfigValue<Boolean> MERFOLK_FORM;
	public static final ModConfigSpec.ConfigValue<Boolean> DWARF_RESIZE;
	public static final ModConfigSpec.ConfigValue<Boolean> ELF_RESIZE;
	public static final ModConfigSpec.ConfigValue<Boolean> ORC_RESIZE;
	public static final ModConfigSpec.ConfigValue<Boolean> MECHARI_RESIZE;
	public static final ModConfigSpec.ConfigValue<Boolean> SELENITE_RESIZE;
	public static final ModConfigSpec.ConfigValue<Boolean> CYCLOPS_RESIZE;
	public static final ModConfigSpec.ConfigValue<Double> SELENITE_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> SELENITE_MANA_BONUS;
	public static final ModConfigSpec.ConfigValue<Integer> SELENITE_STAR_INTERVAL_SECONDS;
	public static final ModConfigSpec.ConfigValue<Integer> SELENITE_MAX_STARS;
	public static final ModConfigSpec.ConfigValue<Double> SELENITE_STAR_RADIUS;
	public static final ModConfigSpec.ConfigValue<Integer> SELENITE_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_FOCUS_SECONDS;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_FOCUS_DAMAGE_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_FOCUS_VELOCITY_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_FLANK_DAMAGE_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_MAGIC_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_SWIM_SPEED_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> CYCLOPS_BLINDNESS_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Integer> CYCLOPS_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Double> ARACHA_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> WEREWOLF_BEAST_DAMAGE_BONUS;
	public static final ModConfigSpec.ConfigValue<Double> WEREWOLF_HUMAN_DAMAGE_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> WEREWOLF_BEAST_SPEED_BONUS;
	public static final ModConfigSpec.ConfigValue<Double> WEREWOLF_HUMAN_SPEED_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> WEREWOLF_BEAST_HEALTH_BONUS;
	public static final ModConfigSpec.ConfigValue<Double> WEREWOLF_HUMAN_HEALTH_PENALTY;
	public static final ModConfigSpec.ConfigValue<Integer> WEREWOLF_BEAST_DURATION;
	public static final ModConfigSpec.ConfigValue<Integer> WEREWOLF_BLEEDING_DURATION;
	public static final ModConfigSpec.ConfigValue<Double> SERPENTIN_MAX_HEALTH;
	public static final ModConfigSpec.ConfigValue<Double> ORC_DAMAGE_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> ORC_MAGIC_DAMAGE_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> ORC_INCOMING_MAGIC_DAMAGE_PENALTY;
	public static final ModConfigSpec.ConfigValue<Double> ORC_EXHAUSTION_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Double> ORC_RAGE;
	public static final ModConfigSpec.ConfigValue<Integer> ORC_FERVOR_DEBUFF_DURATION;
	public static final ModConfigSpec.ConfigValue<Integer> ORC_FERVOR_SLOWDOWN_LEVEL;
	public static final ModConfigSpec.ConfigValue<Double> ORC_FERVOR_INCOMING_DAMAGE_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Double> MERFOLK_WATER_HEALTH_BOOST;
	public static final ModConfigSpec.ConfigValue<Integer> MERFOLK_DIG_SPEED_WATER;
	public static final ModConfigSpec.ConfigValue<Double> SERPENTIN_DAMAGE_BONUS_WITH_DEBUFF;
	public static final ModConfigSpec.ConfigValue<Double> SERPENTIN_DAMAGE_PENALTY_WITHOUT_DEBUFF;
	public static final ModConfigSpec.ConfigValue<Double> SERPENTIN_POTION_DURATION_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Integer> SERPENTIN_STRENGTH_AMPLIFIER_BONUS;
	public static final ModConfigSpec.ConfigValue<Integer> SERPENTIN_SPEED_AMPLIFIER_BONUS;
	public static final ModConfigSpec.ConfigValue<Integer> SERPENTIN_JUMP_AMPLIFIER_BONUS;

	public static final ModConfigSpec.ConfigValue<Integer> ARACHA_WATER_SLOWDOWN_DURATION;
	public static final ModConfigSpec.ConfigValue<Integer> ARACHA_WATER_SLOWDOWN_AMPLIFIER;
	public static final ModConfigSpec.ConfigValue<Integer> ARACHA_BITE_COUNT_THRESHOLD;
	public static final ModConfigSpec.ConfigValue<Integer> ARACHA_POISON_DURATION;
	public static final ModConfigSpec.ConfigValue<Integer> ARACHA_POISON_AMPLIFIER;
	public static final ModConfigSpec.ConfigValue<Double> ARACHA_ATTACK_SPEED_BONUS;
	public static final ModConfigSpec.ConfigValue<Double> ARACHA_FIRE_DAMAGE_MULTIPLIER;
	public static final ModConfigSpec.DoubleValue ARACHA_WEIGHT_MULTIPLIER;

	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_HEAL_MULTIPLIER;
	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_AURA_DAMAGE;
	private static final ModConfigSpec.ConfigValue<Double> HALFDEAD_AURA_DAMAGE_LEGACY;
	public static final ModConfigSpec.ConfigValue<Integer> HALFDEAD_DEATH_MARK_DURATION;
	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_DAMAGE_BONUS_VS_UNDEAD;
	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_DAMAGE_REDUCTION_FROM_MARK;
	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_DAMAGE_INCREASE_TO_MARKED;

	public static final ModConfigSpec.ConfigValue<Double> HALFDEAD_DEATH_MARK_RADIUS;

	public static final ModConfigSpec.ConfigValue<Integer> FAIRY_MAX_FLYING_TIME;

	public static final ModConfigSpec.ConfigValue<Integer> ELF_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> ORC_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> DWARF_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> MERFOLK_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> DRAKONID_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> FAIRY_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> WEREWOLF_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> SERPENTIN_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> ARACHA_CARRY_CAPACITY;
	public static final ModConfigSpec.ConfigValue<Integer> HALFDEAD_CARRY_CAPACITY;


	public static double getHalfdeadAuraDamage() {
		double configured = HALFDEAD_AURA_DAMAGE.get();
		double legacy = HALFDEAD_AURA_DAMAGE_LEGACY.get();
		// Existing configs only contain the old, incorrectly named key. Prefer a
		// non-default value from the new key, otherwise preserve the old setting.
		return Double.compare(configured, 2.0D) != 0 ? configured : legacy;
	}

	static {
		BUILDER.push("Class Select");
		FORCE_PICK = BUILDER.comment("Force player to pick a class after joining").define("force_pick", true);
		JOIN_MESSAGE = BUILDER.comment("Message players who haven't selected a class").define("join_message", true);
		DESELECT = BUILDER.comment("Ability to deselect classes (survival) via /classreset").define("deselect", false);
		JOIN_MESSAGE_TEXT = BUILDER.comment("Enter Join Message Text").define("join_message_text", "Click the Assigned Key [M] To Open the RPG Race Selection Menu");
		ENABLED_RACES = BUILDER.comment("Race ids that may be selected. Remove an id to disable that race.")
				.defineList("enabled_races", List.of("dwarf", "elf", "orc", "merfolk", "dragon", "fairy",
						"halfdead", "serpentin", "werewolf", "aracha", "gargoyle", "human", "warlock", "mechari",
						"selenite", "cyclops"),
						value -> value instanceof String race && switch (race) {
							case "dwarf", "elf", "orc", "merfolk", "dragon", "fairy", "halfdead", "serpentin",
									"werewolf", "aracha", "gargoyle", "human", "warlock", "mechari",
									"selenite", "cyclops" -> true;
							default -> false;
						});
		RACE_LIST_VERSION = BUILDER.comment("Internal migration version for the default race list. Do not edit.")
				.defineInRange("race_list_version", 0, 0, Integer.MAX_VALUE);
		BUILDER.pop();
		BUILDER.push("Elf Class Attributes");
		ELF_MAX_HEALTH = BUILDER.comment("Set elf max health").define("elf_max_health", 16.0);
		ELF_BOW_SIGHT = BUILDER.comment("Add glowing effect when drawing bow").define("elf_bow_sight", true);
		ELF_BOW_BONUS_DAMAGE = BUILDER.comment("Additive bow damage bonus for elves (0.35 = 35% more damage)").defineInRange("elf_bow_multiplyer", 0.35, -1.0, 2.0);
		ELF_MEAT_RESTRICT = BUILDER.comment("Whether or not elves can eat meat without being poisoned").define("elf_meat_restrict", true);
		ELF_FOREST_SPEED_BUFF = BUILDER.comment("Addition to elves speed in forests in percentage").define("elf_speed_buff", 0.2);
		ELF_MAX_FOREST_SPIRITS = BUILDER.comment("Maximum number of forest spirits for elves (the HUD supports up to 3)").defineInRange("elf_max_forest_spirits", 3, 1, 3);
		ELF_DODGE_CHANCE_PER_SPIRIT = BUILDER.comment("Dodge chance per spirit (e.g., 0.15 for 15%)").defineInRange("elf_dodge_chance_per_spirit", 0.15, 0.0, 1.0);
		ELF_SPIRIT_COOLDOWN_SECONDS = BUILDER.comment("Cooldown time for each spirit in seconds").defineInRange("elf_spirit_cooldown_seconds", 30, 1, 300);
		ELF_FOREST_COOLDOWN_MULTIPLIER = BUILDER.comment("Cooldown speed multiplier in forest biomes (e.g., 2.0 for twice as fast)").defineInRange("elf_forest_cooldown_multiplier", 2.0, 1.0, 5.0);
		ELF_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Elf race").defineInRange("elf_carry_capacity", 18, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Orc Class Attributes");
		ORC_RAGE = BUILDER.comment("Increased strength on low health").defineInRange("orc_damage_rage", 0.3, 0.0, 1.0);
		ORC_DAMAGE_PENALTY = BUILDER.comment("Penalty to orc attack damage (negative value for decrease, e.g. -0.4 for 60% damage)").defineInRange("orc_damage_penalty", -0.5, -1.0, 0.0);
		ORC_MAGIC_DAMAGE_PENALTY = BUILDER.comment("Penalty to orc magic damage").defineInRange("orc_magic_damage_penalty", -0.75, -1.0, 0.0);
		ORC_INCOMING_MAGIC_DAMAGE_PENALTY = BUILDER.comment("Additional incoming magic damage taken by Orcs (0.3 = 30% more damage)").defineInRange("orc_incoming_magic_damage_penalty", 0.3, 0.0, 1.0);
		ORC_EXHAUSTION_MULTIPLIER = BUILDER.comment("Multiplier for Orc exhaustion gain (1.0 = vanilla, 1.05 = 5% faster hunger)").defineInRange("orc_exhaustion_multiplier", 1.05, 1.0, 3.0);
		ORC_FERVOR_DEBUFF_DURATION = BUILDER.comment("Duration in ticks of debuff after fervor fades (default 100 for 5 seconds)")
				.defineInRange("orc_fervor_debuff_duration", 100, 0, 600);
		ORC_FERVOR_SLOWDOWN_LEVEL = BUILDER.comment("Level of slowdown effect after fervor fades (e.g., 2 for strong slowdown)")
				.defineInRange("orc_fervor_slowdown_level", 4, 0, 5);
		ORC_FERVOR_INCOMING_DAMAGE_MULTIPLIER = BUILDER.comment("Incoming damage multiplier during debuff after fervor fades (e.g., 1.2 for 20% more damage)")
				.defineInRange("orc_fervor_incoming_damage_multiplier", 1.3, 1.0, 2.0);
		ORC_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Orc race").defineInRange("orc_carry_capacity", 22, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Dwarf Class Attributes");
		DWARF_HASTE = BUILDER.comment("Increased mining speed underground").define("dwarf_haste", true);
		DWARF_MAX_HEALTH = BUILDER.define("dwarf_max_health", 10.0);
		DWARF_RES_LEVEL = BUILDER.comment("Displayed Resistance level (0 = disabled, 1 = Resistance I / 20%)").defineInRange("dwarf_res_level", 1.0, 0.0, 5.0);
		DWARF_SUBZERO_EFFECTS = BUILDER.comment("Dwarf gains nightvision + haste 2 at subzero levels (underground only)").define("dwarf_subzero_effects", true);
		DWARF_BOW_RESTRICT = BUILDER.comment("Dwarf cant use bows").define("dwarf_bow_restrict", true);
		DWARF_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Dwarf race").defineInRange("dwarf_carry_capacity", 15, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Merfolk Class Attributes");
		MERFOLK_SWIM_SPEED = BUILDER.comment("Swim speed").define("merfolk_swim_speed", 2.5);
		MERFOLK_CONDUIT_EFFECT = BUILDER.comment("Whether or not the conduit effect is applied").define("merfolk_conduit_effect", true);
		MERFOLK_DAMAGE_PENALTY_SURFACE = BUILDER.comment("Penalty to merfolk damage on surface (negative value for decrease, e.g. -0.4 for 60% damage)").defineInRange("merfolk_surface_penalty", -0.33, -1.0, 0.0);
		MERFOLK_ATTACK_DAMAGE_WATER = BUILDER.comment("Increased merfolk damage in water").defineInRange("merfolk_water_damage", 0.2, 0.0, 1.0);
		MERFOLK_SURFACE_HEALTH = BUILDER.comment("Merfolk max health on surface").define("merfolk_max_health_surface", 10.0);
		MERFOLK_SURFACE_SPEED_PENALTY = BUILDER.comment("Penalty for merfolk's movement speed on surface").define("merfolk_surface_speed", -0.33);
		MERFOLK_WATER_HEALTH_BOOST = BUILDER.comment("Health boost multiplier for merfolk in water (e.g. 1.0 for +100% health)").define("merfolk_water_health_boost", 1.0);
		MERFOLK_DIG_SPEED_WATER = BUILDER.comment("Dig speed level for merfolk in water (Haste level, 0 = no, 1 = Haste I)").defineInRange("merfolk_dig_speed_water", 1, 0, 5);
		MERFOLK_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Merfolk race").defineInRange("merfolk_carry_capacity", 20, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Drakonid Class Attributes");
		DRAK_FIRE = BUILDER.comment("Apply fire aspect to attacks").define("drak_fire", true);
		DRAK_FIRE_RES = BUILDER.comment("Whether or not to resist damage from fire sources").define("drak_fire_res", true);
		DRAKONID_ARMOR_MELT = BUILDER.comment("Drakonid (gold/leather armor) melts").define("drakonid_armor_mel", true);
		DRAKONID_WATER_HURT = BUILDER.comment("Drakonid hurt by water").define("drakonid_water_hurt", true);
		DRAKONID_HEAT_PER_ATTACK = BUILDER.comment("Heat generated per attack").defineInRange("drakonid_heat_per_attack", 4, 0, 10000);
		DRAKONID_MAX_HEAT = BUILDER.comment("Maximum heat level before overheating").defineInRange("drakonid_max_heat", 100, 1, 100000);
		DRAKONID_OVERHEAT_TIME = BUILDER.comment("Time in seconds of overheating").defineInRange("drakonid_overheat_time", 20, 1, 3600);
		DRAKONID_FALL_MULTIPLY = BUILDER.comment("Drakonid fall damage multiplier").define("drakonid_fall_multiply", 0.80D);
		DRAKONID_OVERHEAT_FIRE_TIME = BUILDER.comment("Time in seconds during which new fire is extinguished after overheating").defineInRange("drakonid_overheat_fire_time", 5, 0, 3600);
		DRAKONID_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Drakonid race").defineInRange("drakonid_carry_capacity", 19, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Fairy Class Attributes");
		FAIRY_FALL_MULTIPLY = BUILDER.comment("Fairy fall damage multiplier").define("fairy_fall_multiply", 0.75D);
		FAIRY_FLY_SPEED_MULTIPLY = BUILDER.comment("Fairy fly speed multiplier").define("fairy_fly_speed_multiply", 1.0D);
		FAIRY_MAX_HEALTH = BUILDER.comment("Fairy max health").define("fairy_max_health", 8.0);
		FAIRY_MAX_FLYING_TIME = BUILDER.comment("Fairy flying time (seconds)").defineInRange("fairy_max_flying_time", 10, 1, 3600);
		FAIRY_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Fairy race").defineInRange("fairy_carry_capacity", 13, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Werewolf Class Attributes");
		WEREWOLF_BEAST_DAMAGE_BONUS = BUILDER.comment("Werewolf damage bonus in beast form (multiplicative)").defineInRange("werewolf_beast_damage_bonus", 0.2, 0.0, 1.0);
		WEREWOLF_HUMAN_DAMAGE_PENALTY = BUILDER.comment("Werewolf damage penalty in human form (multiplicative)").defineInRange("werewolf_human_damage_penalty", -0.3, -1.0, 0.0);
		WEREWOLF_BEAST_SPEED_BONUS = BUILDER.comment("Werewolf speed bonus in beast form (multiplicative)").defineInRange("werewolf_beast_speed_bonus", 0.2, 0.0, 1.0);
		WEREWOLF_HUMAN_SPEED_PENALTY = BUILDER.comment("Werewolf speed penalty in human form (multiplicative)").defineInRange("werewolf_human_speed_penalty", -0.3, -1.0, 0.0);
		WEREWOLF_BEAST_HEALTH_BONUS = BUILDER.comment("Werewolf health bonus in beast form (additive)").defineInRange("werewolf_beast_health_bonus", 4.0, 0.0, 20.0);
		WEREWOLF_HUMAN_HEALTH_PENALTY = BUILDER.comment("Werewolf health penalty in human form (additive)").defineInRange("werewolf_human_health_penalty", -4.0, -20.0, 0.0);
		WEREWOLF_BEAST_DURATION = BUILDER.comment("Duration of beast mod after randomly turning into it, defined in ticks").defineInRange("werewolf_beast_duration", 400, 100, 1200);
		WEREWOLF_BLEEDING_DURATION = BUILDER.comment("Bleeding duration of werewolf, defined in ticks").defineInRange("werewolf_bleeding_duration", 200, 100, 1200);
		WEREWOLF_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Werewolf race").defineInRange("werewolf_carry_capacity", 24, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Serpentine Class Attributes");
		SERPENTIN_MAX_HEALTH = BUILDER.comment("Serpentin max health").define("serpentin_max_health", 20.0);
		SERPENTIN_DAMAGE_BONUS_WITH_DEBUFF = BUILDER.comment("Damage multiplier for serpentin when target has debuff").defineInRange("serpentin_damage_bonus_with_debuff", 1.25, 1.0, 2.0);
		SERPENTIN_DAMAGE_PENALTY_WITHOUT_DEBUFF = BUILDER.comment("Damage multiplier for serpentin when target has no debuff").defineInRange("serpentin_damage_penalty_without_debuff", 0.65, 0.0, 1.0);
		SERPENTIN_POTION_DURATION_MULTIPLIER = BUILDER.comment("Potion duration multiplier for serpentin").defineInRange("serpentin_potion_duration_multiplier", 2.0, 1.0, 3.0);
		SERPENTIN_STRENGTH_AMPLIFIER_BONUS = BUILDER.comment("Amplifier bonus for Strength potion").defineInRange("serpentin_strength_amplifier_bonus", 1, 0, 5);
		SERPENTIN_SPEED_AMPLIFIER_BONUS = BUILDER.comment("Amplifier bonus for Speed potion").defineInRange("serpentin_speed_amplifier_bonus", 1, 0, 5);
		SERPENTIN_JUMP_AMPLIFIER_BONUS = BUILDER.comment("Amplifier bonus for Jump potion").defineInRange("serpentin_jump_amplifier_bonus", 2, 0, 5);
		SERPENTIN_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Serpentin race").defineInRange("serpentin_carry_capacity", 18, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Arachna Class Attributes");
		ARACHA_MAX_HEALTH = BUILDER.comment("Arachna max health").define("aracha_max_health", 16.0);
		ARACHA_WATER_SLOWDOWN_DURATION = BUILDER.comment("Duration of slowdown effect in water for aracha").defineInRange("aracha_water_slowdown_duration", 2, 1, 100);
		ARACHA_WATER_SLOWDOWN_AMPLIFIER = BUILDER.comment("Amplifier of slowdown in water").defineInRange("aracha_water_slowdown_amplifier", 2, 0, 10);
		ARACHA_BITE_COUNT_THRESHOLD = BUILDER.comment("Number of bites to trigger fangs and poison").defineInRange("aracha_bite_count_threshold", 3, 1, 10);
		ARACHA_POISON_DURATION = BUILDER.comment("Duration of poison effect after bites").defineInRange("aracha_poison_duration", 40, 20, 200);
		ARACHA_POISON_AMPLIFIER = BUILDER.comment("Amplifier of poison effect").defineInRange("aracha_poison_amplifier", 0, 0, 5);
		ARACHA_FIRE_DAMAGE_MULTIPLIER = BUILDER.comment("Fire damage multiplier for aracha").defineInRange("aracha_fire_damage_multiplier", 1.5, 1.0, 3.0);
		ARACHA_ATTACK_SPEED_BONUS = BUILDER.comment("Attack speed bonus for aracha").defineInRange("aracha_attack_speed_bonus", 0.25, 0.0, 1.0);
		ARACHA_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Aracha race").defineInRange("aracha_carry_capacity", 17, 0, 1000);
		ARACHA_WEIGHT_MULTIPLIER = BUILDER.comment("Weight multiplier for Aracha race (increases calculated armor weight by this factor, e.g. 1.2 for +20%)")
				.defineInRange("aracha_weight_multiplier", 1.2, 1.0, 2.0);
		BUILDER.pop();
		BUILDER.push("Halfdead Class Attributes");
		HALFDEAD_MAX_HEALTH = BUILDER.comment("Halfdead max health").define("halfdead_max_health", 26.0);
		HALFDEAD_HEAL_MULTIPLIER = BUILDER.comment("Heal multiplier for halfdead").defineInRange("halfdead_heal_multiplier", 0.2, 0.0, 1.0);
		HALFDEAD_AURA_DAMAGE_LEGACY = BUILDER.comment("Deprecated: old name for Halfdead aura damage; retained for existing configs")
				.defineInRange("halfdead_heal_on_kill", 2.0D, 0.0D, 40.0D);
		HALFDEAD_AURA_DAMAGE = BUILDER.comment("Damage dealt by the Halfdead's passive aura")
				.defineInRange("halfdead_aura_damage", 2.0D, 0.0D, 40.0D);
		HALFDEAD_DEATH_MARK_DURATION = BUILDER.comment("Duration of death mark effect in ticks").defineInRange("halfdead_death_mark_duration", 600, 100, 600);
		HALFDEAD_DAMAGE_BONUS_VS_UNDEAD = BUILDER.comment("Damage bonus vs undead for halfdead").defineInRange("halfdead_damage_bonus_vs_undead", 1.3, 1.0, 2.0);
		HALFDEAD_DAMAGE_REDUCTION_FROM_MARK = BUILDER.comment("Damage reduction when attacker has death mark").defineInRange("halfdead_damage_reduction_from_mark", 0.67, 0.0, 1.0);
		HALFDEAD_DAMAGE_INCREASE_TO_MARKED = BUILDER.comment("Damage increase to marked targets").defineInRange("halfdead_damage_increase_to_marked", 1.33, 1.0, 2.0);
		HALFDEAD_DEATH_MARK_RADIUS = BUILDER.comment("Radius to search for nearby entities to apply death mark").defineInRange("halfdead_death_mark_radius", 10.0, 1.0, 50.0);
		HALFDEAD_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Halfdead race").defineInRange("halfdead_carry_capacity", 23, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Selenite Class Attributes");
		SELENITE_MAX_HEALTH = BUILDER.comment("Selenite max health (14.0 = 7 hearts)").defineInRange("selenite_max_health", 14.0, 2.0, 40.0);
		SELENITE_MANA_BONUS = BUILDER.comment("Flat bonus to Iron's Spellbooks max mana for Selenite").defineInRange("selenite_mana_bonus", 50.0, 0.0, 1000.0);
		SELENITE_STAR_INTERVAL_SECONDS = BUILDER.comment("Seconds between Selenite star beacon drops").defineInRange("selenite_star_interval_seconds", 15, 3, 120);
		SELENITE_MAX_STARS = BUILDER.comment("Maximum active Selenite star beacons").defineInRange("selenite_max_stars", 3, 1, 8);
		SELENITE_STAR_RADIUS = BUILDER.comment("Empowerment radius around a Selenite star beacon in blocks").defineInRange("selenite_star_radius", 2.0, 1.0, 8.0);
		SELENITE_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Selenite race").defineInRange("selenite_carry_capacity", 15, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Cyclops Class Attributes");
		CYCLOPS_MAX_HEALTH = BUILDER.comment("Cyclops max health (22.0 = 11 hearts)").defineInRange("cyclops_max_health", 22.0, 2.0, 60.0);
		CYCLOPS_FOCUS_SECONDS = BUILDER.comment("Aim duration in seconds to lock One-Eyed Focus").defineInRange("cyclops_focus_seconds", 2.5, 0.5, 10.0);
		CYCLOPS_FOCUS_DAMAGE_MULTIPLIER = BUILDER.comment("Damage multiplier on a focused Cyclops shot").defineInRange("cyclops_focus_damage_multiplier", 1.45, 1.0, 4.0);
		CYCLOPS_FOCUS_VELOCITY_MULTIPLIER = BUILDER.comment("Projectile speed multiplier on a focused Cyclops shot").defineInRange("cyclops_focus_velocity_multiplier", 1.75, 1.0, 4.0);
		CYCLOPS_FLANK_DAMAGE_MULTIPLIER = BUILDER.comment("Incoming damage multiplier when Cyclops is hit from the side or behind").defineInRange("cyclops_flank_damage_multiplier", 1.30, 1.0, 3.0);
		CYCLOPS_MAGIC_PENALTY = BUILDER.comment("Additive spell power penalty for Cyclops (negative value)").defineInRange("cyclops_magic_penalty", -0.35, -1.0, 0.0);
		CYCLOPS_SWIM_SPEED_PENALTY = BUILDER.comment("Swim speed penalty for Cyclops (negative value)").defineInRange("cyclops_swim_speed_penalty", -0.20, -0.9, 0.0);
		CYCLOPS_BLINDNESS_MULTIPLIER = BUILDER.comment("Duration multiplier for Blindness and Darkness on Cyclops").defineInRange("cyclops_blindness_multiplier", 1.50, 1.0, 5.0);
		CYCLOPS_CARRY_CAPACITY = BUILDER.comment("Base carry capacity for Cyclops race").defineInRange("cyclops_carry_capacity", 22, 0, 1000);
		BUILDER.pop();
		BUILDER.push("Cosmetics");
		ELF_EARS = BUILDER.define("elf_ears", true);
		ORC_TUSKS = BUILDER.define("orc_tusks", true);
		MERFOLK_FORM = BUILDER.define("merfolk_form", true);
		DWARF_RESIZE = BUILDER.define("dwarf_resize", true);
		ELF_RESIZE = BUILDER.define("elf_resize", true);
		ORC_RESIZE = BUILDER.define("orc_resize", true);
		MECHARI_RESIZE = BUILDER.comment("Catfolk are slightly taller than Dwarves (85% player scale)")
				.define("mechari_resize", true);
		SELENITE_RESIZE = BUILDER.comment("Selenites are slightly smaller than Humans (90% player scale)")
				.define("selenite_resize", true);
		CYCLOPS_RESIZE = BUILDER.comment("Cyclops are taller and broader than Humans (110% height, 112% width)")
				.define("cyclops_resize", true);
		BUILDER.pop();
		SPEC = BUILDER.build();
	}
}
