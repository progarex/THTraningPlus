package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

/**
 * Widely published classic benchmark workouts (Girls and Heroes) plus full race simulations.
 * Race simulations are unofficial training sessions; zone standards and loads change between seasons and divisions.
 */
object ClassicBenchmarks {
    const val DEKA_TAG = "deka"

    private fun rx(
        movement: String,
        reps: Int? = null,
        metres: Int? = null,
        calories: Int? = null,
        load: RxLoad? = null,
        box: RxLoad? = null,
        noteEn: String? = null,
        noteEs: String? = null,
    ) = Prescription(
        movement,
        reps = reps,
        distanceM = metres?.toDouble(),
        calories = calories,
        rxLoadKg = load,
        rxBoxCm = box,
        note = if (noteEn != null && noteEs != null) LocalizedText.bilingual(noteEn, noteEs) else null,
    )

    private fun kg(
        male: Double,
        female: Double,
    ) = RxLoad(male, female)

    private val BOX = RxLoad(60.0, 50.0)

    private fun classic(
        id: String,
        name: String,
        category: String,
        block: WorkoutBlock,
        vest: RxLoad? = null,
    ): LibraryWorkout {
        val hero = category == "HERO"
        return LibraryWorkout(
            id = "classic-${if (hero) "hero" else "girl"}-$id",
            name = name,
            category = category,
            blocks = listOf(block),
            tags = listOf(if (hero) "long" else "short", "classic", "benchmark"),
            description =
                if (hero) {
                    LocalizedText.bilingual(
                        "Classic Hero benchmark, named in honour of a fallen service member. Partition the work as needed and scale to " +
                            "finish safely.",
                        "Benchmark Hero cl\u00e1sico, nombrado en honor a un militar ca\u00eddo. Reparte el trabajo como necesites y " +
                            "adapta para terminar con seguridad.",
                    )
                } else {
                    LocalizedText.bilingual(
                        "Classic Girls benchmark. Repeat it over time to measure progress; scale loads and reps to your ability.",
                        "Benchmark Girls cl\u00e1sico. Rep\u00edtelo con el tiempo para medir tu progreso; adapta cargas y " +
                            "repeticiones a tu nivel.",
                    )
                },
            optionalVestKg = vest,
        )
    }

    private fun forTime(
        items: List<Prescription>,
        rounds: Int? = null,
        repScheme: List<Int>? = null,
        restSec: Int? = null,
    ) = WorkoutBlock(
        WorkoutFormat.FOR_TIME,
        ScoreType.TIME,
        items,
        rounds = rounds,
        repScheme = repScheme,
        restBetweenRoundsSec = restSec,
    )

    private fun amrap(
        minutes: Int,
        items: List<Prescription>,
    ) = WorkoutBlock(WorkoutFormat.AMRAP, ScoreType.ROUNDS_REPS, items, durationSec = minutes * 60)

