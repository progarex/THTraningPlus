package dev.trainingplus.core.domain

import dev.trainingplus.core.model.LibraryWorkout
import dev.trainingplus.core.model.Prescription
import dev.trainingplus.core.model.RxLoad
import dev.trainingplus.core.model.ScoreType
import dev.trainingplus.core.model.WorkoutBlock
import dev.trainingplus.core.model.WorkoutFormat

/** Original short benchmark-style tests and long hero-style chippers; no canonical benchmark is copied. */
object BenchmarkStyleWorkouts {
    private val vest = RxLoad(9.0, 6.0)
    private val barbellLoads =
        mapOf(
            "deadlift" to RxLoad(102.0, 70.0),
            "hang_power_clean" to RxLoad(61.0, 43.0),
            "front_squat" to RxLoad(61.0, 43.0),
            "power_clean" to RxLoad(61.0, 43.0),
            "power_snatch" to RxLoad(43.0, 30.0),
            "push_press" to RxLoad(52.0, 35.0),
            "thruster" to RxLoad(43.0, 30.0),
            "wall_ball" to RxLoad(9.0, 6.0),
            "kb_swing" to RxLoad(24.0, 16.0),
        )

    private fun reps(
        movement: String,
        count: Int? = null,
        metres: Int? = null,
        calories: Int? = null,
        note: String? = null,
    ) = Prescription(
        movement,
        reps = count,
        distanceM = metres?.toDouble(),
        calories = calories,
        rxLoadKg = barbellLoads[movement],
        note = note,
    )

    private fun workout(
        id: String,
        name: String,
        category: String,
        format: WorkoutFormat,
        score: ScoreType,
        items: List<Prescription>,
        descriptionEn: String,
        descriptionEs: String,
        rounds: Int? = null,
        repScheme: List<Int>? = null,
        durationSec: Int? = null,
        intervalSec: Int? = null,
        timeCapSec: Int? = null,
        vest: RxLoad? = null,
    ) = LibraryWorkout(
        id = id,
        name = name,
        category = category,
        blocks =
            listOf(
                WorkoutBlock(
                    format = format,
                    scoreType = score,
                    items = items,
                    rounds = rounds,
                    repScheme = repScheme,
                    durationSec = durationSec,
                    intervalSec = intervalSec,
                    timeCapSec = timeCapSec,
                    note =
                        if (category == "HERO") {
                            LocalizedText.bilingual(
                                "Teams may split the prescribed work as needed.",
                                "Los equipos pueden repartirse el trabajo indicado.",
                            )
                        } else {
                            null
                        },
                ),
            ),
        tags = listOf(if (category == "GIRL") "short" else "long", "original", "benchmark-style"),
        description = LocalizedText.bilingual(descriptionEn, descriptionEs),
        optionalVestKg = vest,
    )

    private fun girl(
        id: String,
        name: String,
        format: WorkoutFormat,
        score: ScoreType,
        items: List<Prescription>,
        rounds: Int? = null,
        repScheme: List<Int>? = null,
        durationSec: Int? = null,
        intervalSec: Int? = null,
    ) = workout(
        id = "girl-$id",
        name = name,
        category = "GIRL",
        format = format,
        score = score,
        items = items,
        descriptionEn = "An original short benchmark-style test. Scale loads and reps to your ability.",
        descriptionEs = "Una prueba original y breve de estilo benchmark. Adapta cargas y repeticiones a tu nivel.",
        rounds = rounds,
        repScheme = repScheme,
        durationSec = durationSec,
        intervalSec = intervalSec,
    )

    private fun hero(
        id: String,
        name: String,
        items: List<Prescription>,
        capMinutes: Int,
        vest: Boolean = false,
    ) = workout(
        id = "hero-$id",
        name = name,
        category = "HERO",
        format = WorkoutFormat.FOR_TIME,
        score = ScoreType.TIME_OR_REPS,
        items = items,
        descriptionEn = "An original long hero-style chipper; a partner may share the work. Scale for steady, safe completion.",
        descriptionEs =
            "Un chipper original y largo de estilo heroico; puedes repartir el trabajo con un compañero. " +
                "Adapta para terminar con seguridad.",
        timeCapSec = capMinutes * 60,
        vest = if (vest) this.vest else null,
    )

