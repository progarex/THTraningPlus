package dev.trainingplus.feature.workouts

internal fun healthPrivacySection(languageTag: String): PolicySection =
    when (languageTag) {
        "es" ->
            PolicySection(
                "health",
                "Health Connect y dispositivos",
                listOf(
                    "Con tu permiso, OpenTraining+ lee de Health Connect las sesiones de ejercicio, la distancia, la frecuencia " +
                        "cardíaca, las calorías activas y los pasos. Importa automáticamente las actividades terminadas al abrir " +
                        "la app o cuando pulsas actualizar. No lee datos de salud en segundo plano ni escribe en Health Connect. " +
                        "El resumen de entrenamiento también lee los pasos del día y del periodo seleccionado, y calcula " +
                        "la frecuencia cardíaca media registrada durante los entrenamientos.",
                    "Las actividades y sus métricas se guardan solo en tu teléfono, con el nombre de la app de origen. " +
                        "Puedes crear y revisar una imagen o vídeo de resumen con las métricas disponibles y su origen, y elegir " +
                        "guardarlo o compartirlo con otra app. No se envía nada automáticamente. Al compartir, se aplica " +
                        "la política de la app receptora. No subimos estos datos ni los incluimos en exportaciones de datos " +
                        "ni prompts de IA. Las pruebas de carrera de 12 minutos confirmadas permiten calcular un VO2 máx. " +
                        "estimado y guardar su historial local; es una estimación de forma física, no una medición médica.",
                    "Puedes gestionar los permisos en Health Connect, desconectar la integración o eliminar los datos importados. " +
                        "Borrar todos los datos locales también desactiva la importación. Borrar una copia local no borra el " +
                        "original de Health Connect ni de la app de origen. Eliminar los datos de salud locales también " +
                        "elimina los resultados guardados de las pruebas de VO2 máx.",
                    "Garmin Connect y otras apps de origen pueden utilizar sus propios servicios en la nube antes de escribir " +
                        "en Health Connect. Sus políticas se aplican a ese proceso. OpenTraining+ no necesita una cuenta de " +
                        "Garmin ni accede a su nube.",
                ),
            )
        "ca" ->
            PolicySection(
                "health",
                "Health Connect i dispositius",
                listOf(
                    "Amb el teu permís, OpenTraining+ llegeix de Health Connect les sessions d'exercici, la distància, la " +
                        "freqüència cardíaca, les calories actives i els passos. Importa automàticament les activitats acabades " +
                        "quan obres l'app o prems actualitzar. No llegeix dades de salut en segon pla ni escriu a Health Connect. " +
                        "El resum d'entrenament també llegeix els passos del dia i del període seleccionat, i calcula " +
                        "la freqüència cardíaca mitjana registrada durant els entrenaments.",
                    "Les activitats i les seves mètriques es desen només al teu telèfon, amb el nom de l'app d'origen. " +
                        "Pots crear i revisar una imatge o vídeo de resum amb les mètriques disponibles i el seu origen, i triar " +
                        "desar-lo o compartir-lo amb una altra app. No s'envia res automàticament. En compartir, s'aplica " +
                        "la política de l'app receptora. No pugem aquestes dades ni les incloem en exportacions de dades " +
                        "ni prompts d'IA. Les proves de cursa de 12 minuts confirmades permeten calcular un VO2 màx. " +
                        "estimat i desar-ne l'historial local; és una estimació de forma física, no una mesura mèdica.",
                    "Pots gestionar els permisos a Health Connect, desconnectar la integració o eliminar les dades importades. " +
                        "Esborrar totes les dades locals també desactiva la importació. Esborrar una còpia local no esborra " +
                        "l'original de Health Connect ni de l'app d'origen. Eliminar les dades de salut locals també " +
                        "elimina els resultats desats de les proves de VO2 màx.",
                    "Garmin Connect i altres apps d'origen poden fer servir els seus propis serveis al núvol abans d'escriure " +
                        "a Health Connect. Les seves polítiques s'apliquen a aquest procés. OpenTraining+ no necessita un " +
                        "compte de Garmin ni accedeix al seu núvol.",
                ),
            )
        "it" ->
            PolicySection(
                "health",
                "Health Connect e dispositivi",
                listOf(
                    "Con il tuo permesso, OpenTraining+ legge da Health Connect le sessioni di esercizio, la distanza, la " +
                        "frequenza cardiaca, le calorie attive e i passi. Importa automaticamente le attività terminate quando " +
                        "apri l'app o tocchi aggiorna. Non legge dati sanitari in background e non scrive in Health Connect. " +
                        "Il riepilogo legge anche i passi del giorno e del periodo selezionato e calcola " +
                        "la frequenza cardiaca media registrata durante gli allenamenti.",
                    "Le attività e le relative metriche vengono salvate solo sul tuo telefono, con il nome dell'app di origine. " +
                        "Puoi creare e controllare un'immagine o un video riepilogativo con le metriche disponibili e la loro fonte, e " +
                        "scegliere di salvarla o condividerla con un'altra app. Non viene inviato nulla automaticamente. " +
                        "Alla condivisione si applica l'informativa dell'app destinataria. Non carichiamo questi dati e non " +
                        "li includiamo in esportazioni di dati o prompt per l'IA. I test di corsa di 12 minuti confermati " +
                        "permettono di calcolare un VO2 max stimato e salvarne la cronologia locale; è una stima della " +
                        "forma fisica, non una misurazione medica.",
                    "Puoi gestire i permessi in Health Connect, scollegare l'integrazione o eliminare i dati importati. " +
                        "Eliminare tutti i dati locali disattiva anche l'importazione. Eliminare una copia locale non elimina " +
                        "l'originale da Health Connect o dall'app di origine. Eliminare i dati sanitari locali elimina " +
                        "anche i risultati salvati dei test VO2 max.",
                    "Garmin Connect e altre app di origine possono utilizzare i propri servizi cloud prima di scrivere in " +
                        "Health Connect. A tale processo si applicano le loro informative. OpenTraining+ non richiede un " +
                        "account Garmin e non accede al suo cloud.",
                ),
            )
        else ->
            PolicySection(
                "health",
                "Health Connect and wearables",
                listOf(
                    "With your permission, OpenTraining+ reads exercise sessions, distance, heart rate, active calories and steps " +
                        "from Health Connect. It automatically imports completed activities when you open the app or tap " +
                        "refresh. It does not read health data in the background or write to Health Connect. " +
                        "The training summary also reads steps across the day and selected period, and averages " +
                        "recorded heart rate within workouts.",
                    "Activities and their metrics are stored only on your phone, with the source app's name. " +
                        "You can create and review a summary image or video with available metrics and their source, then choose " +
                        "to save it or share it with another app. Nothing is sent automatically. Once shared, the receiving " +
                        "app's policy applies. We do not upload this data or include it in data exports or AI prompts. " +
                        "Confirmed 12-minute running tests can produce a local predicted VO2 max and test history; " +
                        "this is a fitness estimate, not a medical measurement.",
                    "You can manage permissions in Health Connect, disconnect the integration or delete imported data. " +
                        "Delete all local data also disables importing. Deleting a local copy does not delete the original " +
                        "from Health Connect or its source app. Deleting local health data also deletes saved VO2 test results.",
                    "Garmin Connect and other source apps may use their own cloud services before writing to Health Connect. " +
                        "Their policies apply to that process. OpenTraining+ does not require a Garmin account or access " +
                        "Garmin's cloud.",
                ),
            )
    }
