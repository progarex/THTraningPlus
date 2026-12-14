package dev.trainingplus.feature.workouts

/** One expandable entry of the in-app Help & FAQ. Content describes the offline app only. */
internal data class HelpEntry(
    val id: String,
    val title: String,
    val summary: String,
    val points: List<String>,
)

internal data class HelpContent(
    val features: List<HelpEntry>,
    val questions: List<HelpEntry>,
)

internal fun HelpEntry.matches(query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter(String::isNotBlank)
    if (words.isEmpty()) return true
    val haystack = (listOf(title, summary) + points).joinToString(" ").lowercase()
    return words.all(haystack::contains)
}

@Suppress("LongMethod")
internal fun helpContent(spanish: Boolean): HelpContent {
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)

    val features =
        listOf(
            HelpEntry(
                "home",
                t("Home", "Inicio"),
                t(
                    "Your starting point: log, find or track a workout and see your recent training.",
                    "Tu punto de partida: registra, busca o sigue un entrenamiento y revisa tu actividad reciente.",
                ),
                listOf(
                    t(
                        "Track live, Quick Journal and Find workout open the main sections. Quick Journal logs today's " +
                            "sets, supersets and workouts as one result.",
                        "Seguir en vivo, Diario rápido y Buscar entrenamiento abren las secciones principales. Diario rápido " +
                            "registra las series, superseries y WODs de hoy como un solo resultado.",
                    ),
                    t(
                        "More opens extra tools: New workout, Scan workout, Record competition video and Workout timer.",
                        "Más abre herramientas extra: Nuevo entrenamiento, Escanear entrenamiento, Grabar vídeo de competición y " +
                            "Temporizador.",
                    ),
                    t(
                        "Your week shows sessions, time, distance and calories in a grid. Switch between the last 7, 30 or 90 days.",
                        "Tu semana muestra sesiones, tiempo, distancia y calorías en cuadrícula. Cambia entre los últimos 7, 30 o 90 días.",
                    ),
                    t(
                        "Tap the distance figure to see it split by activity.",
                        "Toca la distancia para verla separada por actividad.",
                    ),
                ),
            ),
            HelpEntry(
                "library",
                t("Workout library", "Biblioteca de entrenamientos"),
                t(
                    "Hundreds of ready-made sessions and movements stored on your phone.",
                    "Cientos de sesiones y movimientos listos, guardados en tu teléfono.",
                ),
                listOf(
                    t(
                        "Includes CrossFit, Hyrox, bodybuilding, calisthenics, running and cycling sessions, most with warm-ups.",
                        "Incluye sesiones de CrossFit, Hyrox, culturismo, calistenia, running y ciclismo, la mayoría con calentamiento.",
                    ),
                    t(
                        "Search by name or movement. The filters panel narrows by score type, duration and equipment.",
                        "Busca por nombre o movimiento. El panel de filtros acota por tipo de marca, duración y material.",
                    ),
                    t(
                        "Sort by name, most recent or most logged from the same filters panel.",
                        "Ordena por nombre, más reciente o más registrado desde el mismo panel de filtros.",
                    ),
                    t(
                        "Open a workout to see its prescription and the muscle groups it trains, then log it, track it or record it.",
                        "Abre un entrenamiento para ver la prescripción y los grupos musculares " +
                            "que trabaja; luego regístralo, síguelo o grábalo.",
                    ),
                ),
            ),
            HelpEntry(
                "builder",
                t("Create your own workout", "Crea tu propio entrenamiento"),
                t(
                    "Build any session from the local movement library.",
                    "Construye cualquier sesión con la biblioteca local de movimientos.",
                ),
                listOf(
                    t(
                        "Formats: For time, AMRAP, EMOM, Intervals, Tabata, Strength, Max reps, Death by and Endurance.",
                        "Formatos: Por tiempo, AMRAP, EMOM, Intervalos, Tabata, Fuerza, Máx. repeticiones, Death by y Resistencia.",
                    ),
                    t(
                        "Add several blocks per session (for example warm-up, strength and conditioning).",
                        "Añade varios bloques por sesión (por ejemplo calentamiento, fuerza y acondicionamiento).",
                    ),
                    t(
                        "Each movement can have reps, load, distance, calories or time, " +
                            "plus rounds, time caps and rep schemes like 21-15-9.",
                        "Cada movimiento admite repeticiones, carga, distancia, calorías o " +
                            "tiempo, además de rondas, tiempo límite y esquemas como 21-15-9.",
                    ),
                    t(
                        "Saved workouts appear in the library next to the built-in ones.",
                        "Los entrenamientos guardados aparecen en la biblioteca junto a los incluidos.",
                    ),
                ),
            ),
            HelpEntry(
                "logging",
                t("Logging results", "Registrar resultados"),
                t(
                    "Save your score for any workout; results feed Results and Personal bests.",
                    "Guarda tu marca en cualquier entrenamiento; alimenta Resultados y Mejores marcas.",
                ),
                listOf(
                    t(
                        "Times are always entered and shown as mm:ss or hh:mm:ss (for example 35:10 or 01:09:30).",
                        "Los tiempos se introducen y muestran siempre como mm:ss o hh:mm:ss (por ejemplo 35:10 o 01:09:30).",
                    ),
                    t(
                        "Depending on the format you log time, rounds + reps, reps or the heaviest load.",
                        "Según el formato registras tiempo, rondas + repeticiones, repeticiones o la carga máxima.",
                    ),
                    t(
                        "Loads use your unit (kg or lb). Add notes to remember how it felt.",
                        "Las cargas usan tu unidad (kg o lb). Añade notas para recordar cómo fue.",
                    ),
                    t(
                        "The summary shows every metric in the same grid, including estimated calories when your profile allows it.",
                        "El resumen muestra todas las métricas en la misma cuadrícula, " +
                            "incluidas las calorías estimadas si tu perfil lo permite.",
                    ),
                ),
            ),
            HelpEntry(
                "scan",
                t("Scan a workout", "Escanear un entrenamiento"),
                t(
                    "Take a photo of a whiteboard, screen or TV and turn it into a workout. " +
                        "Text is read on your phone, without internet or AI services.",
                    "Haz una foto de una pizarra, pantalla o TV y conviértela en un entrenamiento. " +
                        "El texto se lee en tu teléfono, sin internet ni servicios de IA.",
                ),
                listOf(
                    t(
                        "You can also paste or type the workout text instead of taking a photo.",
                        "También puedes pegar o escribir el texto en lugar de hacer una foto.",
                    ),
                    t(
                        "Quick log (default): the reviewed text becomes the description. Pick the " +
                            "type (For time, AMRAP or Max lift) and duration, then log your result.",
                        "Registro rápido (por defecto): el texto revisado pasa a la descripción. Elige el " +
                            "tipo (Por tiempo, AMRAP o Carga máx.) y la duración, y registra tu resultado.",
                    ),
                    t(
                        "Build full workout: each line is matched against the movement library " +
                            "and the format is detected (For time, AMRAP, EMOM...).",
                        "Crear entrenamiento completo: cada línea se asocia con la biblioteca " +
                            "de movimientos y se detecta el formato (Por tiempo, AMRAP, EMOM...).",
                    ),
                    t(
                        "Anything that cannot be recognised stays visible for you to complete before saving.",
                        "Lo que no se pueda reconocer queda visible para que lo completes antes de guardar.",
                    ),
                ),
            ),
            HelpEntry(
                "gps",
                t("Live GPS tracking", "Seguimiento GPS en vivo"),
                t(
                    "Record runs, rides and other outdoor sessions with your phone's GPS.",
                    "Graba carreras, salidas en bici y otras sesiones al aire libre con el GPS del teléfono.",
                ),
                listOf(
                    t(
                        "Pick a sport card to start, or repeat one of your previous tracked sessions.",
                        "Elige una tarjeta de deporte para empezar o repite una de tus sesiones anteriores.",
                    ),
                    t(
                        "While tracking, the options panel lets you pause, lock the controls (long-press to unlock) or discard.",
                        "Durante el seguimiento, el panel de opciones permite pausar, bloquear " +
                            "los controles (mantén pulsado para desbloquear) o descartar.",
                    ),
                    t(
                        "The summary shows distance, moving time, speed, positive elevation gain, " +
                            "the route on a map and the average speed for each 1 km split.",
                        "El resumen muestra distancia, tiempo en movimiento, velocidad, desnivel positivo, " +
                            "la ruta en un mapa y la velocidad media de cada parcial de 1 km.",
                    ),
                    t(
                        "Distances under 1 km show whole metres; from 1 km they show kilometres with two decimals (for example 1.55 km).",
                        "Las distancias menores de 1 km se muestran en metros enteros; desde " +
                            "1 km, en kilómetros con dos decimales (por ejemplo 1,55 km).",
                    ),
                    t(
                        "You can rename the activity, change its sport and add notes afterwards.",
                        "Después puedes renombrar la actividad, cambiar el deporte y añadir notas.",
                    ),
                ),
            ),
            HelpEntry(
                "timer",
                t("Workout timer", "Temporizador"),
                t(
                    "A full-screen gym clock. Open it from Home › More.",
                    "Un reloj de box a pantalla completa. Ábrelo desde Inicio › Más.",
                ),
                listOf(
                    t(
                        "Modes: count up (with an optional cap), count down, Tabata, work/rest intervals and EMOM.",
                        "Modos: cuenta adelante (con límite opcional), cuenta atrás, Tabata, intervalos trabajo/descanso y EMOM.",
                    ),
                    t(
                        "Set work time, rest time and rounds; the total workout time is shown before you start.",
                        "Ajusta tiempo de trabajo, descanso y rondas; el tiempo total se muestra antes de empezar.",
                    ),
                    t(
                        "Get-ready countdown: 10 seconds by default, adjustable from 0 to 120 seconds.",
                        "Cuenta atrás de preparación: 10 segundos por defecto, ajustable de 0 a 120 segundos.",
                    ),
                    t(
                        "Sound cues beep in the last seconds and at every change of phase; turn sound off if you prefer.",
                        "Los avisos sonoros pitan en los últimos segundos y en cada cambio de fase; puedes desactivar el sonido.",
                    ),
                    t(
                        "Use the small buttons on screen to pause, stop or close the timer.",
                        "Usa los botones pequeños en pantalla para pausar, detener o cerrar el temporizador.",
                    ),
                ),
            ),
            HelpEntry(
                "competition",
                t("Competition video", "Vídeo de competición"),
                t(
                    "Record a judged-style video with a timer, your name, category and workout name burned into the image.",
                    "Graba un vídeo tipo juez con el temporizador, tu nombre, categoría y nombre del entrenamiento sobre la imagen.",
                ),
                listOf(
                    t(
                        "Type any workout name, or pick one of your saved workouts.",
                        "Escribe cualquier nombre de entrenamiento o elige uno de tus entrenamientos guardados.",
                    ),
                    t(
                        "Use a simple count up or count down, or Configure timer to use every option of " +
                            "the main timer (Tabata, intervals, EMOM, rounds, get-ready countdown, sound).",
                        "Usa una cuenta adelante o atrás simple, o Configurar temporizador para tener todas las opciones " +
                            "del temporizador principal (Tabata, intervalos, EMOM, rondas, cuenta atrás, sonido).",
                    ),
                    t(
                        "The options panel (⋮) sets video quality, silent cues and where the timer appears on the video.",
                        "El panel de opciones (⋮) ajusta la calidad, los avisos en silencio y dónde aparece el temporizador en el vídeo.",
                    ),
                    t(
                        "Start recording switches to a full-screen camera with buttons " +
                            "to start the clock, pause, restart or stop the video.",
                        "Empezar a grabar cambia a la cámara a pantalla completa con botones " +
                            "para iniciar el reloj, pausar, reiniciar o detener el vídeo.",
                    ),
                    t(
                        "Videos are saved on your phone in Movies/TrainingPlus/Competition and can be linked to your logged result.",
                        "Los vídeos se guardan en tu teléfono en Movies/TrainingPlus/Competition y pueden vincularse a tu resultado.",
                    ),
                ),
            ),
            HelpEntry(
                "results",
                t("Results and calendar", "Resultados y calendario"),
                t(
                    "Every logged workout and tracked activity, as a list or a calendar.",
                    "Cada entrenamiento registrado y actividad seguida, en lista o calendario.",
                ),
                listOf(
                    t(
                        "List shows your history newest first; open any result to see its summary, share it or delete it.",
                        "Lista muestra tu historial del más reciente al más antiguo; abre " +
                            "un resultado para ver el resumen, compartirlo o borrarlo.",
                    ),
                    t(
                        "Calendar marks training days; tap a day to see its sessions. Tap the month name to jump to another month or year.",
                        "Calendario marca los días entrenados; toca un día para ver " +
                            "sus sesiones. Toca el mes para saltar a otro mes o año.",
                    ),
                ),
            ),
            HelpEntry(
                "records",
                t("Personal bests", "Mejores marcas"),
                t(
                    "Your records, calculated automatically from your logged results.",
                    "Tus récords, calculados automáticamente a partir de tus resultados.",
                ),
                listOf(
                    t(
                        "Running: 1 km, 1 mile, 5K, 10K, half marathon, marathon, 50K, 100K and your longest distance.",
                        "Running: 1 km, 1 milla, 5K, 10K, media maratón, maratón, 50K, 100K y tu distancia más larga.",
                    ),
                    t(
                        "Olympic lifts: snatch, clean, clean & jerk and jerk, including power, squat, hang, push and split variations.",
                        "Halterofilia: arrancada, cargada, dos tiempos y envión, incluidas variantes power, squat, colgado, push y split.",
                    ),
                    t(
                        "Classic lifts: back, front and overhead squat, deadlift variations, bench press and strict press.",
                        "Levantamientos clásicos: sentadilla trasera, frontal y overhead, " +
                            "variantes de peso muerto, press de banca y press estricto.",
                    ),
                    t(
                        "Hybrid: Hyrox is included, and you can add your own events such as DEKA FIT, DEKA MILE or ATHX.",
                        "Híbrido: Hyrox viene incluido y puedes añadir tus propios eventos como DEKA FIT, DEKA MILE o ATHX.",
                    ),
                ),
            ),
            HelpEntry(
                "share",
                t("Share Studio", "Estudio para compartir"),
                t(
                    "Turn results, including Health Connect imports, into images or videos to share.",
                    "Convierte resultados, incluidas las importaciones de Health Connect, en imágenes o vídeos para compartir.",
                ),
                listOf(
                    t(
                        "Imported health cards include available metrics and their source. " +
                            "Review before sharing; nothing is sent automatically.",
                        "Las tarjetas de salud incluyen las métricas disponibles y su origen. " +
                            "Revísalas antes de compartir; no se envía nada automáticamente.",
                    ),
                    t(
                        "Layouts: Score hero, Breakdown, Splits, Route and overlay styles (Minimal or Stats strip).",
                        "Diseños: Marca destacada, Desglose, Parciales, Ruta y superposiciones (Mínima o Franja de datos).",
                    ),
                    t(
                        "Backgrounds: designed patterns, a photo or video from your phone, a camera shot, or transparent.",
                        "Fondos: patrones diseñados, una foto o vídeo del teléfono, una foto con la cámara o transparente.",
                    ),
                    t(
                        "Adjust text colour, zoom and crop, trim videos and hide privacy zones on GPS routes.",
                        "Ajusta el color del texto, el zoom y el recorte, recorta vídeos y oculta zonas privadas en rutas GPS.",
                    ),
                ),
            ),
            HelpEntry(
                "programs",
                t("Programs", "Programas"),
                t(
                    "Follow a multi-week plan and see today's session on Home.",
                    "Sigue un plan de varias semanas y ve la sesión de hoy en Inicio.",
                ),
                listOf(
                    t(
                        "Browse built-in programs for running, gymnastics, Hyrox, strength and hybrid training, filtered by level.",
                        "Explora programas incluidos de carrera, gimnasia, Hyrox, fuerza y entrenamiento híbrido, filtrados por nivel.",
                    ),
                    t(
                        "Start a program with a start date. The Today card on Home opens the next session; logging it marks it done.",
                        "Empieza un programa con una fecha de inicio. La tarjeta Hoy en " +
                            "Inicio abre la siguiente sesión; al registrarla queda hecha.",
                    ),
                    t(
                        "Skip a session, pause, resume or leave a program at any time. Your results always stay in your history.",
                        "Salta una sesión, pausa, reanuda o deja un programa " +
                            "cuando quieras. Tus resultados siempre quedan en tu historial.",
                    ),
                    t(
                        "Build your own: choose weeks and sessions per week, then fill each slot with a library workout or a rest note.",
                        "Crea el tuyo: elige semanas y sesiones por semana y llena cada hueco con un entrenamiento o una nota de descanso.",
                    ),
                ),
            ),
            HelpEntry(
                "data",
                t("Data & sharing", "Datos y compartir"),
                t(
                    "Back up, restore and share workouts, programs and results as files. Settings › Data & sharing.",
                    "Copia, restaura y comparte entrenamientos, programas y resultados como archivos. Ajustes › Datos y compartir.",
                ),
                listOf(
                    t(
                        "Export full backup saves everything to one .otjson file. " +
                            "Results can also be exported as JSON or CSV for spreadsheets.",
                        "Exportar copia completa guarda todo en un archivo .otjson. Los " +
                            "resultados también se exportan en JSON o CSV para hojas de cálculo.",
                    ),
                    t(
                        "Import from a file, paste text, or open an .otjson file shared from another app. You always see a preview first.",
                        "Importa desde un archivo, pega texto o abre un .otjson " +
                            "compartido desde otra app. Siempre ves una vista previa antes.",
                    ),
                    t(
                        "The preview lists what will be added. For items you already " +
                            "have, choose Skip or Import as copy; results are optional.",
                        "La vista previa muestra lo que se añadirá. Si ya tienes un elemento, " +
                            "elige Omitir o Importar como copia; los resultados son opcionales.",
                    ),
                    t(
                        "Share a single workout from the library or a program from its page.",
                        "Comparte un entrenamiento desde la biblioteca o un programa desde su página.",
                    ),
                ),
            ),
            HelpEntry(
                "ai",
                t("Create with AI", "Crear con IA"),
                t(
                    "Build a ready-made prompt for any AI chat app to design a new workout or program, then import it.",
                    "Crea un prompt listo para cualquier app de chat con IA que diseñe un entrenamiento o programa y luego impórtalo.",
                ),
                listOf(
                    t(
                        "OpenTraining+ has no AI inside and does not use any particular AI. It only prepares the prompt.",
                        "OpenTraining+ no lleva IA ni usa ninguna IA concreta. Solo prepara el prompt.",
                    ),
                    t(
                        "Open it from Settings › Data & sharing › Create with AI, or from Programs.",
                        "Ábrelo desde Ajustes › Datos y compartir › Crear con IA, o desde Programas.",
                    ),
                    t(
                        "Write what you want in \"What do you want to create?\". Your request is added to the prompt.",
                        "Escribe lo que quieres en \"¿Qué quieres crear?\". Tu petición se añade al prompt.",
                    ),
                    t(
                        "Tap Copy AI prompt or Send prompt to an app and paste it into your AI chat as is, without editing.",
                        "Toca Copiar prompt para IA o Enviar prompt a una app y pégalo tal cual en tu chat de IA, sin editarlo.",
                    ),
                    t(
                        "The AI first explains the plan in your language, then adds the workout or program data.",
                        "La IA primero explica el plan en tu idioma y después añade los datos del entrenamiento o programa.",
                    ),
                    t(
                        "Share the reply to OpenTraining+ or tap Paste the AI's reply. The app reads only the data part.",
                        "Comparte la respuesta con OpenTraining+ o toca Pegar la respuesta de la IA. La app solo lee la parte de datos.",
                    ),
                    t(
                        "Optionally include your library names so the AI can reuse workouts you already have.",
                        "Opcionalmente incluye los nombres de tu biblioteca para que la IA reutilice tus entrenamientos.",
                    ),
                    t(
                        "AI content is marked as not reviewed. Check it before training: the app never contacts the AI itself.",
                        "El contenido de IA se marca como no revisado. Revísalo antes de entrenar: la app nunca contacta con la IA.",
                    ),
                ),
            ),
            HelpEntry(
                "appearance",
                t("Appearance and preferences", "Apariencia y preferencias"),
                t(
                    "Make the app look and read the way you like, from Settings.",
                    "Adapta el aspecto y la lectura de la app desde Ajustes.",
                ),
                listOf(
                    t("Mode: dark, light or follow the system.", "Modo: oscuro, claro o según el sistema."),
                    t(
                        "Palette: Signal Orange, Electric Cyan, Volt Lime, Ultraviolet, Rose, Mint, Sky Blue or Amber.",
                        "Paleta: Naranja Señal, Cian Eléctrico, Lima Voltio, Ultravioleta, Rosa, Menta, Azul cielo o Ámbar.",
                    ),
                    t(
                        "Text size: compact, standard or large; it combines with your device font size.",
                        "Tamaño de texto: compacto, estándar o grande; se combina con el tamaño de fuente del dispositivo.",
                    ),
                    t(
                        "Background: contour mesh, velocity lines, topographic pulse, prism grid or plain.",
                        "Fondo: malla de contorno, líneas de velocidad, pulso topográfico, cuadrícula prisma o liso.",
                    ),
                    t(
                        "Unit: kg or lb. Language: English or Spanish. Reset appearance restores the defaults.",
                        "Unidad: kg o lb. Idioma: inglés o español. Restablecer apariencia vuelve a los valores por defecto.",
                    ),
                ),
            ),
            HelpEntry(
                "account",
                t("Local account and your data", "Cuenta local y tus datos"),
                t(
                    "Your profile and training stay on this phone.",
                    "Tu perfil y tus entrenamientos se quedan en este teléfono.",
                ),
                listOf(
                    t(
                        "Local account stores your name and, optionally, birthdate (calendar " +
                            "picker), bodyweight, height and sex for calorie estimates.",
                        "La cuenta local guarda tu nombre y, opcionalmente, fecha de nacimiento " +
                            "(calendario), peso, altura y sexo para estimar calorías.",
                    ),
                    t(
                        "Export data saves all your workouts and results to a JSON file you choose.",
                        "Exportar datos guarda todos tus entrenamientos y resultados en un archivo JSON que elijas.",
                    ),
                    t(
                        "Delete local data erases everything from this phone after asking you to confirm.",
                        "Borrar datos locales elimina todo de este teléfono tras pedirte confirmación.",
                    ),
                ),
            ),
        )

    val questions =
        listOf(
            HelpEntry(
                "faq-offline",
                t("Do I need an internet connection?", "¿Necesito conexión a internet?"),
                t(
                    "No. Workouts, logging, scanning, GPS tracking, the timer, videos and sharing all work offline.",
                    "No. Entrenamientos, registros, escaneo, GPS, temporizador, vídeos y compartir funcionan sin conexión.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-calories",
                t("How are calories calculated?", "¿Cómo se calculan las calorías?"),
                t(
                    "They are estimates from published activity tables, not a measurement.",
                    "Son estimaciones basadas en tablas publicadas de actividad, no una medición.",
                ),
                listOf(
                    t(
                        "Runs use the distance covered and your bodyweight; other workouts use the time spent and the type of effort.",
                        "Las carreras usan la distancia recorrida y tu peso; el resto " +
                            "de entrenamientos usan el tiempo y el tipo de esfuerzo.",
                    ),
                    t(
                        "Add bodyweight, birthdate, height and sex in Local account to get an estimate. " +
                            "Tap the info icon next to the value to see the assumptions.",
                        "Añade peso, fecha de nacimiento, altura y sexo en Cuenta local para obtener " +
                            "una estimación. Toca el icono de información para ver los supuestos.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-quick-pr",
                t(
                    "Why don't quick-log scans count as personal bests?",
                    "¿Por qué los registros rápidos escaneados no cuentan como récords?",
                ),
                t(
                    "Movement names on boards vary a lot, so a quick log only tracks the overall score (time, rounds + reps or max load).",
                    "Los nombres de los movimientos en las pizarras varían mucho, así que el registro " +
                        "rápido solo guarda la marca global (tiempo, rondas + reps o carga máxima).",
                ),
                listOf(
                    t(
                        "Choose Build full workout when scanning if you want each movement matched and counted for records.",
                        "Elige Crear entrenamiento completo al escanear si quieres que cada movimiento se asocie y cuente para récords.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-scan-miss",
                t("The scan missed or misread something", "El escaneo no reconoció o leyó mal algo"),
                t(
                    "Everything is editable before you save.",
                    "Todo se puede editar antes de guardar.",
                ),
                listOf(
                    t(
                        "Fill the photo with the board, avoid glare and keep the phone parallel to it.",
                        "Encuadra bien la pizarra, evita reflejos y mantén el teléfono paralelo a ella.",
                    ),
                    t(
                        "Correct the text, the type or any unresolved movement; nothing is saved until you confirm.",
                        "Corrige el texto, el tipo o cualquier movimiento sin resolver; no se guarda nada hasta que confirmes.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-gps-distance",
                t("Why can't I change the distance of a GPS activity?", "¿Por qué no puedo cambiar la distancia de una actividad GPS?"),
                t(
                    "The distance comes from the recorded route, so it stays read-only to keep your records and splits honest.",
                    "La distancia viene de la ruta grabada, así que es de solo lectura para que récords y parciales sean fiables.",
                ),
                listOf(
                    t(
                        "You can still edit the name, sport and notes.",
                        "Puedes editar el nombre, el deporte y las notas.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-gps-accuracy",
                t("Tips for accurate GPS tracking", "Consejos para un GPS preciso"),
                t(
                    "Wait for a good signal before starting and allow precise location.",
                    "Espera una buena señal antes de empezar y permite la ubicación precisa.",
                ),
                listOf(
                    t(
                        "Allow notifications so tracking keeps running with the screen off.",
                        "Permite las notificaciones para que el seguimiento continúe con la pantalla apagada.",
                    ),
                    t(
                        "Battery savers can stop tracking; exclude the app from battery optimisation if routes have gaps.",
                        "El ahorro de batería puede detener el seguimiento; excluye la app de la optimización si la ruta tiene huecos.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-countdown",
                t("Can I change the countdown before the clock starts?", "¿Puedo cambiar la cuenta atrás antes de empezar?"),
                t(
                    "Yes. In the timer, and in Configure timer when recording, set the get-ready countdown from 0 to 120 seconds.",
                    "Sí. En el temporizador, y en Configurar temporizador al grabar, ajusta la cuenta atrás de 0 a 120 segundos.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-video-location",
                t("Where are my competition videos?", "¿Dónde están mis vídeos de competición?"),
                t(
                    "In your phone's gallery, in the Movies/TrainingPlus/Competition folder.",
                    "En la galería del teléfono, en la carpeta Movies/TrainingPlus/Competition.",
                ),
                listOf(
                    t(
                        "Deleting app data does not delete videos already saved to the gallery.",
                        "Borrar los datos de la app no elimina los vídeos ya guardados en la galería.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-video-start",
                t("Recording won't start", "La grabación no empieza"),
                t(
                    "Make sure camera and microphone permissions are allowed and that the workout name and category are filled in.",
                    "Comprueba que los permisos de cámara y micrófono estén permitidos y que el nombre y la categoría estén completos.",
                ),
                listOf(
                    t(
                        "If you denied a permission, allow it again in Android Settings › Apps › OpenTraining+ › Permissions.",
                        "Si denegaste un permiso, vuelve a permitirlo en Ajustes de Android › Aplicaciones › OpenTraining+ › Permisos.",
                    ),
                    t(
                        "Free some storage space; long videos need several hundred megabytes.",
                        "Libera espacio; los vídeos largos necesitan varios cientos de megabytes.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-hybrid",
                t("How do I add events like DEKA or ATHX?", "¿Cómo añado eventos como DEKA o ATHX?"),
                t(
                    "Go to Results › Personal bests › Hybrid and add an event. Then log your race or simulation finish times on it.",
                    "Ve a Resultados › Mejores marcas › Híbrido y añade un evento. Después registra tus tiempos de carrera o simulación.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-time-format",
                t("How do I enter times?", "¿Cómo introduzco los tiempos?"),
                t(
                    "Type the digits only: they fill from the right as mm:ss, and hours appear when needed (for example 01:09:30).",
                    "Escribe solo los dígitos: se rellenan desde la derecha como mm:ss " +
                        "y las horas aparecen cuando hacen falta (por ejemplo 01:09:30).",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-backup",
                t("How do I back up my training?", "¿Cómo hago una copia de mis entrenamientos?"),
                t(
                    "Settings › Data & sharing › Export full backup saves one .otjson file. Keep it somewhere safe.",
                    "Ajustes › Datos y compartir › Exportar copia completa guarda un archivo .otjson. Guárdalo en un lugar seguro.",
                ),
                listOf(
                    t(
                        "To restore on a new phone, use Import from a file and turn on Include results in the preview.",
                        "Para restaurar en otro teléfono, usa Importar desde un archivo y activa Incluir resultados en la vista previa.",
                    ),
                    t(
                        "Photos and videos are not inside the export; they stay in your gallery.",
                        "Las fotos y vídeos no se incluyen en la exportación; quedan en tu galería.",
                    ),
                ),
            ),
            HelpEntry(
                "faq-undo-import",
                t("I imported something by mistake. Can I undo it?", "Importé algo por error. ¿Puedo deshacerlo?"),
                t(
                    "Yes. Data & sharing shows Undo last import for 24 hours after an import.",
                    "Sí. Datos y compartir muestra Deshacer última importación durante 24 horas.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-ai-create",
                t("How do I create a new workout or program with AI?", "¿Cómo creo un entrenamiento o programa nuevo con IA?"),
                t(
                    "Settings › Data & sharing › Create with AI. Describe what you want, copy or send the prompt, paste it " +
                        "into any AI chat app as is, then share or paste the reply back. You review it before anything is saved.",
                    "Ajustes › Datos y compartir › Crear con IA. Describe lo que quieres, copia o envía el prompt, pégalo " +
                        "tal cual en cualquier app de chat con IA y comparte o pega la respuesta. La revisas antes de guardar nada.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-ai-which",
                t("Which AI does the app use?", "¿Qué IA usa la app?"),
                t(
                    "None. The app does not include or connect to any AI. You choose the AI chat app; the prompt works with any of them.",
                    "Ninguna. La app no incluye ni se conecta a ninguna IA. Tú eliges la app de chat; el prompt funciona con cualquiera.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-ai-safe",
                t("Can an AI change my training data?", "¿Puede una IA cambiar mis datos?"),
                t(
                    "No. Nothing is saved until you review the preview and tap Import, and AI content is marked as not reviewed.",
                    "No. Nada se guarda hasta que revisas la vista previa y " +
                        "tocas Importar, y el contenido de IA se marca como no revisado.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-look",
                t("How do I change colours or text size?", "¿Cómo cambio los colores o el tamaño del texto?"),
                t(
                    "Settings › Appearance: choose mode, palette, text size and background. Changes apply immediately.",
                    "Ajustes › Apariencia: elige modo, paleta, tamaño de texto y fondo. Los cambios se aplican al momento.",
                ),
                emptyList(),
            ),
            HelpEntry(
                "faq-tips",
                t("Is the app free? What are tips?", "¿La app es gratis? ¿Qué son las propinas?"),
                t(
                    "Yes. Every feature is free, with no ads or subscriptions. " +
                        "Tips are an optional way to support the developer.",
                    "Sí. Todas las funciones son gratis, sin anuncios ni suscripciones. " +
                        "Las propinas son una forma opcional de apoyar al desarrollador.",
                ),
                listOf(
                    t(
                        "Open Settings › Support the developer and pick a tip. Prices are shown in your local currency.",
                        "Abre Ajustes › Apoya al desarrollador y elige una propina. Los precios se muestran en tu moneda local.",
                    ),
                    t(
                        "Tips don't unlock anything and you can tip as many times as you like.",
                        "Las propinas no desbloquean nada y puedes dar propina tantas veces como quieras.",
                    ),
                    t(
                        "Google Play handles the payment; the app never sees your payment details. " +
                            "It needs the Play Store and a connection.",
                        "Google Play gestiona el pago; la app nunca ve tus datos de pago. Necesita Play Store y conexión.",
                    ),
                    t(
                        "Pending payments (e.g. cash at a store) finish automatically once Google Play confirms them.",
                        "Los pagos pendientes (p. ej. en efectivo en una tienda) se completan solos cuando Google Play los confirma.",
                    ),
                ),
            ),
        )
    return HelpContent(features, questions)
}