    val girls: List<LibraryWorkout> =
        listOf(
            girl(
                "avenna",
                "Avenna",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("deadlift"), reps("push_up")),
                repScheme = listOf(21, 15, 9),
            ),
            girl(
                "calira",
                "Calira",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("power_clean", 12), reps("sit_up", 15)),
                rounds = 5,
            ),
            girl(
                "delyra",
                "Delyra",
                WorkoutFormat.AMRAP,
                ScoreType.ROUNDS_REPS,
                listOf(reps("air_squat", 15), reps("push_up", 10), reps("sit_up", 12)),
                rounds = 15,
                durationSec = 900,
            ),
            girl("elaris", "Elaris", WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(reps("thruster", 30))),
            girl(
                "fiora",
                "Fiora",
                WorkoutFormat.EMOM,
                ScoreType.ROUNDS,
                listOf(reps("pull_up", 8), reps("air_squat", 12)),
                rounds = 12,
                durationSec = 720,
                intervalSec = 60,
            ),
            girl(
                "galena",
                "Galena",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("box_jump", 15), reps("kb_swing", 20)),
                rounds = 4,
            ),
            girl(
                "ivara",
                "Ivara",
                WorkoutFormat.AMRAP,
                ScoreType.ROUNDS_REPS,
                listOf(reps("burpee", 8), reps("walking_lunge", 16)),
                rounds = 18,
                durationSec = 1080,
            ),
            girl(
                "junoa",
                "Junoa",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("power_snatch", 10), reps("double_under", 40)),
                rounds = 4,
            ),
            girl(
                "kaelis",
                "Kaelis",
                WorkoutFormat.EMOM,
                ScoreType.COMPLETION,
                listOf(reps("wall_ball", 12)),
                rounds = 10,
                durationSec = 600,
                intervalSec = 60,
            ),
            girl("liora", "Liora", WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(reps("push_press", 12), reps("sit_up", 18)), rounds = 4),
            girl(
                "maelis",
                "Maelis",
                WorkoutFormat.AMRAP,
                ScoreType.ROUNDS_REPS,
                listOf(reps("row_cal", calories = 10), reps("push_up", 12), reps("air_squat", 15)),
                rounds = 16,
                durationSec = 960,
            ),
            girl("novara", "Novara", WorkoutFormat.FOR_TIME, ScoreType.TIME, listOf(reps("deadlift", 15), reps("burpee", 12)), rounds = 3),
            girl(
                "orlena",
                "Orlena",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("hang_power_clean", 10), reps("box_jump", 12)),
                rounds = 5,
            ),
            girl(
                "phaedra",
                "Phaedra",
                WorkoutFormat.AMRAP,
                ScoreType.ROUNDS_REPS,
                listOf(reps("run", metres = 200), reps("pull_up", 6), reps("sit_up", 12)),
                rounds = 14,
                durationSec = 840,
            ),
            girl(
                "quenara",
                "Quenara",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("front_squat", 12), reps("double_under", 30)),
                rounds = 4,
            ),
            girl(
                "ravelle",
                "Ravelle",
                WorkoutFormat.EMOM,
                ScoreType.ROUNDS,
                listOf(reps("power_clean", 5)),
                rounds = 10,
                durationSec = 600,
                intervalSec = 60,
            ),
            girl(
                "sorelia",
                "Sorelia",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("burpee_box_jump", 10), reps("sit_up", 15)),
                rounds = 4,
            ),
            girl(
                "tavira",
                "Tavira",
                WorkoutFormat.AMRAP,
                ScoreType.ROUNDS_REPS,
                listOf(reps("kb_swing", 12), reps("walking_lunge", 12), reps("push_up", 8)),
                rounds = 20,
                durationSec = 1200,
            ),
            girl(
                "virelle",
                "Virelle",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("thruster", 9), reps("pull_up", 9)),
                repScheme = listOf(15, 12, 9),
            ),
            girl(
                "zoraya",
                "Zoraya",
                WorkoutFormat.FOR_TIME,
                ScoreType.TIME,
                listOf(reps("run", metres = 400), reps("air_squat", 25), reps("push_up", 15)),
                rounds = 3,
            ),
        )

    val heroes: List<LibraryWorkout> =
        listOf(
            hero(
                "northstar-passage",
                "Northstar Passage",
                listOf(reps("run", metres = 1600), reps("push_up", 100), reps("sit_up", 100), reps("air_squat", 100)),
                40,
                true,
            ),
            hero(
                "granite-divide",
                "Granite Divide",
                listOf(reps("run", metres = 1200), reps("deadlift", 60), reps("box_step_up", 80), reps("run", metres = 1200)),
                40,
            ),
            hero(
                "copper-horizon",
                "Copper Horizon",
                listOf(reps("row", metres = 2000), reps("power_clean", 50), reps("push_up", 80), reps("run", metres = 1000)),
                45,
                true,
            ),
            hero(
                "winter-meridian",
                "Winter Meridian",
                listOf(reps("run", metres = 2000), reps("walking_lunge", 100), reps("pull_up", 60), reps("run", metres = 2000)),
                50,
                true,
            ),
            hero(
                "longshore-march",
                "Longshore March",
                listOf(
                    reps("run", metres = 1000),
                    reps("burpee", 80),
                    reps("sit_up", 100),
                    reps("walking_lunge", 100),
                    reps("run", metres = 1000),
                ),
                45,
            ),
            hero(
                "stonewake-relay",
                "Stonewake Relay",
                listOf(reps("row", metres = 2500), reps("kb_swing", 100), reps("push_up", 100), reps("box_jump", 80)),
                45,
            ),
            hero(
                "highplain-circuit",
                "Highplain Circuit",
                listOf(reps("run", metres = 800), reps("thruster", 40), reps("pull_up", 40), reps("run", metres = 800), reps("sit_up", 80)),
                40,
                true,
            ),
            hero(
                "redcliff-crossing",
                "Redcliff Crossing",
                listOf(reps("run", metres = 2400), reps("burpee_box_jump", 60), reps("walking_lunge", 80)),
                45,
            ),
            hero(
                "farwater-traverse",
                "Farwater Traverse",
                listOf(reps("row", metres = 3000), reps("deadlift", 50), reps("push_up", 100), reps("run", metres = 1600)),
                50,
            ),
            hero(
                "ashen-summit",
                "Ashen Summit",
                listOf(reps("run", metres = 1600), reps("power_snatch", 40), reps("box_jump", 80), reps("run", metres = 1600)),
                45,
                true,
            ),
            hero(
                "windward-passage",
                "Windward Passage",
                listOf(
                    reps("run", metres = 1000),
                    reps("wall_ball", 100),
                    reps("pull_up", 60),
                    reps("sit_up", 100),
                    reps("run", metres = 1000),
                ),
                45,
            ),
            hero(
                "ironbark-route",
                "Ironbark Route",
                listOf(reps("run", metres = 1200), reps("power_clean", 50), reps("walking_lunge", 100), reps("push_up", 80)),
                45,
                true,
            ),
            hero("duskwall-march", "Duskwall March", listOf(reps("run", metres = 2000), reps("burpee", 100), reps("air_squat", 150)), 50),
            hero(
                "silver-basin",
                "Silver Basin",
                listOf(reps("row", metres = 2000), reps("thruster", 50), reps("sit_up", 100), reps("run", metres = 2000)),
                50,
            ),
            hero(
                "wildstone-crossing",
                "Wildstone Crossing",
                listOf(reps("run", metres = 1600), reps("deadlift", 40), reps("box_step_up", 100), reps("run", metres = 1600)),
                45,
                true,
            ),
            hero(
                "frostline-circuit",
                "Frostline Circuit",
                listOf(
                    reps("run", metres = 1000),
                    reps("push_press", 50),
                    reps("pull_up", 50),
                    reps("burpee", 50),
                    reps("run", metres = 1000),
                ),
                45,
            ),
            hero(
                "ember-ridge",
                "Ember Ridge",
                listOf(reps("run", metres = 2400), reps("kb_swing", 100), reps("walking_lunge", 100), reps("push_up", 100)),
                50,
            ),
            hero(
                "tidebreak-relay",
                "Tidebreak Relay",
                listOf(reps("row", metres = 2500), reps("power_clean", 40), reps("burpee_box_jump", 50), reps("run", metres = 1200)),
                50,
                true,
            ),
            hero(
                "hollow-peak",
                "Hollow Peak",
                listOf(
                    reps("run", metres = 2000),
                    reps("front_squat", 40),
                    reps("sit_up", 100),
                    reps("pull_up", 50),
                    reps("run", metres = 2000),
                ),
                55,
            ),
            hero(
                "blueglass-traverse",
                "Blueglass Traverse",
                listOf(
                    reps("run", metres = 1600),
                    reps("wall_ball", 80),
                    reps("walking_lunge", 80),
                    reps("box_jump", 80),
                    reps("run", metres = 1600),
                ),
                50,
                true,
            ),
        )

    val all: List<LibraryWorkout> get() = girls + heroes
}
