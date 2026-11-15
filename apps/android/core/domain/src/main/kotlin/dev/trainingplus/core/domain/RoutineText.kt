package dev.trainingplus.core.domain

import dev.trainingplus.core.model.AppLanguage

internal class RoutineText(private val language: AppLanguage) {
    operator fun invoke(
        en: String,
        es: String,
        ca: String,
        it: String,
    ): String = LocalizedText.pick(LocalizedText.multilingual(en, es, ca, it), language)

    fun duration(seconds: Int): String = if (seconds % 60 == 0) "${seconds / 60} min" else "$seconds s"

    fun clock(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    fun title(kind: RoutineKind): String =
        when (kind) {
            RoutineKind.AEROBIC -> this("Easy aerobic", "Aeróbico suave", "Aeròbic suau", "Aerobico facile")
            RoutineKind.FARTLEK -> this("Fartlek", "Fartlek", "Fartlek", "Fartlek")
            RoutineKind.THRESHOLD -> this("Threshold", "Umbral (threshold)", "Llindar (threshold)", "Soglia (threshold)")
            RoutineKind.INTERVALS -> this("Intervals", "Intervalos", "Intervals", "Intervalli")
            RoutineKind.STRENGTH -> this("Strength", "Fuerza", "Força", "Forza")
            RoutineKind.MIXED -> this("Mixed", "Mixto", "Mixt", "Misto")
        }

    fun about(kind: RoutineKind): String =
        when (kind) {
            RoutineKind.AEROBIC ->
                this(
                    "Continuous easy effort builds your aerobic base. Keep a conversational effort; short walk breaks are fine.",
                    "El esfuerzo suave y continuo construye tu base aeróbica. Mantén un esfuerzo conversacional; las pausas " +
                        "caminando son válidas.",
                    "L'esforç suau i continu construeix la teva base aeròbica. Mantén un esforç conversacional; les pauses " +
                        "caminant són vàlides.",
                    "Lo sforzo facile e continuo costruisce la base aerobica. Mantieni uno sforzo da conversazione; le pause " +
                        "camminando vanno bene.",
                )
            RoutineKind.FARTLEK ->
                this(
                    "Fartlek means speed play: alternate steady surges with easy recovery, judged by effort (RPE 1-10) and " +
                        "the talk test, not by pace.",
                    "Fartlek significa juego de velocidad: alterna cambios de ritmo con recuperación suave, guiándote por el " +
                        "esfuerzo (RPE 1-10) y la prueba del habla, no por el ritmo.",
                    "Fartlek vol dir joc de velocitat: alterna canvis de ritme amb recuperació suau, guiant-te per l'esforç " +
                        "(RPE 1-10) i la prova de la parla, no pel ritme.",
                    "Fartlek significa gioco di velocità: alterna cambi di ritmo e recupero facile, in base allo sforzo " +
                        "(RPE 1-10) e al test del parlato, non al passo.",
                )
            RoutineKind.THRESHOLD ->
                this(
                    "Threshold training builds the effort you can sustain for about an hour. Stay comfortably hard and even, " +
                        "then recover easily between blocks.",
                    "El entrenamiento de umbral mejora el esfuerzo que puedes sostener casi una hora. Mantén un esfuerzo " +
                        "cómodamente duro y constante; recupera suave entre bloques.",
                    "L'entrenament de llindar millora l'esforç que pots sostenir quasi una hora. Mantén un esforç còmodament " +
                        "dur i constant; recupera suau entre blocs.",
                    "L'allenamento di soglia migliora lo sforzo sostenibile per circa un'ora. Resta impegnativo ma costante e " +
                        "recupera piano tra i blocchi.",
                )
            RoutineKind.INTERVALS ->
                this(
                    "Intervals alternate hard repetitions with easy recovery. Hold the same strong effort on every " +
                        "repetition; it is hard, never an all-out sprint.",
                    "Los intervalos alternan repeticiones duras con recuperación suave. Mantén el mismo esfuerzo fuerte en " +
                        "cada repetición; es duro, nunca un esprint máximo.",
                    "Els intervals alternen repeticions dures amb recuperació suau. Mantén el mateix esforç fort en cada " +
                        "repetició; és dur, mai un esprint màxim.",
                    "Gli intervalli alternano ripetute dure e recupero facile. Mantieni lo stesso sforzo intenso a ogni " +
                        "ripetuta; è duro, mai uno scatto massimale.",
                )
            RoutineKind.STRENGTH, RoutineKind.MIXED -> ""
        }

    fun explain(zone: RoutineZone): String =
        when (zone) {
            RoutineZone.RECOVERY ->
                this(
                    "RPE 2-3, recovery: walk or move gently until your breathing settles.",
                    "RPE 2-3, recuperación: camina o muévete despacio hasta que se calme la respiración.",
                    "RPE 2-3, recuperació: camina o mou-te a poc a poc fins que es calmi la respiració.",
                    "RPE 2-3, recupero: cammina o muoviti piano finché il respiro si calma.",
                )
            RoutineZone.EASY ->
                this(
                    "RPE 3-4, easy: you can hold a full conversation.",
                    "RPE 3-4, fácil: puedes mantener una conversación completa.",
                    "RPE 3-4, fàcil: pots mantenir una conversa completa.",
                    "RPE 3-4, facile: riesci a sostenere una conversazione completa.",
                )
            RoutineZone.STEADY ->
                this(
                    "RPE 5-6, steady: you can speak in short sentences.",
                    "RPE 5-6, constante: puedes hablar en frases cortas.",
                    "RPE 5-6, constant: pots parlar en frases curtes.",
                    "RPE 5-6, costante: riesci a parlare a frasi brevi.",
                )
            RoutineZone.THRESHOLD ->
                this(
                    "RPE 6-7, comfortably hard: only a few words at a time, but you can hold it.",
                    "RPE 6-7, cómodamente duro: solo unas pocas palabras seguidas, pero puedes sostenerlo.",
                    "RPE 6-7, còmodament dur: només unes poques paraules seguides, però pots sostenir-ho.",
                    "RPE 6-7, impegnativo ma sostenibile: poche parole alla volta, ma riesci a mantenerlo.",
                )
            RoutineZone.HARD ->
                this(
                    "RPE 7, hard: short phrases only. Keep every surge equally strong.",
                    "RPE 7, duro: solo frases muy cortas. Mantén cada cambio de ritmo igual de fuerte.",
                    "RPE 7, dur: només frases molt curtes. Mantén cada canvi de ritme igual de fort.",
                    "RPE 7, duro: solo frasi molto brevi. Mantieni ogni cambio di ritmo ugualmente forte.",
                )
            RoutineZone.VERY_HARD ->
                this(
                    "RPE 8-9, very hard but controlled: no talking. Make the last repetition as strong as the first.",
                    "RPE 8-9, muy duro pero controlado: sin hablar. Haz la última repetición tan fuerte como la primera.",
                    "RPE 8-9, molt dur però controlat: sense parlar. Fes l'última repetició tan forta com la primera.",
                    "RPE 8-9, molto duro ma controllato: senza parlare. Fai l'ultima ripetuta forte come la prima.",
                )
        }
}
