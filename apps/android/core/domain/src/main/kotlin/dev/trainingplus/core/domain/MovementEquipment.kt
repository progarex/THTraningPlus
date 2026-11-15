package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout

@kotlinx.serialization.Serializable
enum class TrainingEquipment {
    DUMBBELL,
    BARBELL,
    KETTLEBELL,
    MACHINE,
    CABLE,
    BENCH,
    RACK,
    BOX,
    PULL_UP_BAR,
    RINGS,
    WALL,
    BAND,
    ROPE,
    JUMP_ROPE,
    MEDICINE_BALL,
    PLATE,
    GHD,
    BACK_EXTENSION_BENCH,
    SLED,
    SANDBAG,
    LANDMINE,
    TRAP_BAR,
    AB_WHEEL,
    PARALLETTES,
    PARALLEL_BARS,
    ANCHOR,
    DOWEL,
    YOKE,
    TIRE,
    BICYCLE,
    STATIONARY_BIKE,
    ROWER,
    SKI_ERG,
    TREADMILL,
    STAIRS,
    POOL,
    KICKBOARD,
    PULL_BUOY,
    ADDED_LOAD,
    TOWEL,
    EZ_BAR,
}

data class MovementEquipmentProfile(
    val required: Set<TrainingEquipment>,
    val complete: Boolean,
    val evidence: String,
)

data class WorkoutEquipmentProfile(val required: Set<TrainingEquipment>, val unresolved: Set<String>) {
    val complete: Boolean get() = unresolved.isEmpty()
}

