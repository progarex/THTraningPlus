package dev.trainingplus.core.model

/** Offline display aliases; keys and movement measures remain language-independent. */
object MovementTranslations {
    private fun resource(name: String): List<List<String>> =
        requireNotNull(MovementTranslations::class.java.getResourceAsStream("/content/$name"))
            .bufferedReader(Charsets.UTF_8).use { it.readText() }.lineSequence()
            .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split('|') }.toList()

    private val sources by lazy { resource("movement-names.tsv").associate { it[0] to (it[1] to it[2]) } }

    val names: Map<String, Pair<String, String>> by lazy {
        canonicalNames + resource("movement-extra.tsv").associate { it[0] to (it[1] to it[2]) }
    }

    fun name(
        movement: CatalogMovement,
        language: AppLanguage,
    ): String? {
        if (sources[movement.key] != (movement.nameEn to movement.nameEs)) return null
        val pair = names[movement.key] ?: return null
        return if (language == AppLanguage.ITALIAN) pair.second else pair.first
    }

    private val canonicalNames: Map<String, Pair<String, String>> =
        """
        thruster|Esquat amb empenta|Squat con spinta
        pull_up|Dominada|Trazione alla sbarra
        strict_pull_up|Dominada estricta|Trazione rigorosa
        c2b_pull_up|Dominada amb pit a la barra|Trazione petto alla sbarra
        l_pull_up|Dominada en L|Trazione a L
        jumping_pull_up|Dominada amb salt|Trazione con salto
        burpee_pull_up|Búrpi amb dominada|Burpee con trazione
        clean_and_jerk|Carregada i dos temps|Slancio
        power_clean_and_jerk|Carregada de potència i dos temps|Girata di potenza e slancio
        snatch|Arrencada|Strappo
        squat_snatch|Arrencada amb esquat|Strappo in accosciata
        power_snatch|Arrencada de potència|Strappo di potenza
        deadlift|Pes mort|Stacco da terra
        hspu|Flexió en vertical|Piegamento in verticale
        ring_hspu|Flexió en vertical a les anelles|Piegamento in verticale agli anelli
        squat_clean|Carregada amb esquat|Girata in accosciata
        power_clean|Carregada de potència|Girata di potenza
        hang_power_clean|Carregada de potència des de penjat|Girata di potenza dalla sospensione
        ring_dip|Fons a les anelles|Dip agli anelli
        run|Cursa|Corsa
        run_backwards|Cursa enrere|Corsa all'indietro
        kb_swing|Balanceig amb pesa russa|Slancio con kettlebell
        wall_ball|Llançament de pilota a la paret|Lancio della palla al muro
        double_under|Salt doble de corda|Salto doppio con la corda
        sit_up|Abdominal|Addominale
        ghd_sit_up|Abdominal en GHD|Addominale al GHD
        push_up|Flexió|Piegamento sulle braccia
        ring_push_up|Flexió a les anelles|Piegamento agli anelli
        air_squat|Esquat sense pes|Squat a corpo libero
        pistol|Esquat a una cama altern|Squat su una gamba alternato
        box_jump|Salt al calaix|Salto sul box
        burpee_box_jump|Búrpi amb salt per sobre del calaix|Burpee con salto oltre il box
        box_step_up|Pujada al calaix|Salita sul box
        row|Rem|Vogata
        row_cal|Rem (calories)|Vogata (calorie)
        ski|Ergòmetre d'esquí|Ergometro da sci
        ski_cal|Ergòmetre d'esquí (calories)|Ergometro da sci (calorie)
        bike_cal|Bicicleta d'aire (calories)|Bici ad aria (calorie)
        overhead_squat|Esquat amb barra sobre el cap|Squat con bilanciere sopra la testa
        back_squat|Esquat amb barra posterior|Squat con bilanciere posteriore
        front_squat|Esquat frontal|Squat frontale
        bench_press|Press de banca|Distensione su panca
        strict_press|Press estricte|Distensione rigorosa
        push_press|Press amb impuls|Distensione con spinta
        push_jerk|Dos temps amb flexió|Slancio con piegamento
        sdhp|Pes mort sumo amb estirada alta|Stacco sumo con tirata alta
        muscle_up|Pujada a pols|Muscle-up
        burpee|Búrpi|Burpee
        bar_facing_burpee|Búrpi de cara a la barra|Burpee di fronte al bilanciere
        back_extension|Extensió lumbar|Estensione lombare
        kte|Genolls als colzes|Ginocchia ai gomiti
        t2b|Puntes dels peus a la barra|Punte dei piedi alla sbarra
        rope_climb|Pujada a la corda|Salita alla corda
        jumping_jack|Salt obrint braços i cames|Saltello a braccia e gambe divaricate
        walking_lunge|Gambada caminant|Affondo camminato
        plate_oh_lunge|Gambada amb disc sobre el cap|Affondo con disco sopra la testa
        db_squat_clean|Carregada amb esquat i manuelles|Girata in accosciata con manubri
        db_split_clean|Carregada amb tisora i manuelles|Girata in divaricata con manubri
        db_burpee_deadlift|Búrpi i pes mort amb manuelles|Burpee e stacco con manubri
        plate_run|Cursa amb disc|Corsa con disco
        sled_push|Empenta de trineu|Spinta della slitta
        sled_pull|Tracció de trineu|Trazione della slitta
        burpee_broad_jump|Búrpi amb salt de llargada|Burpee con salto in lungo
        farmers_carry|Passeig del granger|Camminata del contadino
        sandbag_lunge|Gambada amb sac de sorra|Affondo con sacco di sabbia
        rest|Descans|Riposo
        """.trimIndent().lineSequence().filter(String::isNotBlank).associate { line ->
            val columns = line.split('|')
            columns[0] to (columns[1] to columns[2])
        }
}