    val girls: List<LibraryWorkout> =
        listOf(
            classic(
                "amanda",
                "Amanda",
                "GIRL",
                forTime(listOf(rx("muscle_up"), rx("squat_snatch", load = kg(61.0, 43.0))), repScheme = listOf(9, 7, 5)),
            ),
            classic(
                "angie",
                "Angie",
                "GIRL",
                forTime(listOf(rx("pull_up", 100), rx("push_up", 100), rx("sit_up", 100), rx("air_squat", 100))),
            ),
            classic("annie", "Annie", "GIRL", forTime(listOf(rx("double_under"), rx("sit_up")), repScheme = listOf(50, 40, 30, 20, 10))),
            classic(
                "barbara",
                "Barbara",
                "GIRL",
                forTime(listOf(rx("pull_up", 20), rx("push_up", 30), rx("sit_up", 40), rx("air_squat", 50)), rounds = 5, restSec = 180),
            ),
            classic(
                "chelsea",
                "Chelsea",
                "GIRL",
                WorkoutBlock(
                    WorkoutFormat.EMOM,
                    ScoreType.ROUNDS,
                    listOf(rx("pull_up", 5), rx("push_up", 10), rx("air_squat", 15)),
                    rounds = 30,
                    durationSec = 1800,
                    intervalSec = 60,
                ),
            ),
            classic("cindy", "Cindy", "GIRL", amrap(20, listOf(rx("pull_up", 5), rx("push_up", 10), rx("air_squat", 15)))),
            classic(
                "diane",
                "Diane",
                "GIRL",
                forTime(listOf(rx("deadlift", load = kg(102.0, 70.0)), rx("hspu")), repScheme = listOf(21, 15, 9)),
            ),
            classic(
                "elizabeth",
                "Elizabeth",
                "GIRL",
                forTime(listOf(rx("squat_clean", load = kg(61.0, 43.0)), rx("ring_dip")), repScheme = listOf(21, 15, 9)),
            ),
            classic(
                "eva",
                "Eva",
                "GIRL",
                forTime(listOf(rx("run", metres = 800), rx("kb_swing", 30, load = kg(32.0, 24.0)), rx("pull_up", 30)), rounds = 5),
            ),
            classic(
                "fran",
                "Fran",
                "GIRL",
                forTime(listOf(rx("thruster", load = kg(43.0, 30.0)), rx("pull_up")), repScheme = listOf(21, 15, 9)),
            ),
            classic("grace", "Grace", "GIRL", forTime(listOf(rx("clean_and_jerk", 30, load = kg(61.0, 43.0))))),
            classic(
                "helen",
                "Helen",
                "GIRL",
                forTime(listOf(rx("run", metres = 400), rx("kb_swing", 21, load = kg(24.0, 16.0)), rx("pull_up", 12)), rounds = 3),
            ),
            classic("isabel", "Isabel", "GIRL", forTime(listOf(rx("snatch", 30, load = kg(61.0, 43.0))))),
            classic(
                "jackie",
                "Jackie",
                "GIRL",
                forTime(listOf(rx("row", metres = 1000), rx("thruster", 50, load = kg(20.0, 15.0)), rx("pull_up", 30))),
            ),
            classic("karen", "Karen", "GIRL", forTime(listOf(rx("wall_ball", 150, load = kg(9.0, 6.0))))),
            classic(
                "kelly",
                "Kelly",
                "GIRL",
                forTime(
                    listOf(rx("run", metres = 400), rx("box_jump", 30, box = BOX), rx("wall_ball", 30, load = kg(9.0, 6.0))),
                    rounds = 5,
                ),
            ),
            classic("mary", "Mary", "GIRL", amrap(20, listOf(rx("hspu", 5), rx("pistol", 10), rx("pull_up", 15)))),
            classic(
                "nancy",
                "Nancy",
                "GIRL",
                forTime(listOf(rx("run", metres = 400), rx("overhead_squat", 15, load = kg(43.0, 30.0))), rounds = 5),
            ),
            classic(
                "nicole",
                "Nicole",
                "GIRL",
                WorkoutBlock(
                    WorkoutFormat.AMRAP,
                    ScoreType.REPS,
                    listOf(
                        rx("run", metres = 400),
                        rx(
                            "pull_up",
                            1,
                            noteEn = "Max pull-ups after each run; score total pull-ups.",
                            noteEs = "M\u00e1ximo de dominadas tras cada carrera; anota el total de dominadas.",
                        ),
                    ),
                    durationSec = 1200,
                ),
            ),
        )

    private val vest = RxLoad(9.0, 6.0)