/** Reviewed stable-ID requirements; unknown and primary-implement-only entries never mean equipment-free. */
object MovementEquipment {
    const val VERSION = 1
    const val REFERENCE = "https://www.acefitness.org/resources/everyone/exercise-library/"
    private val unknown = MovementEquipmentProfile(emptySet(), false, "No complete stable-ID equipment review.")
    val entries: Map<String, MovementEquipmentProfile> =
        buildMap {
            fun group(
                required: Set<TrainingEquipment>,
                ids: String,
            ) {
                ids.trim().split(Regex("\\s+")).forEach { id ->
                    check(put(id, MovementEquipmentProfile(required, true, REFERENCE)) == null) { "Duplicate equipment ID: $id" }
                }
            }

            fun group(
                equipment: TrainingEquipment,
                ids: String,
            ) = group(setOf(equipment), ids)
            group(
                emptySet(),
                """push_up air_squat pistol sit_up burpee burpee_broad_jump jumping_jack walking_lunge rest
                pike_push_up archer_push_up diamond_push_up tempo_push_up hand_release_push_up pseudo_planche_push_up scapular_push_up
                handstand_walk freestanding_handstand_hold planche_lean frog_stand hollow_hold hollow_rock arch_hold plank side_plank
                reverse_plank lying_leg_raise reverse_crunch v_up single_leg_glute_bridge glute_bridge reverse_nordic_curl shrimp_squat
                broad_jump skater_jump squat_jump mountain_climber strides easy_jog tempo_run hill_sprint hill_repeat track_repeat
                shuttle_run long_run fartlek_run recovery_jog progression_run a_skip b_skip high_knees butt_kicks carioca running_bound
                ankling_drill straight_leg_bound lateral_shuffle backpedal_drill fast_walk run run_backwards outdoor-walk outdoor-hike
                outdoor-trail-run cat_cow thoracic_open_book quadruped_thoracic_rotation ninety_ninety_hip_switch hip_flexor_stretch
                pigeon_stretch figure_four_stretch hamstring_stretch soleus_stretch adductor_rockback lunge_with_rotation inchworm wrist_rock
                prone_swimmer child_pose_lat_stretch neck_rotation arm_circle leg_swing_front_back leg_swing_lateral hip_circle
                dead_bug bird_dog bear_crawl crab_walk march_in_place""",
            )
            group(
                TrainingEquipment.DUMBBELL,
                """db_front_squat db_overhead_squat db_reverse_lunge db_forward_lunge db_lateral_lunge db_split_squat
                db_walking_lunge_distance db_romanian_deadlift single_leg_db_deadlift db_floor_press db_shoulder_press rotational_db_press
                db_push_press db_lateral_raise db_front_raise rear_delt_db_fly single_arm_db_row db_shrug db_biceps_curl hammer_curl
                overhead_db_triceps_extension db_triceps_kickback db_russian_twist db_snatch db_clean_and_press db_thruster db_devil_press
                renegade_row overhead_db_carry db_squat_clean db_split_clean db_burpee_deadlift""",
            )
            group(
                TrainingEquipment.BARBELL,
                """zercher_squat barbell_reverse_lunge front_rack_lunge romanian_deadlift sumo_deadlift barbell_glute_bridge
                barbell_floor_press barbell_row underhand_barbell_row barbell_shrug barbell_curl reverse_barbell_curl
                hang_squat_clean high_hang_power_clean hang_power_snatch hang_squat_snatch muscle_snatch muscle_clean clean_pull snatch_pull
                split_jerk clean_and_jerk power_clean_and_jerk snatch squat_snatch power_snatch deadlift squat_clean power_clean
                hang_power_clean push_press push_jerk sdhp thruster strict_press overhead_squat bar_facing_burpee""",
            )
            group(
                setOf(TrainingEquipment.BARBELL, TrainingEquipment.RACK),
                "pause_back_squat tempo_back_squat pause_front_squat good_morning rack_pull back_squat front_squat snatch_balance",
            )
            group(setOf(TrainingEquipment.BARBELL, TrainingEquipment.RACK, TrainingEquipment.BOX), "box_squat")
            group(
                setOf(TrainingEquipment.BARBELL, TrainingEquipment.RACK, TrainingEquipment.BENCH),
                "incline_barbell_press decline_bench_press close_grip_bench_press bench_press seated_barbell_press",
            )
            group(setOf(TrainingEquipment.BARBELL, TrainingEquipment.BENCH), "barbell_hip_thrust lying_barbell_triceps_extension")
            group(
                setOf(TrainingEquipment.DUMBBELL, TrainingEquipment.BENCH),
                """db_bench_press incline_db_press single_arm_db_bench_press db_fly incline_db_fly seated_db_shoulder_press
                chest_supported_db_row db_pullover incline_db_curl concentration_curl db_hip_thrust""",
            )
            group(setOf(TrainingEquipment.DUMBBELL, TrainingEquipment.BOX), "db_step_up rear_foot_elevated_split_squat")
            group(setOf(TrainingEquipment.BARBELL, TrainingEquipment.BOX), "barbell_step_up deficit_deadlift")
            group(TrainingEquipment.TRAP_BAR, "trap_bar_deadlift")
            group(setOf(TrainingEquipment.LANDMINE, TrainingEquipment.BARBELL), "landmine_squat landmine_press t_bar_row")
            group(
                TrainingEquipment.KETTLEBELL,
                """goblet_squat kb_front_squat kb_deadlift kb_single_arm_swing kb_swing_to_overhead single_arm_kb_press
                kb_snatch kb_clean_and_jerk kb_thruster turkish_get_up kb_swing front_rack_kb_carry waiter_kb_carry""",
            )
            group(
                TrainingEquipment.CABLE,
                """cable_pull_through cable_glute_kickback cable_chest_press cable_crossover low_cable_fly cable_lateral_raise cable_face_pull
                single_arm_cable_row lat_pulldown neutral_grip_pulldown single_arm_lat_pulldown straight_arm_pulldown cable_biceps_curl
                rope_triceps_pushdown bar_triceps_pushdown overhead_cable_triceps_extension cable_crunch pallof_press cable_woodchop""",
            )
            group(setOf(TrainingEquipment.CABLE, TrainingEquipment.BENCH), "cable_row")
            group(
                TrainingEquipment.MACHINE,
                """belt_squat hack_squat_machine leg_press single_leg_press machine_hip_abduction machine_hip_adduction leg_extension
                seated_leg_curl lying_leg_curl standing_leg_curl standing_calf_raise_machine seated_calf_raise leg_press_calf_raise
                machine_chest_press pec_deck machine_shoulder_press machine_lateral_raise reverse_pec_deck machine_row preacher_curl""",
            )
            group(TrainingEquipment.BAND, "band_pull_apart band_external_rotation")
            group(setOf(TrainingEquipment.BAND, TrainingEquipment.PULL_UP_BAR), "band_assisted_pull_up")
            group(
                TrainingEquipment.PULL_UP_BAR,
                """pull_up strict_pull_up c2b_pull_up l_pull_up burpee_pull_up kte t2b chin_up neutral_grip_pull_up wide_grip_pull_up
                archer_pull_up negative_pull_up scapular_pull_up inverted_row straight_bar_dip front_lever_tuck back_lever_tuck
                dead_hang active_hang hanging_knee_raise""",
            )
            group(setOf(TrainingEquipment.PULL_UP_BAR, TrainingEquipment.BOX), "jumping_pull_up")
            group(TrainingEquipment.RINGS, "ring_hspu ring_dip ring_push_up muscle_up ring_row skin_the_cat ring_support_hold")
            group(setOf(TrainingEquipment.RINGS, TrainingEquipment.BOX), "feet_elevated_ring_row")
            group(TrainingEquipment.PARALLEL_BARS, "parallel_bar_dip negative_dip")
            group(TrainingEquipment.PARALLETTES, "l_sit_hold tuck_l_sit_hold")
            group(
                TrainingEquipment.BOX,
                "box_jump burpee_box_jump box_step_up feet_elevated_pike_push_up incline_push_up decline_push_up couch_stretch",
            )
            group(
                TrainingEquipment.WALL,
                "hspu wall_walk wall_handstand_hold wall_sit calf_wall_stretch ankle_knee_to_wall wall_slide doorway_pec_stretch",
            )
            group(TrainingEquipment.ANCHOR, "nordic_curl assisted_pistol_squat")
            group(TrainingEquipment.AB_WHEEL, "ab_wheel_rollout")
            group(TrainingEquipment.GHD, "ghd_sit_up")
            group(TrainingEquipment.BACK_EXTENSION_BENCH, "back_extension")
            group(TrainingEquipment.ROPE, "rope_climb")
            group(TrainingEquipment.JUMP_ROPE, "double_under single_under alternating_foot_rope_skip")
            group(TrainingEquipment.MEDICINE_BALL, "med_ball_slam med_ball_rotational_throw med_ball_chest_pass")
            group(setOf(TrainingEquipment.MEDICINE_BALL, TrainingEquipment.WALL), "wall_ball")
            group(TrainingEquipment.PLATE, "plate_oh_lunge plate_run weighted_sit_up")
            group(
                TrainingEquipment.SLED,
                "sled_push sled_backward_drag sled_forward_drag sled_lateral_drag sled_low_handle_push sled_harness_sprint",
            )
            group(setOf(TrainingEquipment.SLED, TrainingEquipment.ROPE), "sled_pull sled_rope_hand_over_hand_pull")
            group(
                TrainingEquipment.SANDBAG,
                """sandbag_lunge sandbag_bear_hug_carry sandbag_shoulder_carry sandbag_front_rack_carry sandbag_clean
                sandbag_to_shoulder sandbag_over_shoulder sandbag_squat sandbag_reverse_lunge""",
            )
            group(TrainingEquipment.DUMBBELL, "farmers_carry suitcase_carry single_leg_db_calf_raise")
            group(TrainingEquipment.YOKE, "yoke_carry")
            group(TrainingEquipment.TIRE, "tire_flip")
            group(
                TrainingEquipment.STATIONARY_BIKE,
                """bike bike_cal bike_erg_cal air_bike_cal air_bike_distance cadence_spin standing_bike_climb
                bike_sprint_interval bike_sweet_spot_interval bike_vo2_interval single_leg_pedaling_drill bike_recovery_spin""",
            )
            group(TrainingEquipment.BICYCLE, "bike_endurance_ride outdoor-bike")
            group(
                TrainingEquipment.ROWER,
                "row row_cal row_legs_only row_arms_only row_pause_drill row_low_rate row_power_interval " +
                    "row_steady_state row_rate_ladder row_pick_drill",
            )
            group(TrainingEquipment.SKI_ERG, "ski ski_cal")
            group(TrainingEquipment.TREADMILL, "treadmill_run")
            group(TrainingEquipment.STAIRS, "stair_run")
            group(
                TrainingEquipment.POOL,
                "freestyle_swim backstroke_swim breaststroke_swim butterfly_swim swim_catch_up_drill swim_sculling",
            )
            group(setOf(TrainingEquipment.POOL, TrainingEquipment.KICKBOARD), "swim_kickboard")
            group(setOf(TrainingEquipment.POOL, TrainingEquipment.PULL_BUOY), "swim_pull_buoy")
            group(TrainingEquipment.DOWEL, "shoulder_pass_through")
            val reviewedGym =
                """wide_grip_lat_pulldown close_grip_lat_pulldown reverse_grip_lat_pulldown wide_grip_cable_row high_to_low_cable_fly
                single_arm_cable_fly cable_reverse_fly single_arm_cable_pushdown v_bar_triceps_pushdown reverse_grip_pushdown
                cable_triceps_kickback rope_hammer_curl high_cable_curl bayesian_cable_curl cable_upright_row cable_y_raise cable_front_raise
                cable_shrug cable_external_rotation low_to_high_cable_chop cable_hip_abduction cable_hip_adduction cable_romanian_deadlift
                decline_db_press neutral_grip_db_press db_squeeze_press decline_db_fly arnold_press db_upright_row incline_db_y_raise
                lean_away_db_lateral_raise db_kroc_row db_bent_over_row db_high_pull db_stiff_leg_deadlift db_sumo_squat db_curtsy_lunge
                db_deficit_reverse_lunge db_lateral_step_up zottman_curl db_spider_curl cross_body_hammer_curl db_preacher_curl db_skull_crusher
                db_tate_press db_wrist_curl db_reverse_wrist_curl db_hang_power_clean db_power_clean db_hang_snatch db_suitcase_deadlift
                db_farmers_carry seated_db_calf_raise db_side_bend russian_kb_swing double_kb_swing kb_clean double_kb_clean kb_push_press
                double_kb_press kb_bottoms_up_press kb_windmill kb_halo kb_around_the_world kb_figure_eight kb_single_leg_rdl kb_row
                kb_gorilla_row kb_high_pull kb_sumo_deadlift_high_pull kb_floor_press kb_bottoms_up_carry kb_suitcase_deadlift
                kb_front_rack_reverse_lunge kb_cossack_squat double_kb_snatch pendlay_row barbell_seal_row meadows_row landmine_rotation
                landmine_reverse_lunge jm_press z_press behind_neck_push_press pin_squat barbell_walking_lunge barbell_split_squat
                snatch_grip_deadlift stiff_leg_deadlift paused_deadlift paused_bench_press spoto_press barbell_upright_row barbell_drag_curl
                ez_bar_curl barbell_wrist_curl behind_back_barbell_shrug barbell_calf_raise barbell_rollout weighted_pull_up weighted_chin_up
                weighted_dead_hang close_grip_pull_up mixed_grip_pull_up commando_pull_up typewriter_pull_up explosive_pull_up towel_pull_up
                negative_chin_up one_arm_dead_hang flexed_arm_hang hanging_leg_raise strict_toes_to_bar hanging_l_sit hanging_windshield_wiper
                hanging_oblique_knee_raise advanced_tuck_front_lever tuck_front_lever_raise"""
                    .trim().split(Regex("\\s+")).toSet()
            val benchGym =
                """wide_grip_cable_row decline_db_press neutral_grip_db_press db_squeeze_press decline_db_fly incline_db_y_raise
                db_kroc_row db_spider_curl db_preacher_curl db_skull_crusher db_tate_press db_wrist_curl db_reverse_wrist_curl
                seated_db_calf_raise barbell_seal_row jm_press paused_bench_press spoto_press barbell_wrist_curl"""
                    .trim().split(Regex("\\s+")).toSet()
            val rackGym =
                setOf("jm_press", "behind_neck_push_press", "pin_squat", "paused_bench_press", "spoto_press", "barbell_calf_raise")
            GymMovements.all.forEach { gym ->
                val main =
                    when (gym.equipment) {
                        GymEquipment.MACHINE -> TrainingEquipment.MACHINE
                        GymEquipment.CABLE -> TrainingEquipment.CABLE
                        GymEquipment.DUMBBELL -> TrainingEquipment.DUMBBELL
                        GymEquipment.KETTLEBELL -> TrainingEquipment.KETTLEBELL
                        GymEquipment.BARBELL -> TrainingEquipment.BARBELL
                        GymEquipment.PULL_UP_BAR -> TrainingEquipment.PULL_UP_BAR
                    }
                val required =
                    buildSet {
                        add(if (gym.key == "ez_bar_curl") TrainingEquipment.EZ_BAR else main)
                        if (gym.key in benchGym) add(TrainingEquipment.BENCH)
                        if (gym.key in rackGym) add(TrainingEquipment.RACK)
                        if (gym.key in setOf("db_deficit_reverse_lunge", "db_lateral_step_up")) add(TrainingEquipment.BOX)
                        if (gym.key == "lean_away_db_lateral_raise") add(TrainingEquipment.ANCHOR)
                        if (gym.key in setOf("meadows_row", "landmine_rotation", "landmine_reverse_lunge")) add(TrainingEquipment.LANDMINE)
                        if (gym.key in setOf("weighted_pull_up", "weighted_chin_up", "weighted_dead_hang")) {
                            add(
                                TrainingEquipment.ADDED_LOAD,
                            )
                        }
                        if (gym.key == "towel_pull_up") add(TrainingEquipment.TOWEL)
                    }
                check(
                    put(
                        gym.key,
                        MovementEquipmentProfile(
                            required, main == TrainingEquipment.MACHINE || gym.key in reviewedGym, gym.reference.url,
                        ),
                    ) == null,
                )
            }
        }

    fun forMovement(key: String): MovementEquipmentProfile = entries[key] ?: unknown

    fun forWorkout(workout: LibraryWorkout): WorkoutEquipmentProfile {
        val keys = workout.blocks.flatMap { it.items }.map { it.movement }.toSet()
        return WorkoutEquipmentProfile(
            keys.flatMap { forMovement(it).required }.toSet(),
            keys.filter { !forMovement(it).complete }.toSet() +
                (if (workout.blocks.isEmpty()) setOf("workout") else emptySet()) +
                workout.blocks.mapIndexedNotNull { index, block -> if (block.freeform || block.items.isEmpty()) "block:$index" else null },
        )
    }

    fun matches(
        workout: LibraryWorkout,
        filter: String?,
    ): Boolean {
        if (filter == null) return true
        val profile = forWorkout(workout)
        if (filter == "UNKNOWN") return !profile.complete
        if (!profile.complete) return false
        if (filter == "NONE") return profile.required.isEmpty()
        return TrainingEquipment.entries.firstOrNull { it.name == filter }?.let { it in profile.required } == true
    }
}
