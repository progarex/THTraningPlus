# Sugerencia de Rutina

Fecha: 15 de noviembre de 2026.
Entrega: funcionalidad Android local y APK de pruebas. **No publicar release.**

> **Actualización posterior:** se retiraron las funciones de vídeo biomecánico
> y velocidad/potencia. Sugerencia de Rutina, sus 24 sesiones, seis planes y RM
> siguen disponibles. Las referencias a MediaPipe, modelos y APK optimizados
> de la validación inicial se conservan como evidencia histórica. Para compilar
> la app actual se usa `.\gradlew.bat :app:assembleDebug`; ya no se usa
> `minifyAnalysisAcceptance` ni se incluyen modelos de pose.

## Ampliación solicitada durante la ejecución

Se incorpora también completar la información de material, ampliar el catálogo
con **24 sesiones originales** y añadir **6 planes orientativos de cuatro semanas**.
El asistente podrá recomendar sesiones del nuevo catálogo cuando coincidan
estrictamente, además de producir sus dos alternativas parametrizadas.

- Referencias adicionales: [ACE Exercise Library](https://www.acefitness.org/resources/everyone/exercise-library/)
  permite contrastar material de sentadillas, flexiones, dominadas, movilidad y
  aparatos; se reutilizan también los enlaces específicos NASM/ExRx ya registrados
  en los perfiles musculares del repositorio. [ACSM 2026](https://www.acsm.org/resistance-training-guidelines-update-2026/)
  y [OMS](https://www.who.int/initiatives/behealthy/physical-activity) respaldan la
  diversidad de material y la regularidad, no una prescripción individual ni
  la validación de estas sesiones. ACSM se pudo consultar mediante resultados
  de búsqueda; su página devuelve 403 en la descarga directa.
- Registrar requisitos por ID estable: peso corporal no equivale a «sin material»
  cuando hay barra, anillas, banco, cajón, pared, rack u otros soportes.
  Reutilizar `GymMovements.equipment`, pero no confundir implemento principal
  con inventario completo. Los casos no resueltos quedan parciales/desconocidos,
  nunca se convierten por defecto en rutinas sin material.
- El perfil de rutina agrega la unión de requisitos de **todos** sus bloques,
  calentamiento incluido. Conserva número de movimientos desconocidos, grupos
  musculares, procedencia y certeza de tiempo/intensidad; no inventar esfuerzo
  personal desde el nombre de una rutina.
- Habilitar filtros informativos de material en la biblioteca y mostrar
  requisitos en el detalle. «Requiere mancuernas» no significa que no requiera
  también banco: se explicará en pantalla.
- Las 24 sesiones nuevas cubren cardio interior/exterior, gimnasio, calistenia y
  mixto. Sus metadatos de objetivo, lugar, foco, equipo, tiempo e intensidad
  se declaran de forma completa junto a las plantillas.
- Los seis planes contienen tres sesiones semanales con días de descanso
  intercalados, referencias válidas y estado **pendiente de revisión profesional**.
  Son propuestas originales: no copias de planes comerciales ni garantía de
  cumplir por sí solos todo el volumen semanal recomendado por la OMS.
- Actualizar versiones de seed aditivo sin sobrescribir entrenamientos
  existentes, entradas ocultas, inscripciones o sesiones completadas.
- Ampliar pruebas con cobertura material, soportes auxiliares, rutina
  desconocida, filtros reales, 24 IDs nuevos y seis planes con referencias
  válidas. Documentar cobertura obtenida y excepciones, sin presentarlas como
  verificaciones individuales de laboratorio.

## 1. Objetivo y límites

Responder «¿qué puedo entrenar hoy?» mediante pocas preguntas y obtener hasta
tres propuestas comprensibles y realizables con el tiempo, entorno y
equipo declarados. Acceso desde Inicio → Más herramientas → Sugerencia de Rutina.

No es un plan médico, un entrenador adaptativo validado ni una programación
semanal. No utiliza datos de salud, peso, edad, frecuencia cardiaca, GPS,
historial, RM, biomecánica o cuentas para inferir capacidad o recuperación.
No requiere red, IA remota, wearables, nuevas dependencias o permisos.

## 2. Investigación contrastada

| Referente | Funcionalidad verificada | Decisión de producto |
| --- | --- | --- |
| [Nike Training Club](https://www.nike.com/hr/ntc-app?lang=en) | Sesiones de distintas duraciones, fuerza/cardio, grupos corporales y material o peso corporal | Empezar por objetivo y limitar opciones a las relevantes |
| [Fitbod My Plan](https://help.fitbod.me/hc/en-us/articles/34336407191191-My-Plan) | Objetivo, equipo disponible, ubicación, duración y divisiones upper/lower/full body; modo sin material | Preguntar equipo concreto; no equiparar indoor con gimnasio totalmente equipado |
| [Freeletics Adapt Session](https://help.freeletics.com/hc/en-us/articles/360003933780-Adapt-your-Bodyweight-training-session) | Adaptar tiempo, material, espacio, carrera, ruido y dificultad; generar alternativa | Añadir «Evitar saltos y carrera» como opción sencilla activada inicialmente y permitir revisar respuestas |
| [CDC: intensidad](https://www.cdc.gov/physical-activity-basics/measuring/index.html) | Esfuerzo relativo 0–10 y prueba del habla; moderado ≈5–6, vigoroso ≈7–8 | Usar suave, moderada y exigente controlada; no confundir intensidad con experiencia o esfuerzo máximo |
| [NN/g: divulgación progresiva](https://www.nngroup.com/articles/progressive-disclosure/) | Opciones esenciales primero, detalles cuando se necesitan | Una pregunta por pantalla, progreso, atrás y resultados breves antes del desglose |

Se toman patrones de interacción e información pública, **no rutinas, marcas,
vídeos, textos comerciales ni algoritmos propietarios**. A diferencia del
adaptador online de Freeletics, esta versión funciona íntegramente offline.

## 3. Hallazgos del repositorio

- La app ya dispone de Kotlin/Compose, biblioteca local, movimientos traducidos,
  bloques temporizados, registro de resultados y guardado de rutinas personales.
- Al comenzar, los filtros existentes declaraban desconocido el material; no había información
  completa y fiable de equipamiento/intensidad/localización para todos los WOD.
  No clasificar automáticamente rutinas por coincidencias de palabras.
- Reutilizar `CatalogMovement`, `LibraryWorkout`, `WorkoutBlock`,
  `TrackingRules.validateCustom`, `LibraryViewModel.saveCustom` y `beginLog`.
  No cambiar el seed canónico, sus marcadores, tablas o migraciones.
- Las funciones anteriores y sus controles de publicación quedan intactos.

## 4. Árbol de preguntas

Sin texto libre, casillas de confirmación repetidas ni formularios extensos.

1. **¿Qué quieres entrenar?** Cardio / Fuerza / Mixto.
2. **¿Qué zona?**, solo Fuerza/Mixto: tren superior / tren inferior / cuerpo
   completo. Mixto combina ese foco de fuerza con cardio.
3. **¿Dónde?** Interior / Exterior. Exterior de fuerza usa calistenia;
   interior permite peso corporal, mancuernas o máquinas de gimnasio.
4. **¿Qué tienes disponible?**, opciones válidas para las respuestas anteriores:
   - Cardio interior: sin material / bicicleta estática / remo / cinta.
   - Cardio exterior: sin material / bicicleta. Bicicleta no se restringe a indoor.
   - Fuerza/Mixto interior: sin material / mancuernas / máquinas de gimnasio.
   - Fuerza/Mixto exterior: sin material / barra de dominadas para superior o
     cuerpo completo; inferior no necesita barra.
   - Mostrar el inventario exacto requerido por cada opción y por los resultados.
     Mancuernas no presupone banco; barra no presupone anillas ni paralelas.
5. **¿Cuánto tiempo total tienes?** 15 / 20 / 30 / 45 / 60 minutos.
   Incluye calentamiento, trabajo, descansos y vuelta a la calma.
6. **¿Qué intensidad buscas?** Suave / Moderada / Exigente controlada,
   con una explicación del esfuerzo. Opción «Evitar saltos y carrera» por
   defecto; no significa adaptación para lesiones ni ausencia de impacto articular.
7. **Resultados:** hasta tres propuestas, posibilidad de volver y cambiar
   cualquier respuesta o empezar de nuevo. Se priorizan sesiones visibles del
   catálogo compatibles y se añaden alternativas originales parametrizadas.

Cambiar objetivo, zona o entorno limpia el equipo incompatible y las respuestas
dependientes cuando corresponda. Nunca conservar una máquina interior al pasar
a exterior, saltarse una pregunta sin respuesta o usar un foco oculto en cardio.
Atrás del sistema primero recorre preguntas, después vuelve a Inicio.

## 5. Motor de sugerencias

### 5.1 Contrato

Motor Kotlin puro, versionado y determinista. Entrada: respuestas completas y
movimientos realmente disponibles. El generador produce dos sesiones; la UI las
combina con el catálogo compatible, hasta tres opciones:

- identidad estable de plantilla/versión/respuestas y variante;
- tipo, foco, equipo y tiempo total explícitos;
- calentamiento, bloque principal y vuelta a la calma;
- ejercicios existentes y notas claras sobre turnos, descanso e intensidad;
- ninguna carga máxima, porcentaje RM, caloría o recuperación inventada.

Una entrada incompleta o incoherente es un error explícito; si falta un movimiento
necesario, mostrar indisponibilidad en lugar de sustituirlo por otro material.
No relajar restricciones para llenar una lista.

### 5.2 Plantillas originales

- Dos variantes por configuración: turno regular y alternativa con otra
  selección/orden y distribución de trabajo/descanso. En una máquina única,
  la variedad proviene de la estructura temporal, no de inventar otro aparato.
- Cardio: actividad local compatible con el entorno; sin material indoor usa
  marcha/movimientos en el sitio, sin exigir pista o distancia.
- Fuerza: ejercicios controlados, sin pruebas máximas ni habilidades avanzadas
  obligatorias. Peso corporal superior sin barra tiene limitaciones de tirón:
  indicarlo, no afirmar una sesión equilibrada de espalda completa.
- Mixto: alterna cardio sin máquina adicional y fuerza de la zona elegida.
  Una selección de mancuernas no autoriza a añadir bicicleta o remo.
- Todos los bloques tienen presupuesto explícito: para 15/20 min,
  3 min de calentamiento y 2 min de vuelta a la calma; para 30/45/60,
  5 + 5 min. El resto es trabajo principal con descansos incluidos.
- Usar bloques EMOM de finalización: un ejercicio por minuto en rotación;
  trabajar solo el tiempo indicado y descansar el resto. «EMOM» se explica
  en lenguaje común. La duración es programada, no una garantía de ejecución.
  Intensidad cambia el esfuerzo y densidad, no obliga a terminar más repeticiones.
- Sin saltos/carrera excluye expresamente esos movimientos. No asumir que una
  rutina «suave» es apta para una lesión, embarazo o condición médica.

### 5.3 Seguridad y honestidad

Calentar progresivamente, ajustar amplitud/carga a lo dominado y mantener técnica
controlada. Fuerza no prescribe kg ni sexo Rx; parar antes del fallo técnico.
«Exigente» no equivale a sprint, 1RM o esfuerzo 10/10. Interrumpir ante dolor,
mareo o malestar y buscar orientación cualificada cuando proceda.
La prueba del habla se explica para cardio, no como una validación de carga
de fuerza. No inferir potencia, calorías, riesgo o aptitud del usuario.

## 6. Experiencia de resultados y acciones

- Encabezado: «Tus sugerencias» y resumen editable de lo elegido.
- Cada tarjeta: nombre corto, minutos totales, entorno/equipo, explicación de
  por qué encaja y botón para ver la rutina completa.
- Detalle: tres bloques, movimientos traducidos, instrucciones y tiempos de
  trabajo/descanso. Advertencia breve de orientación general, no pantalla de texto.
- **Guardar en mi biblioteca**: persistencia solamente tras pulsar el botón,
  usando el mecanismo existente de rutinas personales; sin duplicados al
  pulsar de nuevo o recrear la pantalla.
- **Registrar resultado**: abre el formulario existente, sin marcar una sesión
  como realizada automáticamente. Salir sin guardar no crea resultados.
- Las preguntas sobreviven a giro/recreación como borrador transitorio; no
  crear historiales, perfiles de salud ni una segunda base de datos.
- EN/ES/CA/IT; botones accesibles, selección anunciada y texto grande sin
  depender del color, sin fila horizontal obligatoria de tarjetas.

## 7. Arquitectura y alcance de cambios

1. Dominio: contratos de respuestas/opciones, motor y plantillas en
   `core/domain`, sin Android ni acceso a red.
2. Feature existente: ViewModel con SavedStateHandle y estado inmutable;
   cálculo fuera del hilo principal, error tipado y reintento explícito.
3. Compose: asistente y detalle en `feature/workouts`, usando componentes
   OpenTraining. Reutilizar nombres de movimientos y acciones del ViewModel raíz.
4. Home: tarjeta con icono vectorial y mismo estilo de las herramientas existentes.
   Fila incompleta mantiene el tamaño de las tarjetas anteriores.
5. Navegación: destino propio sin barra inferior; resultados y respuestas se
   conservan al ir al registro y volver, y se limpian al reiniciar.
6. Sin modificar análisis, RM, GPS, comunidad, cuentas, facturación o permisos.

## 8. Plan de ejecución

| Fase | Entrega | Criterio de salida |
| --- | --- | --- |
| Investigación y contrato | Este documento | Árbol, fuentes, supuestos, límites y pruebas explícitos |
| Motor | Plantillas y reglas puras | Todas las combinaciones válidas respetan material, foco y tiempo |
| Asistente | Preguntas, estado y resultados | No permite avanzar incompleto; atrás y recreación funcionan |
| Integración | Home, guardado y registro | No altera diario/biblioteca sin acción; no duplica guardados |
| Calidad | Pruebas JVM/instrumentadas, ktlint y lint | Casos nuevos pasan; errores reales no se ocultan |
| Entrega | APK debug optimizado | Firma de desarrollo, instalación y recorrido offline comprobados |

## 9. Pruebas y aceptación

### JVM

- Matriz de objetivo, foco, entorno, equipo, 5 duraciones, 3 intensidades,
  dos opciones de impacto y dos variantes.
- Dos salidas diferentes, IDs estables, originales y sin colisiones;
  ningún movimiento desconocido, Rx automático o equipo extra.
- Suma exacta del presupuesto de minutos, con descansos dentro del minuto;
  esquemas aceptados por el validador real y nombres en cuatro idiomas.
- Cardio exterior bicicleta sigue disponible; máquinas interiores no aparecen
  en exterior; foco superior/inferior limita el trabajo principal de fuerza.
- Sin impacto no incluye carrera ni saltos; cambiar respuestas borra equipo
  incompatible; entradas incompletas/no admitidas y catálogo incompleto fallan
  con razón.
- Restauración de borrador, traducciones y correspondencia de textos.

### UI/dispositivo

- Acceso desde Más herramientas y salida por botón y atrás del sistema.
- Cardio exterior bicicleta; cardio interior sin máquinas; fuerza superior
  interior; fuerza inferior exterior; mixto sin material.
- Selección, progreso, atrás/revisión, cambio de rama, recreación y texto grande.
- Dos tarjetas y detalle con movimientos y tiempos; guardar una vez y seguir
  teniendo una sola rutina tras recreación.
- Registrar abre el formulario real; cancelar no registra entrenamiento.
- Modo avión, sin permisos nuevos; APK optimizado instalado y recorrido real.

### Prueba manual del usuario

Revisar si las preguntas se entienden, si el equipo requerido coincide con lo
que tiene, claridad de turnos/descanso, si la duración es práctica y si las
opciones resultan útiles. Probar en teléfono real y fuente grande.
Las duraciones presupuestadas no acreditan validación deportiva individual.
**Publicación pendiente de aprobación manual.**

## 10. Ampliaciones posteriores, no incluidas en esta entrega

- Completar la modalidad de asistencia del único ejercicio con material parcial
  y ampliar los metadatos de tiempo/intensidad de los WOD antiguos, sin inferir
  esfuerzo individual ni duración exacta de una carrera por su nombre.
- Exclusión de ejercicios individuales, favoritas y sustituciones verificadas
  que preserven material, patrón y duración.
- Experiencia declarada, material múltiple y ajustes de espacio/ruido más finos,
  solo si aportan valor sin convertir el asistente en un formulario largo.
- Programación semanal adaptativa y feedback voluntario de dificultad con consentimiento
  explícito; no inferir recuperación o lesiones desde una sesión.

## 11. Implementación, validación y APK entregado

**Estado: implementado; release pendiente de aprobación manual.**

### Contenido y persistencia

- 24 sesiones originales incorporadas mediante el seed aditivo existente,
  manteniendo sin cambios el JSON canónico y el esquema SQLite.
- Seis programas de cuatro semanas, tres sesiones semanales y 12 referencias
  cada uno: cardio interior/exterior, fuerza interior/exterior y mixto
  interior/exterior. Días sugeridos: lunes, miércoles y viernes.
- Marcador de expansión 5 y de programas 3. No se sobrescriben las filas
  anteriores mediante el importador de expansión; el importador de programas
  conserva las fechas de creación y no borra inscripciones/completados.
- 521 movimientos de 522 con requisitos completos. La excepción explícita es
  `assisted_one_arm_pull_up`: su implemento principal se conoce, pero no se
  inventa si la asistencia usa banda, otra mano o un apoyo.
  Los ejercicios nuevos futuros y los movimientos personalizados sin revisión
  no se consideran sin material.
- Un movimiento nuevo, marcha en el sitio, con alias offline en cuatro idiomas.
  Los nombres/instrucciones de sesiones y planes siguen la traducción por
  campo del repositorio y no se aplican sobre textos editados por el usuario.
- Los requisitos completos son una clasificación de ingeniería del material
  declarado y la variante de catálogo, contrastada con las fuentes; no una
  certificación de seguridad de cada aparato ni revisión clínica.

### Evidencia ejecutada

- **23 pruebas JVM**, sin fallos: 20 de dominio y tres de borrador/recursos.
  Incluyen **1.020 combinaciones** válidas y sus dos alternativas
  (**2.040 sesiones generadas**), con tiempo total exacto presupuestado,
  restricciones de material/impacto, esquema registrable, filtros reales de
  duración para las sugerencias guardadas, IDs y errores.
- Validación del catálogo completo y regresiones de búsqueda y traducción:
  no se convierten requisitos desconocidos en «sin material», se cuentan
  bancos/barras/soportes y se conservan las ediciones del usuario.
- **Cinco casos instrumentados distintos**, pasando tras corregir el retorno
  del registro: tres nuevos para bicicleta/recreación/guardado único/registro
  sin resultado ficticio, cambio de rama/fuerza inferior y mixto/planes; dos
  regresiones del Home para navegación y geometría de herramientas.
- ktlint de dominio, base de datos y workouts; `lintDebug` de workouts:
  **0 errores, 17 advertencias**.
- **APK final optimizado con R8, no depurable**, instalado en emulador API 35
  y modo avión: recorrido real de preguntas → dos alternativas → detalle →
  guardar → abrir registro → volver, sin registrar una sesión como realizada.
- Tras detener el proceso se verificó SQLite: 24 rutinas incluidas, seis planes,
  **72 referencias válidas**, rutinas personales guardadas solo mediante acción explícita y
  cero resultados inventados. Se conservó el estado «sin revisión profesional».
- Inspección visual del asistente/resultados y recorrido inicial con fuente
  del sistema al **180 %**, sin superposición de controles.
- Firma de desarrollo verificada; ZIP alineado a 16 KB y modelos Lite/Full/Heavy
  sin compresión, con los SHA-256 aprobados para desarrollo. No se cambian
  las reglas de R8 ni los controles de distribución de MediaPipe.

### Instalador

`apps/android/app/build/outputs/apk/manual/OpenTrainingPlus-1.2.0-sugerencia-rutina-20261115.apk`

- Versión de aplicación 1.2.0, **APK de pruebas**, no release.
- Tamaño: **325.934.142 bytes**, aproximadamente 326 MB.
- SHA-256: `22e96c4b2aba247aa6ffcda897b05c66bd173c1886bdb67a63228f44acffaf98`.
- Firma Android Debug. Puede actualizar el APK de pruebas anterior firmado
  con la misma clave, pero no una instalación con otra firma. No desinstalar
  una app con datos importantes sin revisar antes las opciones de conservación.

Reproducir desde `apps/android`, en PowerShell:

```powershell
.\gradlew.bat :core:domain:test --tests '*RoutineSuggestionsTest' --tests '*ExpansionLibraryTest' --tests '*WorkoutSearchTest' --tests '*ContentLocalizationTest'
.\gradlew.bat :feature:workouts:testDebugUnitTest --tests '*RoutineDraftTest'
.\gradlew.bat :core:domain:ktlintCheck :core:database:ktlintCheck :feature:workouts:ktlintCheck :feature:workouts:lintDebug
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :app:assembleDebug -PminifyAnalysisAcceptance=true
```

La instrumentación se ejecuta con el APK debug normal; el optimizado se
comprueba desde fuera de la aplicación. La prueba en emulador no acredita
adecuación deportiva individual ni sustituye la validación del usuario en su
teléfono. **No se ha publicado una release.**

## 12. Segunda iteración: cardio estructurado, fuerza por %1RM/RPE y metas

Motivo: las rutinas de cardio sugeridas resultaban pobres y la fuerza no
indicaba cómo cargar. Cambios, todos locales y sin servicios externos:

- **Cardio por tipo de esfuerzo.** Fácil: carrera aeróbica continua y fartlek de
  cambios cortos libres. Moderado: bloques de **umbral (threshold)** de varios
  minutos "cómodamente duro" y fartlek con cambios largos. Exigente:
  **intervalos** con tiempos de trabajo y recuperación definidos. Siempre con
  calentamiento y vuelta a la calma; el trabajo real queda dentro de
  [duración − 2, duración + 4] minutos. La intensidad se guía por RPE (1–10) y
  prueba del habla, **sin ritmos ni pulsaciones inventados**.
- **Fuerza por % o RPE.** Back squat, bench press, deadlift y strict press se
  prescriben como series × repeticiones @ % del 1RM (por ejemplo 5 × 5 @ 75 %);
  el resto, por RPE y descanso. El usuario puede escribir su 1RM en los
  resultados y ver la carga redondeada a 2,5 kg; sin 1RM no se convierte nada a
  kilos y no se estima ningún RM automáticamente.
- **Catálogo.** 36 rutinas originales (`rs2-`) y 6 planes de cuatro semanas. El
  motor ofrece dos variantes generadas más las rutinas del catálogo que
  coinciden. Las rutinas genéricas anteriores (`rs-`) se ocultan por migración
  (`ExpansionLibrary.VERSION = 6`, planes `PROGRAMS_VERSION = 4`).
- **Meta semanal simplificada.** Días por semana × minutos activos por día; el
  total semanal se calcula. Las metas guardadas con un total de minutos antiguo
  siguen funcionando. Inicio muestra un aviso con el avance (al día, atrasado o
  cumplido) y toca para abrir la meta; solo dentro de la app, sin
  notificaciones.
- **Metas a largo plazo.** Un movimiento de carga con peso objetivo (p. ej.
  150 kg de back squat) o la carrera más larga con distancia objetivo (p. ej.
  20 km). El progreso sale del mejor registro confirmado o del GPS finalizado.
  Metas de repeticiones o tiempo quedan fuera.

Evidencia ejecutada (emulador Android 16, API 36, sin ventana):

- `:core:domain:test`: **228 pruebas, 0 fallos** (incluye `RoutineSuggestionsTest`,
  `TrainingToolsTest` y `LongTermGoalsTest`).
- `:feature:workouts:testDebugUnitTest` en verde; `ktlintCheck` de
  `core:domain`, `core:database` y `feature:workouts`; `:app:detekt`;
  `:app:lintPreview`.
- UI en dispositivo, **10/10** tanto en `debug` como en `preview`
  (`TrainingToolsUiTest`, `HomeHubUiTest`, `RoutineSuggestionUiTest`): flujo de
  metas con 3 × 45 min, meta de 20 km, aviso en Inicio y 36 rutinas `rs2-`.
  Una primera pasada falló por un diálogo ANR de SystemUI del emulador, ajeno
  a la app; tras descartarlo, las dos variantes pasaron.

### Instalador de esta iteración

`build/OpenTrainingPlus-1.2.0-routines-goals-preview.apk`

- Versión `1.2.0-goals-preview` (versionCode 4), **APK de pruebas**, no release.
- Tamaño: **100.770.520 bytes**.
- SHA-256: `949598BDD817C527FD1066EE098D2EA086F2795BFEEFED823B0225D3FB26BBBA`.
- Firma Android Debug (esquema v2 verificado), alineado a 16 KB; actualiza sobre
  el APK de pruebas anterior firmado con la misma clave y conserva los datos.
- Instalado con `adb install -r` y lanzado con `am start -W` sin cierres.

Límites: sin ritmos ni 1RM inventados, sin prescripción clínica ni garantía de
resultados, sin notificaciones push. **No se ha publicado una release**; queda
a la espera de la validación manual del usuario.

## 13. Semanas anteriores plegadas y release 1.3.0

- En Metas, "Semanas recientes" pasa al final de la pantalla (tras las metas a
  largo plazo) como botón **Ver semanas anteriores** / **Ocultar semanas
  anteriores** (en/es/ca/it). Contenido y cálculo no cambian.
- `TrainingToolsUiTest` comprueba que las semanas no existen hasta pulsar el
  botón y que aparecen después (10/10 en emulador API 36; ktlint y detekt en verde).
- Por petición expresa se preparó la release firmada **1.3.0 (versionCode 5)**;
  evidencia, tamaños y SHA-256 en
  [release-notes-1.3.0.md](releases/release-notes-1.3.0.md). No se subió a
  Google Play ni se hizo push, tag o commit.