    val heroes: List<LibraryWorkout> =
        listOf(
            classic(
                "murph",
                "Murph",
                "HERO",
                forTime(
                    listOf(
                        rx("run", metres = 1600),
                        rx(
                            "pull_up",
                            100,
                            noteEn = "Partition pull-ups, push-ups and squats as needed.",
                            noteEs = "Reparte dominadas, flexiones y sentadillas como necesites.",
                        ),
                        rx("push_up", 200),
                        rx("air_squat", 300),
                        rx("run", metres = 1600),
                    ),
                ),
                vest = vest,
            ),
            classic(
                "dt",
                "DT",
                "HERO",
                forTime(
                    listOf(
                        rx("deadlift", 12, load = kg(70.0, 47.5)),
                        rx("hang_power_clean", 9, load = kg(70.0, 47.5)),
                        rx("push_jerk", 6, load = kg(70.0, 47.5)),
                    ),
                    rounds = 5,
                ),
            ),
            classic("jt", "JT", "HERO", forTime(listOf(rx("hspu"), rx("ring_dip"), rx("push_up")), repScheme = listOf(21, 15, 9))),
            classic(
                "michael",
                "Michael",
                "HERO",
                forTime(listOf(rx("run", metres = 800), rx("back_extension", 50), rx("sit_up", 50)), rounds = 3),
            ),
            classic("nate", "Nate", "HERO", amrap(20, listOf(rx("muscle_up", 2), rx("hspu", 4), rx("kb_swing", 8, load = kg(32.0, 24.0))))),
            classic("randy", "Randy", "HERO", forTime(listOf(rx("power_snatch", 75, load = kg(34.0, 25.0))))),
            classic("ryan", "Ryan", "HERO", forTime(listOf(rx("muscle_up", 7), rx("burpee", 21)), rounds = 5)),
            classic(
                "badger",
                "Badger",
                "HERO",
                forTime(listOf(rx("squat_clean", 30, load = kg(43.0, 30.0)), rx("pull_up", 30), rx("run", metres = 800)), rounds = 3),
            ),
            classic(
                "josh",
                "Josh",
                "HERO",
                forTime(
                    listOf(
                        rx("overhead_squat", 21, load = kg(43.0, 30.0)),
                        rx("pull_up", 42),
                        rx("overhead_squat", 15, load = kg(43.0, 30.0)),
                        rx("pull_up", 30),
                        rx("overhead_squat", 9, load = kg(43.0, 30.0)),
                        rx("pull_up", 18),
                    ),
                ),
            ),
            classic(
                "daniel",
                "Daniel",
                "HERO",
                forTime(
                    listOf(
                        rx("pull_up", 50),
                        rx("run", metres = 400),
                        rx("thruster", 21, load = kg(43.0, 30.0)),
                        rx("run", metres = 800),
                        rx("thruster", 21, load = kg(43.0, 30.0)),
                        rx("run", metres = 400),
                        rx("pull_up", 50),
                    ),
                ),
            ),
            classic(
                "jerry",
                "Jerry",
                "HERO",
                forTime(listOf(rx("run", metres = 1600), rx("row", metres = 2000), rx("run", metres = 1600))),
            ),
        )

    // ---------------------------------------------------------------- Race simulations

    private fun warmUp(items: List<Prescription>) =
        WorkoutBlock(
            WorkoutFormat.EMOM,
            ScoreType.COMPLETION,
            items,
            rounds = 12,
            durationSec = 720,
            intervalSec = 60,
            label = ExpansionWorkouts.WARM_UP,
            note =
                LocalizedText.bilingual(
                    "Easy effort: one movement per minute, rotating through the list.",
                    "Ritmo suave: un movimiento por minuto, en rotaci\u00f3n.",
                ),
        )

    private val RACE_WARM_UP =
        listOf(
            rx("run", metres = 400),
            rx("row", metres = 250),
            rx("ski", metres = 250),
            rx("air_squat", 15),
            rx("burpee", 5),
            rx("walking_lunge", 12),
        )

    private val HYROX_STATIONS =
        listOf(
            rx("ski", metres = 1000),
            rx(
                "sled_push",
                metres = 50,
                load = kg(152.0, 102.0),
                noteEn = "Open load including the sled.",
                noteEs = "Carga Open incluido el trineo.",
            ),
            rx(
                "sled_pull",
                metres = 50,
                load = kg(103.0, 78.0),
                noteEn = "Open load including the sled.",
                noteEs = "Carga Open incluido el trineo.",
            ),
            rx("burpee_broad_jump", metres = 80),
            rx("row", metres = 1000),
            rx("farmers_carry", metres = 200, load = kg(24.0, 16.0), noteEn = "Per hand.", noteEs = "Por mano."),
            rx("sandbag_lunge", metres = 100, load = kg(20.0, 10.0)),
            rx(
                "wall_ball",
                100,
                load = kg(6.0, 4.0),
                noteEn = "Targets 3.0 m / 2.7 m.",
                noteEs = "Objetivos 3,0 m / 2,7 m.",
            ),
        )

