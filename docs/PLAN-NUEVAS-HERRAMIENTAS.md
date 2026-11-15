# OpenTraining+ — nuevas herramientas, auditoría y plan revisado

Fecha: 15 de noviembre de 2026. Entrega local para pruebas; **sin publicar release**.

## 1. Propuestas recuperadas y plan inicial

La numeración corresponde a las propuestas de la investigación anterior, no a
su tabla de prioridades: 1) series reales, 2) objetivos semanales, 3) peso y
medidas, 4) Mi material y sustituciones. No se recuperan los análisis de vídeo.

Objetivo: un diario offline útil para un atleta híbrido avanzado, no simular un
servicio de entrenamiento individualizado ni construir un backend de clientes.

| Herramienta | Recorrido inicial | Resultado |
| --- | --- | --- |
| Fuerza por series | Elegir movimientos, registrar carga/reps, confirmar cada serie | Historial de trabajo realmente realizado |
| Objetivos semanales | Elegir días o minutos y una meta personal | Progreso de esta semana y semanas anteriores |
| Peso y medidas | Fecha, peso y/o cintura | Diario y evolución, sin juicios sobre el cuerpo |
| Mi material | Guardar ubicación/inventario, escoger rutina y alternativa | Rutinas compatibles y copia editable sin alterar el original |

Todas se abren en **Inicio > Más herramientas**; ninguna es obligatoria para
registrar un entrenamiento normal. La calculadora RM sigue sencilla.

Corrección adicional: las tarjetas compartidas no deben insertar Rx/Rx+ ni una
categoría de prescripción en actividades de resistencia/GPS. Una carrera sin
track, registrada a mano, también debe cumplirlo. Un WOD con carrera y ejercicios
de CrossFit no se convierte por ello en una actividad de resistencia independiente.
No se deben borrar palabras escritas por el usuario en títulos o notas.

## 2. Investigación y criterio científico

Fuentes consultadas de nuevo para esta entrega:

1. [Oba et al., JMIR 2023](https://pmc.ncbi.nlm.nih.gov/articles/PMC10690103/):
   4.465 usuarios de apps dentro de una encuesta japonesa de 20.573 personas;
   mediana de dos funciones usadas. Respalda separar herramientas y reducir
   fricción, no un ranking mundial ni una demostración causal de adherencia.
2. [Larsen et al., revisión de autorregulación](https://link.springer.com/article/10.1186/s40798-021-00404-9):
   autorregulación y prescripción estandarizada pueden mejorar fuerza.
   Registrar RIR no equivale a medirlo ni garantiza una progresión superior.
3. [Schumann et al., entrenamiento concurrente](https://researchonline.jcu.edu.au/71546/):
   no se observó un perjuicio global de hipertrofia/fuerza máxima; sí posible
   atenuación de fuerza explosiva, especialmente en la misma sesión.
   No convertir esa media poblacional en una regla automática para cada atleta.
4. [ACSM, modelos de progresión](https://doi.org/10.1249/MSS.0b013e3181915670):
   carga, volumen, descanso y objetivos forman parte de la programación.
   Se conserva como referencia bibliográfica; el acceso directo a PubMed
   devolvió una pantalla de cookies durante esta consulta.
5. [ACE, biblioteca de ejercicios](https://www.acefitness.org/resources/everyone/exercise-library/):
   referencia pública para organizar patrón y material. No se copian textos,
   fotografías o vídeos. Compartir músculos no demuestra equivalencia.
6. [Android, almacenamiento de datos](https://developer.android.com/training/data-storage):
   persistencia privada y explícita, sin nuevos servicios ni permisos amplios.

No hay validación deportiva del catálogo completo ni ensayo con atletas de esta
versión. La auditoría es de producto y código, no certificación clínica, técnica
de los vídeos ni evaluación presencial.

## 3. Auditoría crítica — atleta híbrido avanzado

### Pilar 1: rigurosidad y programación — 5/10 antes de cambios

**A favor:** biblioteca estructurada, programas por semanas, descansos,
temporizadores, resultados inmutables y RPE de sesión. No es solamente un
generador aleatorio: también existe seguimiento de programas.

**Problema principal:** `PerformedScore.LoadSets` almacena cargas, no reps
confirmadas; `PersonalBests.lifts` toma reps de la prescripción. No es lícito
calcular tonelaje realizado a partir de ello. No hay autorregulación de series,
periodización individual ni gestión validada de fatiga/interferencia concurrente.
Los planes generados están marcados como no revisados profesionalmente.

**Cambio exigido:** series realizadas explícitas, RIR opcional, calentamientos
separados y descanso accesible; comparar el mismo movimiento, sin aumentar
cargas automáticamente. Tonelaje externo no equivale a estímulo, calidad,
trabajo mecánico ni volumen efectivo por grupo muscular.

Evidencia: [modelo](../apps/android/core/model/src/main/kotlin/dev/trainingplus/core/model/TrainingLog.kt),
[récords](../apps/android/core/domain/src/main/kotlin/dev/trainingplus/core/domain/PersonalBests.kt),
[registro](../apps/android/feature/workouts/src/main/kotlin/dev/trainingplus/feature/workouts/LoggingScreen.kt).

### Pilar 2: personalización y biomecánica — 5/10

Hay rutinas editables y metadatos de material, incluidos soportes. No hay una
evaluación de lesiones, movilidad, dolor o técnica; «evitar impacto» no es
rehabilitación. La retirada del análisis de vídeo evita vender una precisión
no demostrada, pero no añade supervisión humana.

**Cambio exigido:** inventarios persistentes, alternativas limitadas por patrón
y requisitos completos, confirmación manual y nueva identidad de workout.
No trasladar cargas/RM/récords a una sustitución. Una máquina genérica no prueba
que el gimnasio tenga todas las máquinas: pedir los movimientos de máquina
disponibles. No recomendar una alternativa como segura para una lesión.

Evidencia: [material](../apps/android/core/domain/src/main/kotlin/dev/trainingplus/core/domain/MovementEquipment.kt),
[sugerencias](../apps/android/core/domain/src/main/kotlin/dev/trainingplus/core/domain/RoutineSuggestions.kt).

### Pilar 3: interfaz y experiencia — 6/10

Hay acceso rápido, borradores persistentes, unidades y cuatro idiomas. La pantalla
de registro general expone más parámetros de los deseables para ejecutar series.
No se ha acreditado una biblioteca de vídeos técnicos revisados: no puedo afirmar
que existan demostraciones claras ni que estén libres de errores. Grabación de
competición y OCR no son enseñanza técnica.

**Cambio exigido:** cuatro entradas en Más herramientas, campos mínimos, datos
avanzados opcionales, una acción explícita para completar/omitir y reutilización
sin marcar series automáticamente como realizadas.

### Pilar 4: seguimiento y métricas — 5/10

GPS, récords, calendario, importación Health Connect y estadísticas ya existen.
Faltan series confirmadas, objetivos configurables y un diario corporal específico.
No hay panel funcional para que un entrenador supervise múltiples clientes:
la integración online está desactivada y el backend fue retirado. Compartir un
resultado no equivale a gestionar una cartera de atletas.

**Cambio exigido:** volumen externo verificado, evolución por ejercicio, esfuerzo
opcional, objetivos basados en sesiones hechas y sin duplicar track/resultado.
El RPE de sesión es percepción, no medición de fatiga; no crear un semáforo de
riesgo de lesión. La cintura/peso no diagnostican composición corporal.

### Pilar 5: negocio y fricción — 9/10

El flujo normal es local, sin cuenta obligatoria; el soporte económico es una
propina voluntaria. No se observa bloqueo del núcleo por suscripción ni anuncios
en las pantallas examinadas. No implica que GPS, hardware o servicios opcionales
estén disponibles en todos los dispositivos.

**Cambio exigido:** cero APIs o suscripciones nuevas, ningún dato corporal en
tarjetas públicas/IA, borrado local y errores de almacenamiento visibles.

Evidencia: [guía](APP-GUIDE.md),
[propinas](../apps/android/feature/support/src/main/kotlin/dev/trainingplus/feature/support/TipJarScreen.kt).

### Pilar 6: veredicto

**Pros:** privacidad, coste operativo bajo, multideporte, datos locales,
programas y herramientas útiles, trabajo sin conectividad.

**Contras:** no es plataforma de gestión de clientes; no sustituye programación
individual, revisión técnica, rehabilitación o control validado de fatiga.
Las métricas históricas no permiten reconstruir repeticiones no registradas.

**Sí sirve:** atleta autónomo que sabe entrenar; entrenador presencial que
prescribe y revisa junto al cliente; diario complementario para híbridos.
**No sirve como herramienta única:** entrenador remoto con muchos clientes,
preparación de élite que exige control avanzado de cargas, rehabilitación o
usuarios que necesitan aprender técnica exclusivamente mediante la app.

**Puntuación global actual: 6/10** como apoyo a un híbrido avanzado; **3/10**
como sistema profesional de gestión de clientes. Son juicios editoriales, no una
media de una escala validada. No se asigna una puntuación de eficacia a software
nuevo antes de probarlo con usuarios.

## 4. Plan revisado tras la auditoría

### 1 — Fuerza por series

- Crear una sesión propia con uno o varios movimientos de fuerza.
- Cada serie: carga externa total (barra incluida; suma de mancuernas), reps,
  pendiente/completada/omitida; RIR 0–10 opcional y marca de calentamiento.
- Carga cero representa trabajo sin carga externa, no peso corporal cero.
- Copiar datos previos nunca confirma una serie. Editar una serie la devuelve a
  pendiente. No se convierte una serie omitida en cero reps.
- Descanso configurable visible durante el registro; no exigir notificaciones.
- Guardar en el diario existente con snapshot, fecha, duración opcional y RPE.
  Conservar compatibilidad al leer datos antiguos sin los campos nuevos.
- Mostrar series/reps/tonelaje externos confirmados, excluyendo calentamiento;
  historia comparable por movimiento. Sin recomendaciones automáticas de carga.

### 2 — Objetivos semanales

- Meta de días activos (1–7) y/o minutos realmente registrados, no un plan médico.
- Semana de lunes a domingo en fecha local; resumen de cuatro semanas.
- Un día cuenta una vez; un GPS enlazado cuenta una vez; borradores y planes no
  cuentan. La duración desconocida sigue desconocida y se informa.
- Metas por semana: cambiar esta semana no reescribe las metas de semanas pasadas.
- Descansar no rompe una racha diaria punitiva. Los avisos push, rankings y
  notificaciones automáticas quedan fuera de esta primera entrega.
- **Segunda iteración:** la meta se expresa como días por semana × minutos
  activos por día de entrenamiento y la semana se calcula sola. Inicio muestra
  un aviso (en la app, sin notificaciones) con días y minutos hechos, si va al
  día, atrasado o cumplido. Se añaden metas a largo plazo: un movimiento de
  fuerza con carga objetivo (p. ej. 150 kg de back squat) o la carrera más
  larga (p. ej. 20 km). Ver sección 12 de
  [PLAN-SUGERENCIA-RUTINA.md](PLAN-SUGERENCIA-RUTINA.md).

### 3 — Peso y medidas

- Fecha y al menos peso o cintura; ambos opcionales por separado, valores
  positivos, finitos y unidades visibles. Guardar, corregir por fecha y eliminar.
- Tabla y gráfico local, promedio semanal de registros disponibles; no rellenar
  días faltantes ni interpretar descenso como éxito.
- No alterar perfil actual ni snapshots de entrenamientos. Sin IMC, grasa estimada,
  fotos ni automatismos de calorías. Datos privados excluidos de imagen/IA.

### 4 — Mi material y sustituciones

- Perfiles con nombre, interior/exterior e inventario múltiple, uno activo.
- Máquinas/poleas requieren identificar qué movimientos están disponibles.
- Sugerencia de Rutina reutiliza lugar e inventario activo, pero conserva
  preguntas de objetivo, duración e intensidad. Se comprueba todo el workout,
  incluido calentamiento; material desconocido no equivale a «sin material».
- Desde Mi material seleccionar workout, ver incompatibilidades y alternativas
  de una lista limitada y explícita por patrón; no sustituciones por coincidencia
  de nombres. Confirmar para crear copia sin modificar el original ni récords.
- Se retira la carga prescrita del ejercicio sustituido y el benchmark de la copia.
  El usuario/entrenador debe reajustar carga, reps, técnica y descanso.
- Si no hay alternativa validada en el pequeño catálogo, mostrarlo claramente.
  Calculadora de discos y adaptación clínica quedan fuera de esta entrega.

### Persistencia y arquitectura

Campos aditivos en modelos del diario para series reales. Objetivos, medidas e
inventarios en almacenamiento privado versionado, escritura atómica y validación
al leer/escribir; integrar borrado global. Fallos/corrupción no se sustituyen
silenciosamente por datos vacíos. Exportación explícita de estas herramientas
separada de compartir un workout; no añadirlas a IA ni a Health Connect.

Lógica pura en `core:domain`; pantallas/ViewModel en `feature:workouts`; reglas de
RX en la proyección compartida de imágenes/vídeo. Sin módulos de análisis,
modelos ML, SDK de pago, nuevos permisos ni servidor.

## 5. Criterios de aceptación

1. Las cuatro tarjetas se abren, vuelven y respetan rotación/borradores.
2. Confirmar 60 kg × 8 y 60 kg × 6 produce 840 kg de volumen externo; omitir
   otra serie y un calentamiento no aumenta ese valor. Pendientes impiden guardar.
3. Un registro antiguo conserva sus cargas y no recibe reps inventadas.
4. Metas no cuentan borradores, fechas futuras ni doble GPS; minutos ausentes
   no se presentan como medición cero. Cambio de semana y metas conservadas.
5. Peso/cintura sobreviven reinicio; se rechazan NaN, fechas futuras y ambos vacíos.
6. Perfil sin banco no admite ejercicios que lo requieran; máquinas genéricas
   no habilitan todas las máquinas. Sin material comprobado no hay recomendación.
7. Sustituir crea nueva identidad sin benchmark ni carga heredada; no cambia
   el original. No se proclama equivalencia clínica.
8. Correr, caminar, trail, senderismo y bicicleta sin track tampoco muestran Rx.
   Los WOD CrossFit conservan sus divisiones.
9. Pruebas de dominio/persistencia, compilación y pruebas de dispositivo cuando
   haya emulador disponible. APK con hash, versión y limitaciones documentados.

## 6. Validación manual antes de release

Probar una sesión híbrida real con descanso, segundo plano, teclado y texto
grande; revisar traducciones y accesibilidad; comparar manualmente registros y
tarjetas. Probar actualización conservando datos, permisos denegados y modo avión.
La aprobación del usuario sigue siendo obligatoria para publicar.

La evidencia de ejecución figura abajo. La validación automatizada no sustituye
las pruebas manuales ni una revisión deportiva del catálogo.

## 7. Implementación y límites explícitos

Las cuatro herramientas están implementadas en Android, con tarjetas propias y
textos EN/ES/CA/IT. Se conservaron los cambios anteriores presentes en el árbol
de trabajo; no se hizo commit ni publicación.

- Fuerza usa `WorkoutBlock.recordActualSets`, borradores y resultados aditivos.
  Se conservan estados omitidos y calentamientos, y las exportaciones muestran
  reps realizadas. No se mezcla este trabajo con los PR antiguos basados solo
  en carga. El resumen de fuerza es historial legible, no una nueva puntuación
  fisiológica ni periodización automática.
- Los intercambios que incluyen este formato usan **schema 2** para que una
  app antigua no pierda silenciosamente las reps. Los normales siguen en schema 1.
- Metas por semana, medidas e inventarios usan un JSON privado versionado,
  validado y escrito atómicamente. Borrado global invalida escritores antiguos.
  La exportación explícita no constituye una función de restauración automática.
- Inventario activo evita repetir lugar/material en Sugerencia de Rutina.
  Sustituciones deliberadamente limitadas a familias explícitas, con confirmación.
- RX se filtra en la proyección compartida que alimenta imágenes, previsualización
  y vídeo; el texto libre del usuario no se censura.
- La variante **preview** instala `dev.trainingplus.journal.preview`, con nombre
  **OpenTraining+ Test** y versión `1.2.0-tools-preview` (código 4).
  Es una instalación independiente con firma de depuración: no reemplaza la app
  existente, no copia automáticamente su diario y no es una release de Play.
  Las variantes habituales conservan identidad y numeración de release.

No se añadieron notificaciones programadas, calculadora de discos, fotografías
corporales, vídeos docentes, adaptación clínica ni acceso remoto a clientes:
eran ampliaciones opcionales, no condiciones de este primer alcance. El contador
de descanso necesita que el proceso siga vivo; no se promete alarma exacta en
segundo plano o después de reiniciar el teléfono.

## 8. Evidencia de verificación y APK

| Verificación | Resultado |
| --- | --- |
| Dominio: series, metas/cuerpo/material, reglas, formatter, PR, intercambio e importación | 48 tests aprobados |
| Workouts: repositorio, borrado/escritor obsoleto, deduplicación GPS, borradores y exportación local | 8 tests aprobados |
| Política RX: outdoor manual y conservación de Helen/CrossFit | 2 tests aprobados |
| Navegación, persistencia, series/descanso y sugerencias con inventario | 10 escenarios aprobados en debug y repetidos en preview |
| Proyección real de datos a imagen: cinco actividades outdoor, EN/ES y cada diseño aplicable | 1 test de integración aprobado; PNG generado sin dato de división |
| ktlint de los archivos Kotlin de esta implementación | Aprobado |
| `:app:lintPreview` | 0 errores; informe global con 271 advertencias y 17 informaciones, no una auditoría sin advertencias |
| `:app:assemblePreview` | Aprobado |
| Firma APK v2, identidad, instalación sin `-t` y arranque en Android 16/API 36 | Aprobado |
| Convivencia de paquetes habitual y `.preview` en el emulador de prueba | Aprobado |

Los 58 tests unitarios focalizados cubren también compatibilidad de registros
antiguos, reps reales en texto/JSON y rechazo de futuros schemas no soportados.
En dispositivo se comprobó el ejemplo de fuerza **60 × 8 + 60 × 6 + una serie
omitida = 840 kg·reps externos**, además de recreación de actividad, objetivos,
medidas, inventario persistido y omisión de preguntas de material repetidas.

Las pruebas de interfaz usan los mismos tres test classes
`TrainingToolsUiTest`, `HomeHubUiTest` y `RoutineSuggestionUiTest`.
Para repetirlas sobre preview sin cambiar el build de pruebas habitual, se usó
un init script temporal de Gradle con:

```groovy
gradle.beforeProject { p ->
    if (p.path == ':app') {
        p.plugins.withId('com.android.application') {
            p.extensions.getByName('android').testBuildType = 'preview'
        }
    }
}
```

Desde `apps/android`, ejecutar `gradlew.bat -I <script> :app:connectedPreviewAndroidTest`
con `-Pandroid.testInstrumentationRunnerArguments.class=dev.trainingplus.TrainingToolsUiTest,dev.trainingplus.HomeHubUiTest,dev.trainingplus.RoutineSuggestionUiTest`.
El script solo selecciona la variante instrumentada; no modifica el código.
Tras esas pruebas únicamente se corrigió la descripción documental del schema
empaquetado; se recompiló y se repitieron firma, instalación y arranque.

### Entregable

[Descargar APK de prueba](../build/OpenTrainingPlus-1.2.0-tools-preview.apk)

- **Archivo:** `OpenTrainingPlus-1.2.0-tools-preview.apk`.
- **Versión:** `1.2.0-tools-preview`, código 4.
- **Android mínimo:** 8.0/API 26; target/compile 36.
- **Tamaño:** 101.084.525 bytes (aprox. 96,4 MiB), APK universal.
- **SHA-256:** `E84C0F1887ADFB7411CD8179E5E304663F30BF616039E2C4759F19A06C7C1C09`.
- **Instalación:** OpenTraining+ Test, datos separados de la app habitual.
- **Estado:** no publicado; sin release ni firma de producción.

El APK está en la carpeta local de build, excluida de Git. Se verificó que la
copia entregada y la salida de compilación tienen el mismo SHA-256.
El emulador se ejecutó en modo de solo lectura, sin usar un teléfono personal.

### Pendiente de validación manual del usuario

1. Probar las cuatro tarjetas en Más herramientas y volver sin perder borradores.
2. Entrenar con series variables, calentamiento, omisión y RIR; comprobar legibilidad
   con teclado, kg/lb y tamaño de texto habitual.
3. Guardar una sesión y un track enlazado, comprobar que metas no los duplica.
4. Editar/eliminar una medida y cambiar inventario; revisar sugerencias y la copia
   creada tras sustituir un ejercicio.
5. Exportar imágenes de carrera/bicicleta sin RX y de un WOD CrossFit que lo conserve.
6. Comprobar el consentimiento al exportar datos privados y su borrado local.

**La publicación de release queda bloqueada hasta la validación del usuario.**