    /** The ten DEKA zones in race order; loads are typical open-division values and may differ by season. */
    private val DEKA_ZONES =
        listOf(
            rx(
                "sandbag_reverse_lunge",
                30,
                load = kg(20.0, 15.0),
                noteEn = "Zone 1: alternating reverse lunges holding a RAM or sandbag.",
                noteEs = "Zona 1: zancadas inversas alternas sujetando un RAM o saco.",
            ),
            rx("row", metres = 500, noteEn = "Zone 2.", noteEs = "Zona 2."),
            rx("box_jump", 20, box = BOX, noteEn = "Zone 3: box jump-overs.", noteEs = "Zona 3: saltos por encima del caj\u00f3n."),
            rx(
                "weighted_sit_up",
                25,
                load = kg(6.0, 4.0),
                noteEn = "Zone 4: medicine-ball sit-up throws.",
                noteEs = "Zona 4: abdominales con lanzamiento de bal\u00f3n medicinal.",
            ),
            rx("ski", metres = 500, noteEn = "Zone 5.", noteEs = "Zona 5."),
            rx("farmers_carry", metres = 100, load = kg(27.0, 18.0), noteEn = "Zone 6: per hand.", noteEs = "Zona 6: por mano."),
            rx("air_bike_cal", calories = 25, noteEn = "Zone 7.", noteEs = "Zona 7."),
            rx(
                "sandbag_over_shoulder",
                20,
                load = kg(27.0, 18.0),
                noteEn = "Zone 8: dead-ball wall-overs.",
                noteEs = "Zona 8: bal\u00f3n muerto por encima del muro.",
            ),
            rx(
                "sled_push",
                metres = 50,
                noteEn = "Zone 9: tank push and pull in alternating lengths.",
                noteEs = "Zona 9: empuje y arrastre del tanque en tramos alternos.",
            ),
            rx(
                "burpee",
                20,
                noteEn = "Zone 10: RAM burpees, lifting the RAM after each rep.",
                noteEs = "Zona 10: burpees con RAM, levant\u00e1ndolo tras cada repetici\u00f3n.",
            ),
        )

    private fun raceSim(
        id: String,
        name: String,
        tag: String,
        items: List<Prescription>,
        capMinutes: Int,
        labelEn: String,
        descriptionEn: String,
        descriptionEs: String,
    ) = LibraryWorkout(
        id = "race-$id",
        name = name,
        category = "HYROX_SIM",
        blocks =
            listOf(
                warmUp(RACE_WARM_UP),
                WorkoutBlock(
                    WorkoutFormat.FOR_TIME,
                    ScoreType.TIME_OR_REPS,
                    items,
                    timeCapSec = capMinutes * 60,
                    label = labelEn,
                ),
            ),
        tags = listOf("long", tag, "race-simulation", "warm-up"),
        description = LocalizedText.bilingual(descriptionEn, descriptionEs),
    )

    val raceSimulations: List<LibraryWorkout> =
        listOf(
            raceSim(
                "hyrox-full",
                "HYROX Full Simulation",
                "hyrox",
                HYROX_STATIONS.flatMap { listOf(rx("run", metres = 1000), it) },
                120,
                "Full race",
                "Unofficial full HYROX singles Open simulation: 8 \u00d7 1 km run, each followed by its station in race order. " +
                    "Check the current rulebook for your division.",
                "Simulaci\u00f3n no oficial completa de HYROX individual Open: 8 \u00d7 1 km de carrera, cada uno seguido de su " +
                    "estaci\u00f3n en orden de carrera. Consulta el reglamento vigente de tu divisi\u00f3n.",
            ),
            raceSim(
                "deka-fit",
                "DEKA FIT Simulation",
                DEKA_TAG,
                DEKA_ZONES.flatMap { listOf(rx("run", metres = 500), it) },
                90,
                "Full race",
                "Unofficial DEKA FIT simulation: 10 zones, each preceded by a 500 m run (5 km total). " +
                    "Zone loads vary by division; check the current rulebook.",
                "Simulaci\u00f3n no oficial de DEKA FIT: 10 zonas, cada una precedida de 500 m de carrera (5 km en total). " +
                    "Las cargas var\u00edan por divisi\u00f3n; consulta el reglamento vigente.",
            ),
            raceSim(
                "deka-mile",
                "DEKA MILE Simulation",
                DEKA_TAG,
                DEKA_ZONES.flatMap { listOf(rx("run", metres = 160), it) },
                60,
                "Full race",
                "Unofficial DEKA MILE simulation: 10 zones, each preceded by a 160 m run (about one mile in total). " +
                    "Zone loads vary by division; check the current rulebook.",
                "Simulaci\u00f3n no oficial de DEKA MILE: 10 zonas, cada una precedida de 160 m de carrera (una milla en total). " +
                    "Las cargas var\u00edan por divisi\u00f3n; consulta el reglamento vigente.",
            ),
            raceSim(
                "deka-strong",
                "DEKA STRONG Simulation",
                DEKA_TAG,
                DEKA_ZONES,
                45,
                "Full race",
                "Unofficial DEKA STRONG simulation: the 10 zones back to back with no running. " +
                    "Zone loads vary by division; check the current rulebook.",
                "Simulaci\u00f3n no oficial de DEKA STRONG: las 10 zonas seguidas, sin carrera. " +
                    "Las cargas var\u00edan por divisi\u00f3n; consulta el reglamento vigente.",
            ),
        )

    val all: List<LibraryWorkout> get() = girls + heroes + raceSimulations
}
