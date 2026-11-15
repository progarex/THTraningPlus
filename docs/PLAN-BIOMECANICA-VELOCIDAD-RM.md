# Plan de producto e implementación: biomecánica, velocidad/potencia y RM

> **Actualización posterior — 15 de noviembre de 2026: análisis de vídeo retirado.**
> Por decisión del usuario se eliminaron biomecánica y velocidad/potencia:
> accesos, pantallas, motores, modelos, MediaPipe/OpenCV y pruebas exclusivas.
> RM y Sugerencia de Rutina permanecen disponibles. Este documento conserva
> el diseño y las pruebas anteriores como archivo histórico, no como una
> especificación vigente ni una instrucción para reconstruir las funciones.
> Los APK y comandos de aceptación de vídeo que aparecen abajo son históricos.
> La app actual se compila con `.\gradlew.bat :app:assembleDebug`, sin modelos
> ni propiedades especiales de análisis. No se publica una release.

### Verificación de la retirada

- Módulo Android, motores de dominio, modelos, SDK auditado local, OpenCV,
  iconos y pruebas exclusivas eliminados. Media3 y CameraX permanecen donde
  los usan grabación de competición, OCR y compartir.
- Los trabajos antiguos se cancelan al cargar la app. Los archivos privados
  anteriores se conservan hasta que el usuario solicite el borrado global;
  esa acción elimina también la carpeta retirada, sin borrar la galería.
- 30 pruebas JVM y siete instrumentadas pasan: ausencia de accesos retirados,
  navegación, RM, rutinas y conservación/borrado explícito de datos antiguos.
  Compilación debug y lint sin errores; se mantienen 17 advertencias de lint.
- APK inspeccionado: sin `.task`, MediaPipe/OpenCV ni clases de los paquetes
  retirados, con firma de desarrollo y alineación de 16 KB verificadas.
- Instalador actual:
  `apps/android/app/build/outputs/apk/manual/OpenTrainingPlus-1.2.0-sin-analisis-video-20261115.apk`
  (**101.392.407 bytes**, aproximadamente 101 MB).
- SHA-256: `b4f5e719baf20348a4f0d87f57b4aa6f969d30424ec5a3b040c0108bcfbedfee`.

El resto del documento describe exclusivamente el estado anterior a la retirada.

## Revisión de usabilidad solicitada: 15 de noviembre de 2026

**Entrega de pruebas manuales; release bloqueada hasta validación del usuario.**
Esta revisión sustituye los límites y formularios anteriores cuando difieren.
No elimina historiales ni modifica el diario, los modelos o la física.

### Investigación y decisiones

- [Android Photo Picker](https://developer.android.com/training/data-storage/shared/photo-picker):
  selección de un vídeo con previsualización del sistema, sin enumerar la
  biblioteca ni pedir permisos generales de almacenamiento. Android puede
  mostrar proveedores remotos: solicitar contenido local y verificar la URI
  antes de abrirla; una fuente remota/no verificable se rechaza sin descargar.
  Copiar solamente el vídeo seleccionado al almacenamiento privado con límites
  de espacio y cancelación; no depender del permiso temporal para WorkManager.
- [CDC Clear Communication Index](https://www.cdc.gov/ccindex/tool/page-1.html):
  un mensaje principal y una acción concreta al principio del informe.
  Usar palabras cotidianas, unidades junto al valor y explicar qué falta cuando
  no se puede medir. No interpretar ausencia como cero ni dar veredictos de
  técnica correcta, lesión o rendimiento.
- [NN/g: divulgación progresiva](https://www.nngroup.com/articles/progressive-disclosure/):
  mostrar lo imprescindible y reservar gráficos, hashes y opciones poco
  frecuentes para detalles voluntarios. No ocultar calibración o hipótesis
  necesarias para obtener magnitudes físicas válidas.
- [LeSuer et al., 1997: comparación de siete ecuaciones](https://doi.org/10.1519/00124278-199711000-00001):
  las predicciones dependen del movimiento y no equivalen a máximos medidos.
  Reutilizar Epley, sin añadir nuevas fórmulas ni promesas de precisión;
  mantener máximo conocido exacto, entradas realizadas de 2–10 repeticiones y
  advertencia específica para movimientos olímpicos. Las tablas son
  orientativas, no una recomendación de intentar el máximo.

### Plan de ejecución

1. **Entrada común de vídeo:** botón «Cargar vídeo», selector nativo de un vídeo;
   cancelar no cambia la pantalla. Rechazar fuentes de más de 30 segundos con
   «El vídeo debe durar como máximo 30 segundos para analizarlo», sin truncarlas.
   Aplicar el límite también a captura y ejecución; conservar informes antiguos.
2. **Biomecánica:** selección de movimiento, vídeo y analizar; no mostrar
   calibración de barra, masa o hipótesis de potencia en el recorrido básico.
   Vista/modelo/recorte y revisión de fases quedan en opciones.
3. **Velocidad/potencia:** mismo acceso al vídeo; mantener visibles los pasos
   imprescindibles (centro real de barra, referencia medida, tramo del movimiento
   y confirmación de tiempo/condiciones). Ocultar radio de tracking y
   diagnósticos, no sustituirlos por supuestos automáticos.
4. **Informes:** resumen antes de configuración; en biomecánica, disponibilidad
   de pose y ángulos del fotograma con explicación breve; en velocidad, medias
   por tramo con m/s y W, signo y explicación sencilla. Las razones de ausencia
   deben ser específicas del modo, sin avisos de barra en biomecánica.
   Gráficos, observaciones detalladas y procedencia se consultan bajo demanda.
5. **RM:** movimiento, máximo conocido o serie máxima realizada, carga y
   repeticiones solo para la serie. Sin fecha, checkboxes, fórmula, incremento,
   barra ni objetivos configurables. El botón Calcular usa los datos que la
   persona declara; no extraer repeticiones prescritas del diario.
   Mostrar dos tablas de dos columnas: 10RM→1RM (10 filas) y 50→100 %
   en pasos de 5 % (11 filas). Una carga por fila, sin inventar discos montables.
   Historial y ayuda siguen disponibles al desplegarlos.
6. **Validación y entrega:** pruebas enfocadas de tablas/errores/restauración,
   URI/localidad/duración y estados de informe, compilación y lint de módulos.
   Generar APK debug optimizado con SDK auditado, modelos sin compresión y
   firma de desarrollo; registrar hash y pruebas realmente ejecutadas.
   No firmar/publicar release ni cambiar los controles de distribución.

### Comprobación manual pendiente

- Cargar y cancelar desde ambos analizadores; probar 29,999 s, 30 s y
  más de 30 s, además de archivo corrupto/proveedor remoto.
- Biomecánica sin configuración de barra; informe sin pose y con pose.
- Velocidad sin calibración/masa y con un levantamiento calibrado;
  no confundir bajada negativa con un error ni desconocido con cero.
- RM conocido de 100 kg: 1RM = 100 kg, 10RM = 75 kg; 50 % = 50 kg,
  55 % = 55 kg y 100 % = 100 kg. Serie de 100 kg × 5:
  e1RM ≈ 116,7 kg. Contar 10 y 11 filas; probar 0, 11 y decimales en reps.
- Texto grande, giro, cierre/reapertura, modo avión y vídeo real en teléfono.
  La aceptación instrumental y la publicación siguen pendientes.

### Ejecución y APK de esta revisión

Implementado el plan anterior, con recursos EN/ES/CA/IT y sin borrar cambios o
historiales previos. La calibración reúne sus cuatro condiciones explícitas en
una sola confirmación conjunta; no las presupone. La duración se valida antes
de copiar y de nuevo al inspeccionar la copia privada, incluyendo pistas que
puedan prolongar el archivo. Los informes antiguos siguen disponibles.

Validación realizada:

- **47 pruebas JVM enfocadas**, sin fallos: 32 de análisis y 15 de RM,
  incluyendo tablas completas y ordenadas, fuente real/restauración de borrador
  anterior, privacidad, traducciones, URI local y límite exacto de
  30 000 000 µs; 30 000 001 µs se rechaza.
- **8 casos instrumentados distintos en debug**, corregidos y repetidos cuando
  fue necesario: RM mínimo/tablas/errores; guardado, recreación y borrado global;
  selector nativo/recorte/preview; aceptación de fuente real de 30 s;
  rechazo de fuente superior a 30 s sin copia privada; cancelación desde ambos
  analizadores; opciones de cámara/grabación/modelo; selección persistida
  Lite/Full con inferencia e informe. Emulador API 35 en modo avión.
- `ktlint` de los dos módulos y `lintDebug` sin errores
  (lint informa 9 advertencias en análisis y 15 en workouts).
- **APK final optimizado con R8**, no depurable, probado desde la UI externa
  sin APIs ni reglas de conservación especiales para pruebas:
  selector nativo → Heavy → informe, 8 PTS irregulares originales y
  **33 landmarks por frame**, sin fallo Pose y con informe privado de la
  revisión correspondiente. RM conocido de 100 kg conserva 100 kg y muestra
  10RM de 75 kg. Revisión visual adicional para acortar el informe y mostrar
  los ángulos en grados enteros, sin cambiar las mediciones archivadas.
- Los tres modelos del APK coinciden en tamaño y SHA-256 con el inventario
  aprobado para desarrollo y están **sin compresión**. JNI coincide con los
  AAR auditados. Verificadas firma Android Debug v2 y alineación ZIP de 16 KB.
  La fotografía de las pruebas no se incluye en el APK principal.

Instalador: `apps/android/app/build/outputs/apk/manual/OpenTrainingPlus-1.2.0-usabilidad-20261115.apk`

- Versión de aplicación: **1.2.0**; APK de pruebas optimizado, no release.
- Tamaño: **325 845 946 bytes** (aproximadamente 326 MB).
- SHA-256: `444854bd2642c86b181ae306426b967b4d0946b77419aeb609c53bd5d4274936`.
- Firma de desarrollo: puede no actualizar una instalación firmada con otra
  clave. No desinstalar una app con datos importantes sin comprobar antes
  las opciones de conservación; los análisis privados no forman parte del
  backup/exportación del diario.

Reproducción desde `apps/android`:

```powershell
.\gradlew.bat :feature:analysis:testDebugUnitTest :feature:workouts:testDebugUnitTest --tests '*Rm*Test' --tests '*Analysis*Test'
.\gradlew.bat :feature:analysis:ktlintCheck :feature:workouts:ktlintCheck :feature:analysis:lintDebug :feature:workouts:lintDebug
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
.\gradlew.bat :app:assembleDebug -PminifyAnalysisAcceptance=true
```

La instrumentación se ejecuta con el APK debug normal; el optimizado se
comprueba externamente por su incompatibilidad con dependencias compartidas de
AndroidJUnitRunner. No se han cambiado permisos o integraciones ajenos a estas
herramientas, ni actualizado librerías, ni abierto las puertas de distribución.
**Release en espera de validación manual del usuario.** Estas pruebas no
demuestran precisión biomecánica ni rendimiento sostenido en teléfonos físicos.

Fecha de investigación: **14 de noviembre de 2026**.
Estado: **tres herramientas experimentales implementadas y verificadas en desarrollo; publicación pendiente de validación física**.
Revisión: **autocontención exclusivamente de las tres nuevas funcionalidades**.
La implementación añade un módulo Android de análisis, motores Kotlin y accesos
en «Más herramientas». Se han verificado inferencia Pose real, licencias de los
tres modelos y ejecución optimizada. Esto no acredita precisión instrumental,
rendimiento sostenido en teléfonos físicos ni aprobación de publicación.

### Estado de implementación

- Tres tarjetas e iconos propios reutilizan el componente visual de las
  herramientas existentes, con navegación independiente y traducciones.
- RM dispone de fórmulas, formulario, tablas y almacenamiento privado; el motor
  biomecánico dispone de pruebas sintéticas de ángulos, filtros y magnitudes.
- El módulo de video comparte decodificación, tracking y almacenamiento local.
  Un motor Pose ausente debe mostrarse como **no disponible**, nunca como un
  análisis correcto ni como una razón para descargar modelos en ejecución.
- La integración nativa sin telemetría y la aprobación de los assets se controlan
  en el paquete MediaPipe local (`apps/android/vendor/mediapipe/`, eliminado).
  No sustituir estos controles por el AAR publicado con logging remoto.
- El SDK auditado se habilita en las compilaciones normales de desarrollo.
  Heavy es el modelo predeterminado para nuevos análisis y para la guía de
  cámara opcional; Lite y Full siguen disponibles mediante selección explícita.
  No se reescriben las elecciones de análisis anteriores.
- Los nuevos historiales se aíslan en `noBackupFilesDir`, no en las tablas del
  diario exportable. El borrado global debe cancelar trabajos antes de eliminar
  estos datos. Se preservan las integraciones existentes.

Las fases y criterios de aceptación siguientes siguen siendo la referencia:
una prueba sintética no sustituye la validación con video real e instrumentos.

### Evidencia de validación de esta implementación

- Compilación debug normal y optimizada, compilación `minifyReleaseWithR8`,
  lint/Detekt de la app y ktlint de análisis/workouts, sin errores.
- **312 pruebas JVM**: 264 de dominio, 18 de RM y 30 de análisis; sin fallos
  ni omisiones. Otras **35 pruebas** verifican herramientas/auditoría del SDK.
- **24 casos instrumentados distintos** con el SDK completo y Heavy:
  12 de navegación/RM/pipelines en API 35 con páginas de 16 KB; 9 de
  almacenamiento/recuperación y 3 nativos, repetidos en ARMv7/API 30/4 KB
  y ARM64/API 35/16 KB. Sin fallos ni omisiones y con la red desactivada.
  Navegación adicional con fuente al 180 % en la validación anterior.
- Los tres modelos pasan VIDEO, LIVE_STREAM y ráfagas con backpressure en
  x86, x86_64, armeabi-v7a y arm64-v8a. Las dos ABIs ARM se ejecutaron mediante
  traducción nativa de Android: **no son mediciones de teléfonos ARM físicos**.
- RM: máximo conocido exacto, Epley/Brzycki, repetición inválida, persistencia,
  recreación, exportación del diario sin cambios y borrado global.
- Video: importación MediaStore desde la UI, preview real y recorte que cambia
  el PTS de 0,000000 a 0,500000 s, conservado al recrear la actividad.
- Pipeline real MediaCodec/WorkManager/OpenCV con un MP4 sintético: 60 PTS
  originales, centros dentro de 1,5 px del patrón, velocidad de 0,6 m/s
  con tolerancia de 0,03 m/s y potencia de 58,8399 W con tolerancia de 4 W.
  Estas tolerancias describen **solo ese fixture**, no exactitud con deportistas.
- Pipeline Pose con Lite/Full/Heavy: 8 PTS irregulares originales y 33 landmarks
  persistidos por frame. La imagen de prueba es de dominio público y no se
  incluye en el APK principal.
- APK optimizado, probado desde la UI real mediante ADB: Lite, Full y Heavy
  producen 16 PTS originales y 33 landmarks por frame, sin fallos de Pose y
  con informes privados de la revisión correcta. Reejecutar el análisis Heavy
  antes fallido sustituye sus frames incompletos; no reutiliza un éxito obsoleto.
- CameraX con Heavy y LIVE_STREAM en el APK optimizado: inicio, grabación privada,
  selección conservada en editor/SQLite y cierre del grafo sin errores. La cámara
  virtual no contenía un deportista: esta prueba no acredita landmarks en vivo
  de una persona ni precisión de movimiento.
- Selector de modelo en la app real (build por defecto, sin `-P`): el runtime
  Pose está disponible; editor y cámara muestran Lite/Full/Heavy con su carga
  relativa para el teléfono y tiempo de análisis esperado. La elección persiste al
  reabrir el borrador y al grabar. Lite y luego Full analizan con su propio
  modelo y hash. La cámara solo bloquea el selector al grabar o con guía en
  vivo. Son comparaciones relativas, no tiempos medidos en el teléfono.
- En la UI optimizada, un 1RM conocido de 100 kg mantiene 100 kg y Epley devuelve
  3RM de 90,909 kg y 5RM de 85,714 kg; con el montaje probado redondea a 90 y 85 kg.
- APK normal y optimizado: tres modelos sin compresión, hashes/tamaños correctos,
  cuatro bibliotecas JNI idénticas a los AAR auditados, 114 assets/avisos del SDK
  verificados y alineación de 16 KB. Sin incluir la foto de las pruebas.
- Pendientes para publicar: teléfonos físicos representativos, memoria/temperatura
  y latencia sostenidas, validación con levantamientos reales e instrumentos de
  referencia, y aprobación de distribución. No se habilitaron picos ni garantías
  clínicas, de técnica correcta o de exactitud científica.

### Reproducir las compilaciones

Desde `apps/android`, en PowerShell:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:assembleDebug -PminifyAnalysisAcceptance=true
```

La segunda orden optimiza la compilación debug y la hace no depurable, sin
abrir los controles de publicación ni crear otro flavor. Su aceptación usa
la UI externa; no se retienen APIs de pruebas para eludir la incompatibilidad
entre el APK optimizado y dependencias compartidas de AndroidJUnitRunner.
Las reglas de consumidor (`apps/android/feature/analysis/consumer-rules.pro`, eliminado)
preservan únicamente los contratos de pila de Flogger, los campos reflejados
de protobuf lite y los miembros/clases accedidos desde JNI. No se desactiva R8
ni se conserva todo el SDK. Volver a la primera orden restaura el APK debug normal.

## 1. Resumen ejecutivo

Ampliar OpenTraining+ con tres herramientas nativas Kotlin/Compose, con cálculo
y almacenamiento locales, sin cuenta, servicios de inferencia ni conexión de red:

| Funcionalidad | Primera entrega útil | Ampliación posterior | Condición fundamental |
| --- | --- | --- | --- |
| Técnica de levantamiento olímpico | Video local, esqueleto, ángulos, fases y observaciones revisables para arrancada, cargada y envión | Segmentación más automática, comparación entre intentos y cámara en directo | Orientación técnica asistida, no certificación de movimiento correcto ni diagnóstico |
| Velocidad y potencia | Seguimiento semiautomático de la barra, calibración y velocidad media por fase | Velocidad instantánea, trabajo y potencia externa estimada; picos solo tras validación | Escala métrica, tiempo de captura conocido, masa y modelo físico explícitos |
| Calculadora RM | Carga + repeticiones, o 1RM conocido; 3RM, 5RM y otras combinaciones; kg/lb | Historial de estimaciones y perfiles individuales con datos confirmados | Diferenciar RM realizado, e1RM estimado y carga orientativa de entrenamiento |

**Orden recomendado:** publicar RM antes que las herramientas de visión.
Desarrollar una sola infraestructura de video para las otras dos funcionalidades.
Empezar con videos grabados: permiten corrección manual y procesamiento completo.
Incorporar `LIVE_STREAM` después, sin prometer la misma precisión para los picos.

Supuestos de alcance:

- Se extiende la aplicación actual, no se reconstruye ni se migra a otro framework.
- Arrancada, cargada y envión se identifican por el ejercicio elegido por el usuario.
  No se necesita un clasificador de ejercicios para desbloquear la primera versión.
- Las variantes power, hang, squat y split deben conservar identidades separadas.
  No aplicar automáticamente una regla de squat snatch a power snatch.
- El análisis inicial se limita a una persona y a un plano de movimiento compatible.
- El primer editor analiza un fragmento de hasta **60 segundos** de un archivo local
  de hasta **512 MB**. Son límites de producto propuestos, no límites de MediaPipe.
  Avisar y ofrecer recorte; no truncar silenciosamente.
- No se prescriben intentos máximos ni series al fallo para obtener datos.
  Se aprovechan levantamientos ya registrados y confirmados por el deportista.

### 1.1 Alcance: tres funcionalidades locales, no una reestructuración de la app

**El paquete de la app debe incluir todo lo necesario para las tres funciones
desde la instalación.** Pose, tracking, filtros, ángulos, fases, velocidad,
potencia, RM, reproducción, overlays, informes, ayuda y persistencia se ejecutan
en el teléfono. No hay activación, cuenta, licencia online, descarga inicial de
modelos ni dependencia de otro programa para completar esos recorridos.

- **No cambiar GPS, mapas, pagos, Health Connect, clubs, cuentas ni sus permisos
  o integraciones existentes. No crear otra variante de la aplicación.**
- Las tres funciones no envían videos, landmarks, cargas, estimaciones ni
  informes. Sus datos quedan fuera de sincronización, compartir, exportaciones
  del diario, prompts/herramientas de IA y telemetría.
- No añadir a estos recorridos dependencia de Google Play Services, Play Store,
  Health Connect, OpenCV Manager, Kinovea, Python, calculadoras web, navegador
  o galería externa.
- Se permiten servicios **del propio Android**: cámara, codecs, SQLite,
  almacenamiento y JobScheduler. No son servidores de estas funcionalidades.
- No añadir clientes remotos ni inicializadores de telemetría a sus dependencias.
  Tampoco delegar descargas a un picker, navegador o DownloadManager.
  Que la app conserve permiso `INTERNET` para otros usos no autoriza a usarlo
  desde estas funciones; no se exige quitarlo del manifiesto global.
- La entrada garantizada es video ya local o captura propia; la salida es un
  informe visible y guardado en la propia app. No añadir botones de compartir,
  exportar ni publicar sus resultados.
- Modelos y reglas se actualizan con la aplicación, no mediante descarga al uso.
  Incluirlos en el paquete base, sin módulos on-demand, Play Asset Delivery,
  fuentes CDN o configuración remota. Un AAB es formato de publicación, no
  un instalador autónomo; para instalación directa se entrega APK completo [S27].

La garantía se limita a **los nuevos recorridos y sus datos**, no a que toda la
app, el sistema operativo o las integraciones preexistentes dejen de conectarse.
Probar independencia de red y ausencia de envíos son requisitos distintos.

**Autocontención no significa que cualquier video produzca métricas válidas.**
Siguen siendo necesarios encuadre, escala, tiempo físico, masa y calidad suficientes.
Tampoco implica codecs universales, tiempo real en cualquier hardware o validación
clínica. Esas restricciones deben explicarse dentro de la app, sin abrir una web.

## 2. Investigación: qué respalda cada decisión

Se contrastaron documentación oficial de las APIs, estudios de validación,
material técnico de entrenamiento y calculadoras públicas. No son fuentes
intercambiables: una calculadora demuestra una experiencia de uso, no la validez
científica de todas sus recomendaciones.

### 2.1 Postura y levantamiento olímpico

| Evidencia consultada | Hallazgo aplicable | Consecuencia para esta app |
| --- | --- | --- |
| MediaPipe Pose Landmarker y API Android [S01], [S02] | Ofrece 33 puntos, coordenadas de imagen y coordenadas 3D estimadas; el origen de las coordenadas world está en las caderas | Sirve para geometría relativa; no entrega fuerza, trayectoria absoluta del cuerpo ni una puntuación de técnica |
| *Exercise quantification from single camera view markerless 3D pose estimation*, Heliyon 2024 [S13] | Define métricas articulares y encuentra errores angulares distintos según métrica y ejercicio; utiliza Strided Transformer entrenado con referencia VICON | Es una referencia metodológica. Sus resultados **no validan MediaPipe** ni se transfieren automáticamente a snatch/clean/jerk |
| Estudio de reconstrucción estéreo con MediaPipe, Sensors 2024 [S14] | La reconstrucción monocular 3D presenta problemas de profundidad; la fusión de dos cámaras mejora los resultados del estudio | No presentar la profundidad monocular como medición de laboratorio. Primera entrega basada en vistas y métricas observables |
| *Single-Camera Barbell Trajectory Analysis for the Snatch Lift*, 2026 [S15] | Su resumen describe corrección de perspectiva, detector YOLO, tracking y reglas; informa 70% de clasificación en solo 10 videos de competición | Prueba de viabilidad, no evidencia suficiente para adoptar su puntuación global. No copiar categorías «malo/excelente» como verdad biomecánica |
| Greg Everett / Catalyst Athletics [S12] | Descompone arrancada/cargada en colocación, tirones, recepción y recuperación; reconoce variación antropométrica | Usar fases comprensibles y revisión de un entrenador; no imponer un único ángulo ideal a todos |

**Decisión:** producto de revisión técnica explicable. Mostrar qué cambió,
en qué fase y con qué calidad de observación. No emitir un semáforo general
«seguro/peligroso», identificar lesiones ni sustituir al entrenador.

Las reglas de competición y la valoración técnica son conceptos distintos.
No se implementa arbitraje IWF automático. El sitio IWF devolvió HTTP 403 y no
se pudo verificar íntegramente su reglamento vigente; tampoco se obtuvo una
extracción verificable del PDF de una copia pública. Cualquier futura función
normativa requiere revisar la versión oficial vigente antes de desarrollarse.
No se basan umbrales numéricos de este plan en ese PDF.

### 2.2 Velocidad y potencia por video

| Evidencia consultada | Hallazgo aplicable | Consecuencia |
| --- | --- | --- |
| Renner y colaboradores, PLOS ONE 2024 [S16] | 20 powerlifters, 589 repeticiones de squat/bench/deadlift frente a Vicon. Qwik VBT y RepOne obtuvieron RMSE de 0,01–0,04 m/s; otras apps tuvieron errores y repeticiones no detectadas mayores | Una app puede medir velocidad útil, pero debe validarse por ejercicio, versión, carga y configuración. Esos errores no son resultados de OpenTraining+ ni de levantamientos olímpicos |
| Martínez-Cava y colaboradores, PLOS ONE 2020 [S17] | La fiabilidad difiere entre dispositivos, métricas y zonas de velocidad/carga; el artículo enlaza una corrección | No elegir una app o algoritmo por popularidad. No equiparar media, media propulsiva y pico |
| Banyard y colaboradores, 2017 [S18] | En 10 hombres entrenados y 120 repeticiones analizadas de back squat, la validez depende del dispositivo y la variable; advierte sobre potencia a cargas ligeras | Validar potencia separadamente de velocidad. Una buena velocidad media no acredita un buen pico de potencia |
| Manual de Kinovea [S10] | La calibración por línea exige un plano paralelo a la imagen; la calibración por plano no resuelve movimiento 3D arbitrario | Asistente de calibración y restricciones explícitas de perspectiva; no convertir píxeles a metros sin referencia |
| One Euro Filter, autores originales [S09] | El filtrado intercambia reducción de ruido por retardo; los parámetros dependen de las unidades | Conservar datos originales, parámetros y desfase. Medir la atenuación de picos |
| MediaCodec, CameraX y WorkManager [S03]–[S06] | Existen timestamps de presentación, transformaciones de imagen y restricciones de ejecución en segundo plano | Procesar tiempo real del video, no tiempo de inferencia; diseñar cancelación, recuperación y recursos limitados |

**Decisión:** seguir **la barra**, no sustituirla por una muñeca. Priorizar
velocidad media y trabajo/potencia media de fases definidas antes que los picos.
La primera medición física será planar y calibrada, no una reconstrucción 3D
absoluta a partir de `worldLandmarks()`.

### 2.3 Calculadoras RM existentes y mejores prácticas

| Calculadora revisada | Qué ofrece en la página consultada | Qué adoptar | Qué no asumir/copiar |
| --- | --- | --- | --- |
| Strength Level [S20] | Entrada de levantamiento/repeticiones y tabla de 1–30 repeticiones como porcentajes de 1RM | Tabla rápida y comparación de cargas objetivo | Su tabla no demuestra qué ecuación interna usa; no atribuirle Brzycki por similitud ni adoptar 30 repeticiones como rango fiable |
| Calculator.net [S21] | Explica Epley, Brzycki y Lombardi, porcentajes e historial; recomienda entradas de 1–10 repeticiones | Método visible, inputs simples, tabla de porcentajes, resultados por ejercicio | No adoptar su precisión orientativa como garantía ni instrucciones genéricas de buscar el fallo |
| Omni Calculator [S22] | Epley y coeficientes por ejercicio atribuidos a NSCA; explicación y tabla | Explicar la estimación y la especificidad del ejercicio | No copiar sin verificar la fuente primaria de los coeficientes ni porcentajes universales para «potencia» o «hipertrofia» |

La metarregresión de Nuzzo y colaboradores [S19] reúne **269 estudios, 7.289
personas y 952 pruebas de repeticiones hasta el fallo**. Muestra variación
interindividual y diferencias entre ejercicios, especialmente bench press y leg
press. No convierte una tabla poblacional en un máximo individual garantizado,
ni valida específicamente las predicciones de series de arrancada/envión.

**Decisión:** Epley como opción inicial por simplicidad y uso extendido,
Brzycki como comparación seleccionable. Es una elección de producto, **no una
afirmación de que Epley sea científicamente superior para todo ejercicio**.
No promediar automáticamente ecuaciones ni llamar «intervalo de confianza»
a la diferencia entre sus resultados.

Para levantamiento olímpico, ofrecer principalmente **porcentajes de un máximo
conocido**. Las estimaciones nRM deben aparecer como exploratorias y no validadas
para la técnica/variante; no inducir a intentar 5RM o series al fallo para mejorar
el cálculo.

### 2.4 Alcance y límites de la investigación

- Se leyeron las páginas explicativas de las tres calculadoras, no su código
  propietario. No se verificó su implementación interna ni se copió su interfaz.
- Los valores de prueba de RM de este documento se calcularon independientemente
  a partir de las fórmulas publicadas.
- Para [S15] y [S18] se consultó el resumen alojado por la institución académica;
  no se afirma haber revisado el texto completo del editor.
- No existe todavía un conjunto de validación ni una medición de rendimiento
  de estas funcionalidades en este proyecto. Los objetivos de la sección 8
  son **criterios propuestos de aceptación**, no resultados obtenidos.
- El acceso fallido a IWF no se sustituye por reglas inventadas. La revisión
  normativa queda fuera del MVP, que no certifica intentos de competición.

## 3. Arquitectura existente y puntos de integración

Revisión del código realizada antes de proponer cambios:

| Superficie actual | Evidencia en el repositorio | Uso previsto |
| --- | --- | --- |
| Navegación Compose por rutas/estado | [OpenTrainingApp.kt](../apps/android/feature/workouts/src/main/kotlin/dev/trainingplus/feature/workouts/OpenTrainingApp.kt) | Accesos desde Home y Resultados; no introducir otro framework de navegación |
| Módulos registrados | [settings.gradle.kts](../apps/android/settings.gradle.kts) | Añadir únicamente un módulo Android `:feature:analysis`; RM puede vivir en `:feature:workouts` |
| CameraX 1.4.2, Media3 1.6.1, Coroutines 1.10.2, Room 2.7.1 | [libs.versions.toml](../apps/android/gradle/libs.versions.toml) | Reutilizar versiones; añadir MediaPipe/OpenCV solo tras el spike de compatibilidad |
| Grabación de competición | [Contrato de competition](../apps/android/feature/competition/README.md) | Entrada opcional «Analizar este video» tras revisión; no deducir puntuaciones ni cambiar la grabación existente |
| Copias privadas y transformaciones de video | [Contrato de Share Studio](../apps/android/feature/share/README.md) | Reutilizar solo helpers locales compatibles; no conectar los nuevos datos a compartir ni usar el reloj de exportación como tiempo de captura |
| Registro de cargas | [TrainingLog.kt](../apps/android/core/model/src/main/kotlin/dev/trainingplus/core/model/TrainingLog.kt) | `Load(kg)` y `LoadSets(kg: List<Double>)` permiten precargar carga, no demostrar repeticiones reales |
| Récords de levantamientos | [PersonalBests.kt](../apps/android/core/domain/src/main/kotlin/dev/trainingplus/core/domain/PersonalBests.kt) | Enlace al ejercicio/resultados, sin convertir estimaciones en PR realizados |
| Unidades y formato | [ScoreRules.kt](../apps/android/core/domain/src/main/kotlin/dev/trainingplus/core/domain/ScoreRules.kt) | Reutilizar `POUNDS_TO_KG = 0.45359237`; persistir kg y mantener nulos distintos de cero |
| SQLite/Room versión 13 | [JournalDatabase.kt](../apps/android/core/database/src/main/kotlin/dev/trainingplus/core/database/JournalDatabase.kt) | Tablas nuevas con migración incremental y sin reset destructivo |
| CI y pruebas | [android-dev.yml](../.github/workflows/android-dev.yml) | Mantener lint, JVM, cobertura, esquemas y pruebas de dispositivo |
| Guías específicas ya instaladas | [Skill MediaPipe/Kotlin](../.github/skills/biomechanics-mediapipe-kotlin/SKILL.md) | Contratos de modo, timestamp, calibración, concurrencia, física y overlays |

La limitación a un módulo nuevo se refiere al **feature de análisis**; el SDK
MediaPipe compilado desde fuentes se distribuirá como artefactos locales
versionados, no como otro feature ni como servicio en ejecución.

**Riesgo de datos confirmado:** `PersonalBests.lifts()` usa la carga registrada
y `item.reps`, que viene de la prescripción del workout. `LoadSets` conserva
cargas, no una pareja de carga/repeticiones reales por serie. Tampoco el RPE de
sesión equivale a RIR de una serie. Por tanto:

1. Precargar ejercicio y carga desde resultados está permitido.
2. El usuario confirma las repeticiones realmente realizadas y la variante.
3. No reconstruir repeticiones históricas, RIR o 1RM a partir de esos campos.
4. La calculadora no necesita una migración masiva del diario para funcionar.
5. Una futura captura detallada por serie deberá ser aditiva y conservar
   snapshots antiguos. Este plan no corrige ni reclasifica récords históricos.

No se encontró un motor existente de Epley/Brzycki ni integración PoseLandmarker
en el código Kotlin inspeccionado.

### 3.1 Límite de dependencias y datos de las nuevas funciones

La revisión detectó integraciones externas preexistentes, pero **su retirada
queda fuera de alcance por indicación del usuario**. No es necesario convertir
el resto de la app en otro producto para calcular localmente estas métricas.

| Superficie nueva | Regla |
| --- | --- |
| `:feature:analysis` | Depender de dominio, modelos, almacenamiento y SDKs locales; no de clientes de cuenta, clubs, pagos, mapas o Health Connect |
| Motor RM | Kotlin puro; sin HTTP, WebView, servicios, permisos de red ni consulta a calculadoras externas |
| Entrada de ejercicio/carga | Lectura local opcional del diario y confirmación manual; nunca requisito de sincronización o cuenta |
| Datos de análisis y RM | Persistencia privada y consulta local; no incorporarlos a resultados compartibles, snapshots de intercambio o herramientas de IA |
| Assets y SDKs añadidos | Auditar transitivas e inicializadores, no solo las llamadas del nuevo código |
| Funciones existentes | Conservar comportamiento, dependencias, permisos y datos; pruebas de regresión |

El [flag online existente](../apps/android/core/featureflags/src/main/kotlin/dev/trainingplus/core/featureflags/FeatureFlags.kt)
no es el mecanismo de garantía de estas funciones. Deben funcionar sin depender
de su valor y sin habilitar caminos remotos. Revisar que navegación, inyección,
workers y eventos nuevos no invoquen conectores o registradores externos.

No convertir un análisis o e1RM en `TrainingLog` compartible ni en récord del
diario. Mantener contratos de datos propios, excluirlos de cualquier serializador
de intercambio y comprobar que sus archivos no se expongan mediante FileProvider,
URIs concedidos o backups. La política se aplica a los datos nuevos sin desactivar
las funciones de compartir ya existentes para otros datos.

### 3.2 Qué se compila y se incluye en el APK

| Componente | Decisión de empaquetado | ¿Instalación adicional en el teléfono? |
| --- | --- | --- |
| PoseLandmarker y runtime nativo | AARs propios coherentes de MediaPipe, sin logging remoto; Java/JNI y transitivas auditadas, sección 3.3 | No |
| Modelo de pose | Bundles oficiales Heavy, Full y Lite en assets desde instalación; Heavy por defecto por decisión del usuario; sección 3.4 | No |
| Tracking de barra | Candidato `org.opencv:opencv:4.13.0`, cargado con `OpenCVLoader.initLocal()` [S24]; incluir su `.so` para cada ABI entregada | No; nunca OpenCV Manager |
| Captura y análisis de cámara | CameraX 1.4.2 existente y añadir `androidx.camera:camera-video:1.4.2` para `Recorder`/`VideoCapture`; `ImageAnalysis.Analyzer` para MediaPipe | No; permiso de cámara cuando se usa |
| Decodificación y reproducción | MediaExtractor, MediaCodec y Media3 1.6.1; reproductor limitado a fuentes locales | No; capacidades de codecs del SO |
| Concurrencia y recuperación | Coroutines/Flow 1.10.2, Lifecycle 2.9.0 y WorkManager 2.10.1 existentes | No; JobScheduler/notificación local, nunca servidor ni push |
| Cálculo | Geometría, filtros, fases, calibración, velocidad/potencia y RM en Kotlin puro | No; sin Python, LLM, APIs de cálculo ni tablas web |
| UI e informes | Compose/Canvas y consulta interna, con imágenes, textos, iconos y fuentes incluidos | No; informe legible sin visor externo |
| Persistencia | Room 2.7.1, archivos privados y preferencias locales existentes | No; sin servidor de base de datos |
| Recursos compartidos | Reutilizar fuentes, estilos, traducciones y catálogo de ejercicios ya locales | No; sin agregar OCR ni modificar su integración existente |

Las versiones existentes se reutilizan, no se actualiza el proyecto completo
para «tener lo último»; fijar dependencias y procedencia [S30].
Las dos incorporaciones grandes son **MediaPipe auditado y OpenCV**; los modelos
son archivos, no dependencias Gradle. `camera-video` completa la captura privada
sin actualizar el resto de CameraX.
OpenCV 4.13.0 es candidato de evaluación, no una instalación ya aprobada por
rendimiento. Si no supera P0, mantener edición manual como capacidad explícita
y resolver un tracker local validado antes de prometer seguimiento automático.
No añadir ML Kit, un segundo runtime LiteRT/TFLite o LiteRT-LM por defecto:
el grafo de MediaPipe debe aportar su runtime compatible y no se requiere un LLM.

Base propuesta para análisis de pose/video: **Android 9/API 28**; RM conserva
la compatibilidad de la app actual. No elevar globalmente su minSdk 26 ni cambiar
compile/target 36 en este trabajo. La guía MediaPipe actual indica 28 [S23],
mientras que los AAR publicados 1.2.3 inspeccionados
declaran 24. Esa discrepancia **no demuestra soporte en API 26**.
Comprobar el SDK propio y limitar la disponibilidad de análisis al rango probado,
con mensaje explícito en versiones anteriores. Si el SDK obliga a elevar el
minSdk del paquete, resolver la compatibilidad en P0 antes de integrarlo;
no forzar `overrideLibrary` ni alterar soporte existente silenciosamente.

CPU debe completar ambos modos `VIDEO` y `LIVE_STREAM`; GPU es un acelerador
opcional, no requisito de instalación ni runtime descargado por Play Services.
Evaluar primero `arm64-v8a` en dispositivos y `x86_64` en emulador, y resolver
todas las ABIs que publique la app antes de añadir dependencias nativas.
No retirar ABIs existentes ni prometer 32 bits sin comprobar compatibilidad.
Inspeccionar ELF, alineación ZIP y conflictos de todas las nuevas `.so` con las
existentes; probar páginas de 4/16 KB [S07].

### 3.3 MediaPipe: inferencia local no equivale a ausencia de telemetría

**Hallazgo reproducible de esta revisión:** el POM de `tasks-core:1.2.3`
incluye `transport-api`, `transport-backend-cct` y `transport-runtime` [S32].
La inspección de `classes.jar` del AAR con `javap -c -p` mostró:

```text
TasksStatsLoggerFactory.create
  -> TasksStatsProtoLogger.create
  -> new RemoteLoggingClient(context)
  -> TransportRuntime.initialize / CCTDestination.INSTANCE
RemoteLoggingClient.logEvent -> Transport.send
```

SHA-256 del AAR inspeccionado:
`39dafa4a851b520839cea7cf1a80e873082bd2eb3a136990dfd89061569638d7`.
Es evidencia estática de un camino de logging remoto; no se ejecutó ese SDK
en un dispositivo ni se afirma que se hayan transmitido videos.
El AAR Maven publicado **no queda aprobado tal cual** para estas funciones.
No se verificó un interruptor público de ejecución que suprima ese camino.

La fuente oficial ofrece `TasksStatsDummyLogger`, cuyos métodos no envían
eventos [S34]. Su `core/BUILD` genera una factory que lo usa [S33]; el macro AAR
condiciona las dependencias de logging a `ENABLE_TASKS_USAGE_LOGGING` [S35].
Referencia de fuente inspeccionada:
`02ca022d573c004c463d8c61eb3f8ce17e95a7fc`, con versión interna **1.2.4** y
Bazel **7.7.0**. Fue una referencia de investigación, no el SDK finalmente
integrado. La implementación usa la revisión estable **v0.10.32**
`8317ba78778738ba90a521e7e4580a2ba0129c81`, compilada con Bazel 7.4.1 y
NDK r28b. El candidato local `.3` contiene las cuatro ABIs originales.
La receta y auditorías se conservan en el paquete MediaPipe local.

**Ruta elegida para P0-MP:**

1. Congelar una revisión compatible y reconstruir **core, vision y JNI de esa
   misma revisión**, usando la factory oficial dummy y sin habilitar
   `ENABLE_TASKS_USAGE_LOGGING=1`. La revisión anterior es base de investigación,
   no un binario probado.
2. Generar artefactos/POM locales con versiones propias, hashes, receta de build,
   procedencia y licencias. Consumirlos desde un repositorio Maven en disco,
   sin servidor; no mezclar core propio con vision/JNI Maven de otra versión.
3. Comprobar bytecode, dependencias y manifiestos: sin `RemoteLoggingClient`,
   transportes CCT, inicializadores/jobs ni referencias rotas. Revisar también
   el runtime nativo y dependencias incorporadas por Bazel.
4. Probar `detectForVideo`, `detectAsync`, callback/error/cierre, CPU/GPU ofrecidas
   y R8 release con los tres modelos. Auditar ausencia de red según sección 8.4.

**No** excluir DataTransport a ciegas del AAR publicado: sus referencias pueden
romper la inicialización. **No** parchear bytecode ni confiar en que R8 o retirar
`INTERNET` hagan desaparecer las llamadas. La app conserva sus permisos actuales,
por lo que es especialmente importante que el SDK nuevo no tenga ese transporte.
Si no se consigue un SDK reproducible que supere estas pruebas, se bloquea la
entrega Pose; no se sustituye silenciosamente por un servicio.

### 3.4 Assets, integridad, licencias y presupuesto de tamaño

Paquete propuesto, bajo assets del módulo de análisis salvo recursos compartidos:

| Contenido | Inclusión y uso local |
| --- | --- |
| `models/pose_landmarker_heavy.task` | Opción predeterminada solicitada para nuevas sesiones y directo; mayor coste de memoria/tiempo; float16/1 [S38] |
| `models/pose_landmarker_full.task` | Alternativa explícita de coste intermedio; versión float16/1 [S37] |
| `models/pose_landmarker_lite.task` | Alternativa explícita de menor coste; versión float16/1 [S36] |
| `models/asset-manifest.json` | ID, versión, origen, ruta, bytes, SHA-256 y referencia de licencia de cada asset |
| Reglas y parámetros versionados | Fases, observaciones, calidad, filtros y calibración; reglas en Kotlin o JSON empaquetado, sin configuración remota |
| Ayuda/calibración/legal | Tutoriales originales, ejemplos/esquemas con derechos, límites, fórmulas, privacidad y notices accesibles dentro de la app |
| Recursos compartidos | Estilos, iconos, fuentes Archivo/Barlow/Inter y EN/ES/CA/IT; reutilizar lo empaquetado y añadir los textos propios sin descargas |

Se incluyen **Heavy, Full y Lite**. El usuario pidió priorizar Heavy siempre que
fuera gratuito; la licencia de los pesos permite uso y redistribución sin regalías.
Heavy es el nuevo valor predeterminado, sin sobrescribir selecciones/historiales
anteriores ni cambiar silenciosamente de modelo. Full/Lite siguen disponibles
para equipos con menor presupuesto de memoria o tiempo. Esto afecta la estimación
de pose, no sustituye calibración/tracking de barra ni cambia las fórmulas de RM.
No se añaden segmentadores adicionales, detectores YOLO ni modelos de lenguaje.
La UI solo ofrece modelos presentes y aprobados para el entorno de ejecución.
Cada `.task` inspeccionado ya contiene detector de persona y landmarker;
no hace falta descargar un detector separado al iniciar.

Tamaños verificados en los artefactos consultados; bytes de descarga,
**no estimación del APK final**:

| Artefacto | Bytes |
| --- | ---: |
| Modelo Lite float16/1 | 5.777.746 |
| Modelo Full float16/1 | 9.398.198 |
| Modelo Heavy float16/1 | 30.664.242 |
| Los tres modelos | 45.840.186 |
| `tasks-vision:1.2.3` AAR de referencia, no aprobado | 486.255 |
| `tasks-core:1.2.3` AAR de referencia, no aprobado | 32.552.186 |
| `org.opencv:opencv:4.13.0` AAR candidato | 121.695.690 |

Hashes calculados durante esta revisión:

```text
pose_landmarker_lite.task
59929e1d1ee95287735ddd833b19cf4ac46d29bc7afddbbf6753c459690d574a
pose_landmarker_full.task
5134a3aad27a58b93da0088d431f366da362b44e3ccfbe3462b3827a839011b1
pose_landmarker_heavy.task
64437af838a65d18e5ba7a0d39b465540069bc8aae8308de3e318aad31fcbc7b
```

Los AAR incluyen ABIs y contenido que cambian al empaquetar; el SDK propio tendrá
otro tamaño. Medir APK firmado, espacio instalado, primera inicialización,
memoria pico y caché por minuto. **No prometer un APK menor a 100 MB** sin medir.
No reducir tamaño trasladando modelos a una descarga posterior.

- Descargar assets **en preparación de build**, verificar hashes, conservarlos
  en el repositorio de distribución de artefactos y empaquetarlos; el código
  Android nunca usa esas URLs. Fijar versión, no `latest`/`latest.release`.
- Abrir modelos con `BaseOptions.setModelAssetPath` o buffer/descriptor local.
  Configurar `androidResources.noCompress += "task"` en la app y en la librería:
  la declaración de la librería no se propagó al APK durante la validación.
  Comprobar las entradas reales del APK. Copiar desde assets a disco privado, si hace falta,
  no requiere red pero sí espacio y tratamiento de errores.
- Verificar integridad antes de usar; asset ausente/corrupto produce error
  reparable mediante reinstalación/actualización, **nunca descarga de rescate**.
- Apache-2.0 del SDK **no acredita por sí sola la licencia de los pesos**.
  La implementación archivó la ficha oficial que nombra Lite/Full/Heavy y declara
  Apache-2.0 [S39], y la distribución oficial licenciada del detector con sus
  150 tensores constantes verificados. La ficha de Heavy en Kaggle [S40] aporta
  corroboración: su serialización TFJS no se presenta como idéntica al TFLite.
  La evidencia y obligaciones están en `licenses/pose-heavy-provenance.json`
  y `licenses/pose-model-NOTICE.txt`. Se permiten uso offline y redistribución
  comercial sin cargo/regalías, conservando licencia y atribuciones; no hay
  tarifa por inferencia, cuenta ni clave API. **Licencia verificada no equivale
  a aprobación del APK**: rendimiento, memoria, termal y aceptación siguen separados.
  Heavy no garantiza mayor exactitud en cada video ni FPS de tiempo real.
- Distribuir notices de los nuevos SDKs, transitivas y modelos junto a las
  licencias ya existentes. Revisar las exclusiones `META-INF` del packaging:
  reducir duplicados no permite perder atribuciones obligatorias.
- Conservar idiomas desde instalación; el Gradle de app ya desactiva language
  splits. No instalar tests, clips privados ni herramientas de investigación
  dentro del APK. Los ejemplos educativos empaquetados deben ser originales
  o tener permiso de redistribución.

### 3.5 Qué necesita instalar el desarrollador, no el usuario

| Entorno | Herramientas/artefactos necesarios |
| --- | --- |
| Build normal de la app | JDK 17, Android SDK Platform 36, Build Tools compatibles, Gradle Wrapper 8.11.1 y dependencias fijadas por el catálogo actual |
| Build propio de MediaPipe | Entorno Linux/WSL2 o CI compatible con esa revisión, Bazel/Bazelisk, Android SDK/NDK y toolchain C++/JDK exigidos por su receta; base inspeccionada usa Bazel 7.7.0 |
| OpenCV | AAR Maven localmente resuelto; NDK/CMake solo si se recompila o reduce su código nativo, no para obligar al usuario a instalar algo |
| Verificación | `adb`, `apkanalyzer`/`aapt2`, `apksigner`, `zipalign`, `javap` y herramientas ELF del NDK; emuladores AOSP y teléfonos de referencia |
| Preparación de assets | Obtener bundles/licencias, generar hashes y manifiesto; guardar receta, SDK propio y dependencias transitivas con verificación de integridad |
| Teléfono, para estas tres funciones | **Solo el APK**, espacio suficiente y permisos Android contextuales; ninguna librería o servicio adicional que instalar |

No asumir que la compilación de MediaPipe usa el mismo JDK/NDK que la app:
P0-MP fijará y documentará su toolchain completo, incluidos paquetes auxiliares.
El resultado entregable son AARs, no un proceso Bazel ejecutándose en el teléfono.

**Runtime offline y build offline son compromisos distintos.** Gradle/Bazel
pueden descargar dependencias en el equipo de desarrollo al preparar la build.
Para una build también aislada, precargar y verificar todos los SDKs, plugins,
artefactos Maven, repositorios Bazel y modelos. `--offline` no obtiene paquetes
faltantes. No añadir servicios cloud a la aplicación por usar repositorios
públicos durante el desarrollo.

## 4. Diseño compartido para las funcionalidades de video

### 4.1 Responsabilidades

```mermaid
flowchart TD
    A[Video local o CameraX] --> B[Frames, timestamps y transformaciones]
    B --> C[PoseLandmarker con propietario serializado]
    B --> D[Tracking de barra con correccion manual]
    C --> E[Calidad, geometria y fases]
    D --> F[Calibracion y cinematica]
    E --> G[Informe tecnico]
    F --> H[Velocidad y potencia externa estimada]
    G --> I[Repositorio local y snapshots de UI]
    H --> I
    I --> J[Compose Canvas y reproductor sincronizado]
    I --> K[Historial privado de analisis]
```

El análisis de velocidad puede usar la barra sin que se detecte una pose.
La geometría articular puede funcionar sin escala métrica. Cada resultado tiene
su propio estado de validez: el fallo de una rama no inventa datos en la otra.

Ubicaciones propuestas, todavía inexistentes:

- `:core:model`: contratos `AnalysisSession`, `AnalysisSummary`,
  `CalibrationSnapshot`, `ConfirmedLiftSet`, `RmEstimate`.
- `:core:domain`: paquetes de geometría, filtros, fases, cinemática y RM, con
  funciones Kotlin puras; ninguna dependencia de CameraX, Compose o MediaPipe.
- `:feature:analysis`: decodificador, adaptador de MediaPipe, tracker, Worker,
  ViewModel, editor de fases/calibración y pantalla de resultados.
- `:core:database`: metadatos e índices de los nuevos resultados.
- `:feature:workouts`: calculadora RM e integración de los nuevos destinos.
- Sin adaptador a `:feature:share`: los informes nuevos se consultan dentro
  de la app y no se convierten en resultados exportables.

### 4.2 Pipeline VIDEO

1. Elegir captura propia en una galería interna o un video mediante selector
   interno sobre **MediaStore local** [S25]. Este recorrido no depende de
   Photo Picker, SAF, una galería externa ni un proveedor cloud [S26].
2. Obtener copia privada antes de encolar el trabajo. Registrar
   hash, duración, orientación, dimensiones, tramo seleccionado y base temporal.
3. Usar `MediaMetadataRetriever` para metadata/miniaturas, **no** como fuente
   de timestamps exactos para cinemática: puede devolver frames cercanos o repetidos.
4. Decodificar con `MediaExtractor` + `MediaCodec`, reteniendo el
   `presentationTimeUs` de cada frame de salida [S04].
5. Corregir formato/color/rotación una vez. Entregar RGB/MPImage compatible.
6. Ejecutar `detectForVideo` con timestamps crecientes en milisegundos.
   Conservar microsegundos originales para derivadas y sincronización.
7. Procesar en orden con buffers acotados. Sin `conflate`, `collectLatest` ni
   descarte de frames en la rama de medición de un video completo.
8. Persistir resultados antes de reducir la frecuencia de actualización de UI.

**Tiempo de presentación no siempre es tiempo físico:** rechazar para velocidad
y potencia un video editado con cámara lenta/rápida o rampas de velocidad si no
se conoce el mapeo entre reproducción y captura. Tampoco usar automáticamente
el MP4 exportado a 30 fps de Share Studio como fuente de medición. No reconstruir
tiempo como `frameIndex / fps` en material VFR ni corregir colisiones inventando
`timestampAnterior + 1`.

El picker del sistema puede ofrecer medios cloud; `EXTRA_LOCAL_ONLY` no es
prueba universal de que otro proveedor no use red. No aceptar URLs HTTP/HTTPS,
medios cloud ni URIs arbitrarios de intents externos en el recorrido garantizado.
La política afecta solo a las nuevas entradas de análisis, sin modificar los
selectores de OCR, backups o Share Studio. Las capturas propias y RM deben
funcionar aun si se deniega acceso a la biblioteca compartida.

Permisos mínimos y contextuales: cámara para capturar, sin micrófono por defecto
en análisis; lectura de video según API (`READ_MEDIA_VIDEO`,
acceso parcial en Android reciente o
`READ_EXTERNAL_STORAGE` donde aplique). Tratar acceso parcial/revocado sin pedir
`MANAGE_EXTERNAL_STORAGE`. Verificar la política de distribución si se publica
un selector propio con acceso amplio. No añadir permisos de fotos, ubicación,
salud o almacenamiento global para estas tres funcionalidades.

### 4.3 Concurrencia, ciclo de vida y recuperación

- Inyectar dispatchers; decodificación bloqueante fuera de Main y matemáticas
  fuera de la composición. `suspend` no garantiza ejecución en otro hilo.
- Un propietario serializado por PoseLandmarker. Para GPU, crear, inferir y
  liberar en el mismo hilo/contexto; `limitedParallelism(1)` no asegura afinidad.
- `StateFlow` para snapshots UI; `collectAsStateWithLifecycle()` en la pantalla.
  El stream de mediciones no debe depender de que exista un collector de UI.
- Estado persistido del trabajo: `Queued`, `Processing`, `Completed`,
  `Cancelled`, `Failed` y `Unsupported`; progreso real por timestamp/tramo.
- `CoroutineWorker` para trabajos recuperables. Checkpoints por bloque/tramo,
  escritura atómica y relectura con warm-up de filtros al reanudar.
- Ningún Worker exige conectividad ni descarga recursos. Una cámara en directo
  se liga al lifecycle visible; procesar un archivo en segundo plano no autoriza
  capturar cámara indefinidamente en background.
- La API nativa puede no interrumpirse inmediatamente: comprobar cancelación
  entre llamadas y liberar recursos en `finally`; no tragarse
  `CancellationException`.
- Permisos/servicio foreground y tipo de servicio según API cuando corresponda;
  notificación local con cancelar, nunca push. Android 16 mantiene cuotas
  incluso para ciertos Workers foreground [S06]. No prometer ejecución ilimitada.
- No cambiar automáticamente CPU/GPU/modelo a mitad de un análisis. Un fallback
  explícito crea otra ejecución con procedencia distinta.

### 4.4 Persistencia privada y ausencia de compartición

| Dato | Persistencia propuesta |
| --- | --- |
| Sesión de análisis | ID, ejercicio/variante, referencias opcionales a resultado/competición, estado, fechas y versión del pipeline |
| Fuente | Hash del contenido, ruta privada/URI autorizado, tramo, orientación, dimensiones y contrato temporal |
| Calibración | Puntos de referencia, longitud conocida, escala/transformación, vertical, usuario y versión de la edición |
| Frames y trayectorias | Archivos privados fragmentados/versionados; índices/checksums en Room, sin bitmaps ni listas completas dentro de un JSON del diario |
| Informe | Métricas válidas, no disponibles y motivo; fases/correcciones, masa, método, filtros, modelo y fecha |
| RM guardado voluntariamente | Ejercicio exacto, carga/repeticiones confirmadas, tipo de entrada, fórmula/versionado, e1RM, unidad de presentación y vínculo opcional al resultado |

Si Room sigue en versión 13, crear migración **13 → 14**; de lo contrario usar
la siguiente versión disponible. Mantener esquemas anteriores, pruebas de
migración y actualizar la comprobación de versiones en CI.

Conservar kg/m/s y `Double` para cálculos; los timestamps nuevos pueden ser
`Long` en microsegundos con nombres explícitos. No migrar las unidades del
diario al esquema retirado de otra plataforma.

- Borrar análisis elimina sus datos privados y referencias; no borra el video
  original que ya estaba en galería. Las capturas propias nuevas son privadas.
- Una copia necesaria para un informe guardado no puede depender de la limpieza
  temporal de Share Studio a las 24 horas. Separar caché y archivos conservados.
- No incluir videos, landmarks, informes ni estimaciones RM en backup,
  exchange, sincronización, analítica o prompts/herramientas de IA.
  No añadir exportación, publicación, compartir ni escritura a galería pública
  para estos datos. Vista e historial privados son el resultado entregable.
- Probar expresamente los exportadores existentes tras añadir tablas/campos.
  No basta omitir un botón nuevo si un backup o snapshot genérico incluye
  automáticamente los datos. Revisar también rutas de archivos y URI grants.
- Si se elimina el video, conservar opcionalmente el resumen indicando que
  ya no se puede reproducir/recalcular; no afirmar que sigue disponible.
- Localizar nuevas superficies en EN/ES/CA/IT, reutilizando el sistema existente.
  Incluir ayuda y políticas aplicables dentro de la app al implementar;
  no hacer de una política web el único acceso. Conservar la política de backup
  existente y asegurar la exclusión de los nuevos datos.

### 4.5 Codecs, recursos y errores sin salida a la nube

- Formato base de captura privada propuesto: **MP4 + H.264/AVC SDR**, sin
  audio para análisis. Consultar capacidades reales de cámara/encoder y usar
  la calidad disponible explícitamente, no asumir 1080p/60 fps en todo teléfono.
- Importación mediante codecs locales del SO [S29]. HEVC, HDR/10-bit, resolución
  alta y codecs adicionales solo se ofrecen si el dispositivo/pipeline los
  soporta y se validan transformaciones/timing. Ni servidor de transcodificación
  ni FFmpeg/app externa como requisito.
- Antes de procesar: validar contenedor/codec, duración, dimensiones, orientación,
  lectura local y espacio para copia + salida + checkpoints. Presentar necesidad
  de espacio y error concreto; no quedarse en «descargando» ni fallar silenciosamente.
- Reproducir video, dibujar overlays y consultar gráficos dentro de la app.
  No exigir abrir un visor, navegador o calculadora para conocer el resultado,
  ni ofrecer una ruta de exportación de los nuevos datos.
- Codec no soportado: mensaje local y opción de usar captura propia compatible.
  Archivo corrupto, modelo incompatible o falta de permisos nunca desencadenan
  una conexión «de reparación».

## 5. Funcionalidad 1: revisión técnica de levantamiento olímpico

### 5.1 Recorrido de usuario

`Home > Analizar levantamiento > Elegir video > Ejercicio y vista >
Comprobar calidad > Revisar fases > Informe`

También desde un resultado o un intento de competición ya revisado.
Una sola pantalla de análisis, con vistas **Técnica** y **Velocidad/Potencia**;
no dos importadores ni dos ejecuciones completas independientes.

Asistente de captura:

- Cámara fija, imagen nítida, luz suficiente, cuerpo y barra completos.
- Vista lateral para tirones y geometría sagital; vista frontal como análisis
  separado para observaciones proyectadas de simetría.
- Sugerir captura a 60 fps o más; 120 fps si el dispositivo y la iluminación
  lo permiten. Es una recomendación inicial a validar, no un sello de precisión.
- Comprobar oclusiones por discos, recortes, múltiples personas, rotación,
  movimiento de cámara y frames borrosos. Explicar cómo mejorar la toma.
- No combinar dos grabaciones distintas como si fueran dos cámaras sincronizadas.

### 5.2 Geometría y fases

Ángulo interior de A-B-C:

```text
u = A - B
v = C - B
angulo = atan2(norm(cross(u, v)), dot(u, v)) * 180 / PI
```

Rechazar segmentos degenerados y coordenadas no finitas. Para 2D usar píxeles
corregidos por ancho/alto, no x/y normalizados con escalas distintas.
Rodilla/codo extendidos: 180° interiores; si se muestra flexión, usar
`180° - angulo` y etiquetarlo. La terna hombro-cadera-rodilla es una aproximación
tronco-muslo, no flexión clínica de cadera sin ejes pélvicos.

| Ejercicio | Fases iniciales propuestas | Señales candidatas |
| --- | --- | --- |
| Arrancada | Colocación, primer tirón, transición/segundo tirón, entrada debajo, recepción, recuperación | Altura de barra respecto a rodilla/cadera, ángulos rodilla/cadera/codo, extensión y descenso del cuerpo |
| Cargada | Colocación, primer tirón, transición/segundo tirón, entrada, recepción frontal, recuperación | Señales similares con recepción en rack, no bloqueo overhead |
| Envión | Colocación en rack, dip, drive, entrada/split o recepción, estabilización, recuperación | Cambio vertical de barra/cuerpo, flexión-extensión de rodillas, codos y postura de pies observable |
| Dos tiempos completo | Cargada + recuperación/transición + envión | Separar ambos movimientos; no promediar toda la repetición como una fase concéntrica única |

MVP: delimitación manual de fases y sugerencias automáticas corregibles.
Después: máquina de estados con histéresis, condiciones geométricas y duraciones
en tiempo real, no en número fijo de frames. Guardar confianza y procedencia
de cada límite. Las definiciones de fases deben quedar documentadas: distintas
escuelas y estudios no usan exactamente las mismas fronteras.

### 5.3 Observaciones biomecánicas

Crear reglas versionadas con:

`id + ejercicios/vistas compatibles + fase + landmarks necesarios +
métrica + evidencia temporal + umbral revisado + calidad mínima +
texto explicativo + limitaciones`.

Ejemplos de observaciones candidatas, **no criterios clínicos universales**:

- Cambio de inclinación del tronco entre despegue y paso por rodilla.
- Momento de flexión del codo respecto a la extensión y entrada.
- Desplazamiento horizontal de la barra durante tirón/recepción, si existe tracking.
- Variación observable del bloqueo del codo en recepción overhead.
- Tiempo y desplazamiento de estabilización posteriores a la recepción.

No estimar lordosis, tensión abdominal, presión plantar, fuerza de reacción
del suelo o rotaciones articulares fuera del plano a partir de puntos que no
las representan. No medir «valgo real» desde una vista lateral.
La ausencia de una advertencia **no prueba** que el movimiento sea correcto.

Cada tarjeta debe mostrar fase/timestamp, dato, confianza y acción «Ver frames».
Etiquetas: **observación**, **revisar con entrenador** o **no evaluable**.
No generar una nota global 0–100 en el MVP. Comparaciones entre intentos requieren
el mismo ejercicio, vista y convención de medida; no buscar una silueta ideal única.

### 5.4 Entregables y pruebas específicas

- Adaptador PoseLandmarker desacoplado y testeable con fixtures.
- Reproductor con scrub frame a frame, esqueleto, ángulos y límites de fase.
- Editor manual con trazabilidad; corregir una fase recalcula solo lo afectado.
- Catálogo pequeño de observaciones revisado por un entrenador de halterofilia.
- Validar rodillas, codos y tronco por separado y por vista/fase; contabilizar
  también frames no evaluables. No ocultarlos para mejorar la métrica de error.

## 6. Funcionalidad 2: velocidad, trabajo y potencia

### 6.1 Seguimiento de la barra: propuesta concreta

**MVP semiautomático**, no entrenamiento de una red nueva:

1. Marcar centro del disco/casquillo visible y una región de seguimiento.
2. Introducir una longitud conocida presente en el mismo plano.
   Si se usa un disco, confirmar/medir su diámetro; no asumir que todos miden
   450 mm ni deducir la masa del color.
3. Probar OpenCV Android con puntos característicos + flujo óptico piramidal
   Lucas-Kanade [S11]. Para discos que rotan, evaluar transformación afín parcial
   robusta de los puntos alrededor del centro, no solo su desplazamiento medio.
4. Comprobar error forward/backward, puntos válidos, ajuste geométrico y
   consistencia del centro. Comparar contra matching de plantilla en el spike.
5. Si se pierde la referencia, pedir un nuevo keyframe manual. No convertir
   predicciones de Kalman o interpolaciones de huecos en mediciones.
6. Mostrar la trayectoria sobre el video y permitir revisar/corregir el centro.
   Recalcular filtros y derivadas del tramo afectado.

Adoptar OpenCV solo si el spike acredita coste/precisión aceptables. Medir
incremento de APK, ABIs y compatibilidad de bibliotecas nativas. No asumir que
todos los trackers de OpenCV contrib están incluidos en su artefacto Android.

Un detector automático de barra/discos queda para una segunda etapa. Requiere
datos y licencias compatibles, evaluación y un modelo local; un detector genérico
COCO o MediaPipe Pose no aporta por sí mismo una clase/barra fiable. No copiar
el modelo YOLO del estudio [S15] sin verificar disponibilidad y licencia.

### 6.2 Calibración y marco de referencia

Caso inicial: cámara fija aproximadamente perpendicular al plano de la barra:

```text
metrosPorPixel = longitudConocidaM / longitudObservadaPx
xM = (xPx - origenXPx) * metrosPorPixel
yM = -(yPx - origenYPx) * metrosPorPixel
```

Aplicar antes corrección de orientación, distorsión y vertical. Calibración por
plano/homografía es una ampliación para referencias coplanares conocidas, no
una corrección universal del movimiento en profundidad [S10].

Invalidar la calibración al cambiar zoom, cámara, recorte o estabilización
geométrica. Detectar movimiento del fondo/cámara; en el MVP rechazarlo para
métricas absolutas en vez de corregirlo con una transformación no validada.
La inclinación de la barra y el movimiento fuera del plano pueden hacer que
el extremo observado no represente su centro de masas.

Sin calibración: permitir revisión visual y trayectoria en píxeles; **no m/s
ni Watts**. Las coordenadas de cadera de MediaPipe no solucionan esa carencia.

### 6.3 Cinemática y filtrado

Para dos posiciones métricas válidas y sus tiempos físicos:

```text
dt = (timeUs[i] - timeUs[i-1]) * 1e-6
vIntervalo = (p[i] - p[i-1]) / dt
tIntervalo = (t[i] + t[i-1]) / 2
```

Mantener signo y distinguir:

- Velocidad vertical media de una fase ascendente: `deltaY / duracion`.
- Rapidez media planar: `integral(norm(v) dt) / duracion`.
- Pico de velocidad: máximo de la señal filtrada en una fase definida.
- Velocidad media propulsiva: **fuera del MVP** hasta fijar y validar su
  definición y segmentación por ejercicio; no equivale sin más a velocidad
  positiva o a aceleración positiva.

Para arrancada/cargada informar por tirón/fase, no usar la media de toda la
secuencia con descenso/recepción. Anotar el tiempo del pico y permitir verlo.

En video: ajuste polinómico local de bajo grado sobre timestamps reales para
obtener posición, velocidad y aceleración en el **mismo instante**.
En señal uniforme puede evaluarse Savitzky-Golay; con VFR no aplicar sus
coeficientes estándar como si el intervalo fuera constante.
En directo: filtro causal, como One Euro, con retardo documentado [S09].

La derivación amplifica ruido: con errores independientes de posición de
desviación `sigmaP` y muestreo uniforme, una diferencia simple tiene
`sigmaV ~= sqrt(2)*sigmaP/dt`; la segunda diferencia,
`sigmaA ~= sqrt(6)*sigmaP/dt^2`. Más fps no elimina por sí solo el ruido.
Conservar bruto/filtrado y medir sensibilidad al filtro; no optimizar el
«mejor pico» escogiendo parámetros después de ver el resultado.

### 6.4 Modelo físico de potencia

El producto inicial se llama **potencia externa vertical estimada de la barra**.
No potencia muscular, metabólica ni potencia articular.

Hipótesis: carga de masa conocida, movimiento vertical calibrado, gravedad y
fuerza aplicada por el atleta; sin apoyo en suelo/rack, contactos externos no
modelados ni impacto de recepción dentro del intervalo evaluado.

```text
g = 9.80665 m/s^2
F_aplicada = masaKg * (aceleracionVertical + g)
P_aplicada = F_aplicada * velocidadVertical
P_neta = masaKg * aceleracionVertical * velocidadVertical
P_gravedad_aprox = masaKg * g * velocidadVertical
```

- `P_neta` mide cambio de energía cinética, no incluye el trabajo contra gravedad.
- `P_gravedad_aprox` solo aproxima potencia aplicada cuando la aceleración es
  despreciable; no usarla como fórmula general para un tirón explosivo.
- Usar masa total de barra + discos + elementos incluidos en la carga declarada,
  no peso corporal. Para potencia del sistema atleta/barra se necesita otro modelo.
- Multiplicar fuerza y velocidad alineadas temporalmente, no valores de frames
  o fases distintas.
- Preservar potencia negativa. No aplicar `abs()` para hacerla siempre positiva.
- Si no hay masa, escala, tiempo válido o suficientes muestras, mostrar
  **no disponible** y el motivo, no cero.

Primera salida de potencia: **media por fase** a partir de trabajo/tiempo,
cuando se conocen estados inicial/final válidos:

```text
trabajo = delta(0.5 * masaKg * velocidadVertical^2)
          + masaKg * g * deltaAltura
potenciaMedia = trabajo / duracion
```

Esto evita depender exclusivamente de la segunda derivada muestra a muestra,
pero sigue requiriendo calibración, velocidades de frontera y las hipótesis
del modelo vertical. No incluye traslación horizontal/rotación.
Las curvas instantáneas y picos permanecen experimentales hasta validarse.

Fixtures físicos para implementación:

| Caso | Resultado esperado |
| --- | --- |
| 10 kg, subida a 0,5 m/s, aceleración cero | Potencia aplicada 49,03325 W; potencia neta 0 W |
| Mismo caso descendiendo a -0,5 m/s | Potencia aplicada -49,03325 W |
| 20 kg, 1 m/s y aceleración ascendente 2 m/s² | Potencia aplicada 236,133 W |
| 10 kg, subida de 1 m desde reposo hasta reposo | Trabajo 98,0665 J |
| Carga inmóvil sostenida | Potencia mecánica 0 W; no significa esfuerzo fisiológico nulo |

### 6.5 Presentación y directo

Informe con trayectoria, fase, calibración, masa, método, cobertura válida,
velocidad media y estado de potencia. Unidades visibles y precisión de pantalla
acorde con la validación; no presentar muchos decimales como precisión real.

Después del MVP:

- CameraX `ImageAnalysis.Analyzer` y `STRATEGY_KEEP_ONLY_LATEST`.
- PoseLandmarker `LIVE_STREAM`, callbacks, errores y timestamp de captura.
  No usar `MlKitAnalyzer` para MediaPipe.
- Liberar cada `ImageProxy`; buffers propios para trabajo asíncrono.
  No esperar un callback por cada entrada: MediaPipe puede descartarla.
- Mantener transformaciones análisis-preview y mirroring exactamente una vez
  [S05]. No calcular física dentro de Canvas.
- Directo inicialmente orientado a guía visual. Guardar el video original y
  ofrecer reprocesamiento completo para un informe definitivo.
- Si los gaps impiden estimar aceleración/picos, deshabilitarlos explícitamente.
  «Tiempo real» no implica que se hayan procesado todos los frames de cámara.

## 7. Funcionalidad 3: calculadora de RM

### 7.1 Modos y experiencia de uso

Acceso desde Home y desde un levantamiento en Resultados, conservando las
vistas actuales de Resultados. No añadir una cuarta sección de historial.

**A. Desde una serie realizada**

- Ejercicio/variante, peso total y repeticiones realmente completadas.
- De 2 a 10 repeticiones como rango inicial de estimación.
- Indicar si fue una serie cercana al máximo de repeticiones para esa carga.
  Si quedan repeticiones desconocidas en reserva, advertir la menor
  interpretabilidad; no inventar RIR ni transformar RPE de sesión.
- Una sola repetición no máxima solo demuestra una carga realizada; mostrar
  límite inferior/entrada insuficiente, no etiquetarla como 1RM medido.
- No recomendar realizar una repetición fallida para validar la entrada.

**B. Desde un 1RM conocido**

- Carga, ejercicio, fecha y confirmación «máximo conocido para esta variante».
- Entrada manual o seleccionada del historial y confirmada.
- Si solo es el mayor peso registrado, etiquetar **mejor carga registrada**,
  no máximo fisiológico demostrado.

**C. Tabla de objetivos**

- Filas rápidas: 1, 2, 3, 4, 5, 6, 8 y 10RM.
- Combinaciones personalizadas dentro de 1–15 repeticiones; 11–15 en modo
  exploratorio con aviso claro y fuera del rango recomendado inicial.
- Tabla independiente de porcentajes configurables de 1RM, entre >0 y 100%.
  Una carga al 80% no garantiza un número individual de repeticiones.
- Para snatch/clean/jerk, abrir por defecto porcentajes de máximo conocido;
  nRM por fórmulas requiere aviso de extrapolación no validada.

### 7.2 Fórmulas, inversas y caso de una repetición

`w`: carga en kg; `r`: repeticiones confirmadas; `M`: 1RM de entrada o estimado;
`n`: repeticiones objetivo.

| Método | Estimación desde serie | Carga objetivo |
| --- | --- | --- |
| Epley | `M = w * (1 + r/30)` para `r >= 2` | `w_n = M / (1 + n/30)` para `n >= 2` |
| Brzycki | `M = w * 36 / (37-r)` | `w_n = M * (37-n) / 36` |

Reglas imprescindibles:

1. Para un **1RM conocido**, `M = w` y `w_1 = M`. No aplicar el factor de Epley
   a una repetición para producir artificialmente 103,33% de la carga.
2. Usar la misma fórmula para estimar y convertir a nRM. Cambiar de fórmula
   recalcula desde la entrada original, no desde un resultado ya redondeado.
3. La inversa debe devolver la carga original cuando `n = r`, dentro de
   tolerancia numérica y antes de redondear.
4. No admitir `r` o `n` cero, negativos, fraccionarios o fuera del rango del
   producto. No dejar llegar Brzycki a la singularidad de 37 repeticiones.
5. El máximo conocido y los e1RM no se mezclan en una única serie de PR.
6. Mostrar nombre del método y «estimación». Comparar Epley/Brzycki es útil,
   pero su dispersión **no es un intervalo estadístico de confianza**.

Lombardi (`M = w * r^0.10`) se documenta como alternativa encontrada [S21],
pero no se añade al MVP para evitar opciones sin beneficio validado.
Los coeficientes por ejercicio de Omni no se incorporan sin verificar su
procedencia primaria y condiciones de aplicación.

### 7.3 Ejemplos verificables

Cálculos sin redondear a discos; valores mostrados a tres decimales:

| Entrada | Método | 1RM/e1RM kg | 3RM kg | 5RM kg | 10RM kg |
| --- | --- | ---: | ---: | ---: | ---: |
| Serie confirmada de 100 kg × 5 | Epley | 116,667 | 106,061 | 100,000 | 87,500 |
| Serie confirmada de 100 kg × 5 | Brzycki | 112,500 | 106,250 | 100,000 | 84,375 |
| 1RM conocido de 100 kg | Epley | 100,000 | 90,909 | 85,714 | 75,000 |
| 1RM conocido de 100 kg | Brzycki | 100,000 | 94,444 | 88,889 | 75,000 |

Las diferencias son una razón para mostrar el método, no para seleccionar
siempre el mayor resultado. Ninguna fila garantiza que el atleta pueda completar
esas repeticiones hoy.

### 7.4 Unidades, carga de barra y validación

- Usar la conversión existente: `kg = lb * 0.45359237`.
- Persistir valor canónico sin redondeo; convertir solamente al presentar.
- Admitir coma decimal en ES/CA/IT conforme al parser del proyecto.
  Rechazar NaN, infinito, pesos no positivos y valores fuera del rango admitido.
- Separar «estimación matemática» de «carga montable».
- Redondeo montable por defecto hacia abajo, con incremento configurable.
  Si se indica masa de barra `b` e incremento total `q`:
  `b + floor((objetivo - b)/q) * q`, siempre que `objetivo >= b`.
  Si no cabe la barra, mostrar que no existe una carga montable con esa configuración.
- El incremento total no es el incremento de un solo lado. No mostrar
  distribución de discos sin conocer inventario y montaje simétrico.
- No redondear cada paso ni mezclar kg/lb al cambiar preferencias.
- Guardar cálculos solo por acción explícita y con ejercicio exacto;
  front squat, back squat, power clean y squat clean no son intercambiables.

### 7.5 Implementación y pruebas

- Motor puro en `:core:domain`: estimar, invertir, porcentajes, convertir y redondear.
- Pantalla Compose pequeña, método visible y errores de campo accesibles.
- `ConfirmedLiftSet` para datos confirmados; no reutilizar una prescripción como
  serie realizada. Historial de cálculos separado de `TrainingResult`.
- Pruebas de fixtures anteriores, identidad, monotonía, ida/vuelta, cambio de
  unidad, coma decimal, validación, redondeo y conservación de fuente/método.
- Casos de integración desde récords con repeticiones desconocidas, varias
  cargas por bloque, resultados antiguos y variantes olímpicas.

## 8. Validación: criterios de salida, no promesas de precisión

### 8.1 Conjunto de evaluación

Piloto propuesto: al menos 20 deportistas y 300 clips, procurando 100 por
movimiento principal, variación de carga, proporciones, ropa, iluminación y
oclusiones. Es una propuesta logística, no un cálculo de potencia estadística.
Revisar tamaño y precisión de intervalos antes de hacer afirmaciones públicas.

- Consentimiento específico para grabación/anotación; almacenamiento local
  controlado. No subir videos de usuarios ni incorporarlos automáticamente al repo.
- Separar desarrollo/validación por **deportista**, no por frames del mismo video.
  Reservar un conjunto final que no se use para ajustar reglas o filtros.
- Dos revisores de halterofilia para fases/observaciones y resolución documentada
  de discrepancias. Referencia de ángulos 2D anotada en la misma vista; para
  afirmaciones 3D, referencia instrumental 3D independiente.
- Para velocidad: transductor validado o sistema óptico sincronizado, con
  magnitud comparable. Kinovea sirve de contraste manual, no sustituye por sí
  solo a la referencia instrumental para todas las afirmaciones.
- Para potencia: protocolo de referencia independiente con fuerza/cinemática
  sincronizadas y el mismo sistema físico. Si la referencia también deriva
  potencia de cinemática, declararlo: no llamarla fuerza directamente medida.
- Reportar sesgo, MAE/RMSE, límites de acuerdo, cobertura/no detecciones,
  repetibilidad e intervalos. Correlación alta por sí sola no acredita acuerdo.

### 8.2 Objetivos propuestos

Estos valores deben ratificarse en el spike y congelarse antes del conjunto
final; no se cambian después para hacer pasar resultados.

| Área | Objetivo de salida propuesto | Si no se alcanza |
| --- | --- | --- |
| RM | Fixtures e invariantes con tolerancia `1e-9` en dominio; casos UI/unidades deterministas | No publicar el cálculo afectado |
| Ángulos proyectados | MAE <= 5° y P95 de error absoluto <= 10° por articulación/vista evaluada | Mantener edición/revisión manual y ocultar observaciones automáticas afectadas |
| Límites automáticos de fase | Error mediano <= 100 ms frente a consenso, con distribución completa y cobertura reportadas | Mantener límites manuales como modo principal |
| Velocidad vertical media | MAE <= 0,05 m/s y límites de acuerdo del 95% dentro de ±0,10 m/s, por movimiento/rango probado | Mostrar tracking visual, no declarar medición apta para VBT |
| Potencia media | Para `abs(P_ref) >= 100 W`: sesgo relativo absoluto <= 5% y NRMSE <= 10%, normalizado por media de `abs(P_ref)`; por debajo, MAE <= 20 W | Mantener Watts experimentales/no disponibles; no inferirlos de una velocidad media aparentemente válida |
| Picos de velocidad/potencia | Protocolo específico y criterios predefinidos antes de habilitarlos | Ocultos por defecto; no heredan la validación de medias |
| Recursos | Memoria sin crecimiento proporcional a todos los frames decodificados, cancelación/reanudación sin fugas; medir APK, consumo y temperatura | Reducir resolución/modelo explícitamente o limitar capacidades |
| Directo | Objetivo inicial >= 15 resultados de pose/s y latencia P95 <= 200 ms en dispositivo de referencia declarado | Guía visual reducida y reprocesamiento VIDEO; no habilitar picos por cumplir este objetivo |
| Autocontención de las tres funciones | Primera ejecución de esos recorridos con ambos modelos incluidos; modo avión **y** red activa monitorizada, sin descargas, envíos ni llamadas externas originadas por las nuevas funciones/SDKs | Bloquea anunciar estas funciones como locales y sin compartir; protocolo 8.4 |

No trasladar umbrales de velocidad validados en movimientos lentos a un segundo
tirón explosivo. Distinguir precisión de medición, coincidencia con un entrenador
y predicción de riesgo: este proyecto no valida la tercera.

### 8.3 Casos técnicos obligatorios

- VFR, PTS duplicados/no crecientes, B-frames, orientación 0/90/180/270,
  cámara lenta editada, video truncado, codec no soportado y acceso URI revocado.
- Múltiples personas, cuerpo/barra ocultos, movimiento fuera de plano,
  pérdida de tracking, cámara móvil y cambio de escala.
- Permisos denegados/revocados, segundo plano, rotación de pantalla, proceso
  terminado, poco almacenamiento y cancelación durante inferencia/guardado.
- Overlay Fit/Crop, espejo frontal y reproducción alineada por timestamp.
  No generar efectos sobre un frame distinto al medido.
- Modelos ausentes/corruptos, incompatibilidad GPU, arm64 y dispositivos de 16 KB
  de página de memoria [S07]. No asumir compatibilidad por compilar.
- Migraciones Room y borrado/retención; informes antiguos con versiones de
  algoritmo anteriores; sin alterar Health Connect, GPS, pagos, mapas,
  compartir o competición. Los nuevos datos no aparecen en sus intercambios.

### 8.4 Aceptación: nuevas funciones offline y sin envío de datos

No dar esta propiedad por verificada por un test de dominio o una sesión
previamente inicializada. Se evalúan los nuevos recorridos, no se exige
reestructurar ni certificar como offline todas las funciones existentes.

1. **Artefacto final:** inspeccionar APK release firmado, manifiesto fusionado
   y el cambio de dependencias. Los nuevos SDKs no aportan transporte remoto,
   inicializadores ni jobs de telemetría. Revisar DEX, `.so` y transitivas
   añadidas. La existencia de permisos o SDKs previos para otras funciones no
   es un fallo de esta prueba; sí lo es invocarlos desde el nuevo pipeline.
2. **Inventario completo:** verificar hashes/tamaños de Heavy, Full y Lite, runtime
   para cada ABI soportada, tutoriales, reglas, textos y licencias nuevos.
   Recursos compartidos presentes desde instalación, sin assets on-demand.
   Inspeccionar APK instalado, no solo fuentes.
3. **Primera ejecución sin red:** sin caché/modelos previos ni cuenta necesaria
   para estas pantallas; fixture local por USB/adb y modo avión. Probar RM,
   captura/selección propia, VIDEO, LIVE_STREAM CPU, tracking/calibración,
   ángulos, velocidad/potencia válidas y consulta/guardado privado del informe.
   Probar además el módulo de análisis en un host de test AOSP sin GMS, Play
   Store ni Health Connect para acreditar que no depende de ellos.
4. **Ausencia de intentos:** repetir con red disponible y monitorizada,
   correlacionando llamadas, jobs, logs y proveedores delegados con los nuevos
   recorridos. Cero solicitudes DNS/HTTP/socket, descargas delegadas o retries
   de telemetría **originados por ellos o sus SDKs**. Un contador del UID entero
   no distingue funciones heredadas: combinar pruebas de módulo aislado con
   trazas de integración. Modo avión por sí solo oculta intentos fallidos.
5. **No compartir:** comprobar que videos, landmarks, informes, cargas de
   entrada y estimaciones nuevas no aparecen en exportadores, backups,
   sincronización, eventos analíticos, herramientas de IA ni URI grants.
   No registrar esos datos en logs. Repetir después de background, cierre,
   reinicio y recuperación de trabajos para detectar envíos diferidos.
6. **Fallos locales:** revocar permisos, denegar galería, agotar espacio,
   corromper/retirar un modelo en build de prueba y deshabilitar GPU.
   Errores claros; sin descarga, apertura de tienda, red ni fallback opaco.
   Permisos de notificación/foreground tratados según API, sin notificaciones push.
7. **Compatibilidad real:** RM en la base actual; visión en API 28 y recientes,
   ABIs publicadas y dispositivos
   4/16 KB, CPU completa y GPU solo donde aprobada. Probar release con R8,
   no solo debug. Medir tiempo de primera carga, FPS, latencia, RAM, temperatura,
   tamaño instalado y crecimiento/limpieza de archivos.
8. **Actualización y conservación:** paquete habitual y migraciones no destructivas,
   diario/RM/informes locales accesibles y borrado efectivo. Actualizar modelo
   solo mediante paquete completo versionado; conservar procedencia de informes
   anteriores. No perder atribuciones al aplicar shrinking/packaging.

Salida de QA: inventario de artefactos y hashes, dependencias añadidas, reporte
de APK, matriz API/ABI/modelo/delegado, pruebas de exclusión de datos y observación
de red atribuida a las nuevas funciones. No basta «no hubo tráfico en diez
segundos»: comprobar también inicialización y trabajos diferidos del SDK.

## 9. Backlog y secuencia de entrega

Estimaciones de **esfuerzo orientativo**, no compromiso de calendario:
un Android senior, apoyo puntual de QA y un entrenador revisor disponible.
No incluyen esperas de captación, consentimiento o acceso a laboratorio.

| Fase | Dependencias | Trabajo y entregable | Esfuerzo |
| --- | --- | --- | --- |
| P0. Spike y contrato de medición | Ninguna | Fixtures, modelos/dependencias/16 KB, prueba de decodificación y tracking, protocolo y dispositivos de referencia | 5–8 días |
| P0-MP. SDK MediaPipe autocontenido | Revisión/hash y toolchain fijados en P0 | Compilar core/vision/JNI sin logging remoto, resolver transitivas/licencias y probar modelos/API/ABI/R8; artefactos reproducibles locales | 4–8 días |
| P1. RM utilizable | Confirmar contrato de inputs; independiente del CV | Motor, tabla, pantalla, unidades, confirmación histórica y pruebas; primera entrega | 4–6 días |
| P2. Infraestructura de análisis | P0 + P0-MP | Módulo, selector/copia local, PTS, Worker, persistencia privada, player/Canvas y exclusión de intercambios | 7–10 días |
| P3. Técnica asistida | P2 | Pose, ángulos, editor de fases, observaciones revisadas y fixtures | 8–12 días |
| P4. Barra y velocidad | P2 + spike de tracking | Calibración, tracking/corrección, curvas, métricas por fase y validación | 8–12 días |
| P5. Trabajo y potencia | P4 + protocolo físico aceptado | Media energética, señales alineadas, supuestos visibles y validación independiente | 5–8 días |
| P6. Integración y aceptación | P1/P3/P4; P5 solo si pasa su gate | Protocolo 8.4 limitado a las tres funciones, ausencia de envío de datos, accesibilidad, idiomas, migraciones y conjunto final | 10–15 días |
| P7. Cámara LIVE_STREAM | P2/P3/P4 estabilizados | Backpressure, callbacks, recursos, preview y reprocesamiento de grabación | 6–10 días |

Total indicativo con trabajo secuencial: **57–89 días de ingeniería**, unas
12–18 semanas de trabajo a tiempo completo, más esperas de validación.
Incluye **4–8 días adicionales** frente a los 53–81 originales para el SDK
sin telemetría. No incluye ni requiere aislamiento global de la app,
reemplazo de GPS o variantes nuevas. Reestimar tras P0 si aparecen
incompatibilidades de toolchain, licencias o bibliotecas nativas; no esconder
ese trabajo bajo «añadir una dependencia».
P1 y parte de P0 pueden solaparse si hay capacidad adicional.
P3 y P4 comparten infraestructura, pero no necesitan esperar mutuamente toda su UI.

Entregas:

1. **RM independiente**, sin nuevas dependencias de visión, servicios ni envío
   de entradas/estimaciones; prueba offline y de exclusión de intercambios.
2. **Beta de video:** revisión manual + pose/ángulos + tracking/calibración.
3. **Velocidad validada**, limitada a configuraciones que superen el protocolo.
4. **Potencia media** únicamente tras su gate; no retrasar RM o técnica si falla.
5. **Directo** y automatización avanzada después, mediante capacidades/flags
   explícitos y sin cambiar el significado de informes anteriores.

Las entregas incrementales no se anuncian como las tres funcionalidades completas:
el paquete final solicitado incluye P5 y P7 aprobados. Si falla validación de
potencia o directo, se declara la limitación pendiente; que RM funcione offline
no acredita haber completado todo el alcance.

### Comandos previstos al implementar

Desde `apps\android`, comenzar por pruebas focalizadas del código cambiado:

```powershell
.\gradlew.bat :core:domain:test :core:model:test
.\gradlew.bat :feature:workouts:testDebugUnitTest
```

Tras crear el módulo propuesto:

```powershell
.\gradlew.bat :feature:analysis:testDebugUnitTest :feature:analysis:lintDebug
```

Mantener la puerta de CI existente al integrar:

```powershell
.\gradlew.bat lintDebug testDebugUnitTest :core:domain:test :core:domain:jacocoTestCoverageVerification :core:model:test :app:detekt ktlintCheck :app:assembleDebug --no-daemon
```

No se introducen flavors. Añadir inspección del módulo nuevo y de su integración
release; ejemplos futuros para después de crear `:feature:analysis`:

```powershell
.\gradlew.bat :feature:analysis:dependencies --configuration releaseRuntimeClasspath
.\gradlew.bat :feature:analysis:dependencyInsight --dependency transport-runtime --configuration releaseRuntimeClasspath
.\gradlew.bat :feature:analysis:connectedDebugAndroidTest
.\gradlew.bat :app:assembleRelease :app:lintRelease
```

El `dependencyInsight` del módulo nuevo debe confirmar ausencia, no una exclusión
con referencias colgantes. Comprobar transitivas e inicializadores incorporados,
assets/hashes, licencias y ELF/ZIP de 16 KB en el APK final. Firmar e inspeccionar
también release y ejecutar el protocolo 8.4; un test instrumentado debug no lo
sustituye. No exigir retirar permisos o bibliotecas usados por otros features.

Ampliar después las pruebas instrumentadas con el nuevo módulo y ejecutar las
de base de datos/app/share existentes. Las pruebas sintéticas no sustituyen
videos/dispositivos reales ni la validación biomecánica.
**Estos comandos son parte del plan: no se ejecutaron builds Android al redactarlo.**

## 10. Decisiones tomadas y puertas abiertas

Decisiones propuestas:

- Solo las tres funciones nuevas: cómputo/datos locales, sin servidores,
  proveedores auxiliares, descarga inicial ni compartición de sus datos.
- Sin variantes nuevas ni cambios a GPS, mapas, pagos, cuentas o Health Connect.
- MediaPipe compilado de fuentes con factory dummy; AAR Maven 1.2.3 no aprobado
  sin cambios. Heavy predeterminado por petición del usuario; Full/Lite incluidos
  como alternativas explícitas. CPU completa; no forzar GPU para ocultar fallos.
- Modelos, ayuda, reglas, textos y avisos legales nuevos dentro del paquete;
  reutilizar recursos locales existentes.
- Entrada local y resultados privados; sin integrar informes/RM a compartir,
  sincronización, backups o herramientas de IA.
- Un módulo de análisis; RM reutiliza dominio/UI existentes.
- Video importado antes de directo; fases corregibles antes de clasificación total.
- Barra calibrada para m/s; potencia externa vertical, no potencia humana total.
- Epley y Brzycki transparentes; máximos conocidos separados de estimaciones.
- Nada se convierte automáticamente en un resultado deportivo o récord oficial.
- No copiar UI, tablas propietarias, videos o modelos sin licencia compatible.

Por resolver con evidencia durante P0, antes de comprometer precisión:

1. Cerrar aceptación de integración MediaPipe/OpenCV y de los tres modelos
   en las plataformas objetivo; las licencias de pesos ya están verificadas.
   Validar especialmente memoria/latencia de Heavy, sin confundirlas con exactitud.
2. Trackers y parámetros de filtrado que realmente funcionen en el conjunto objetivo.
3. Referencia instrumental disponible y protocolo aceptado para potencia.
4. Reglas de técnica revisadas por entrenador para cada variante/vista.
5. Política concreta de retención y límites tras medir almacenamiento y rendimiento.

Estos puntos de visión no bloquean implementar RM. Cada nueva función debe
superar sus pruebas offline y de ausencia de envíos. La validación física bloquea
anunciar medición biomecánica validada o activar picos de potencia.

## 11. Fuentes consultadas

Los enlaces documentan investigación; no son dependencias de red de la app.
Las fórmulas y decisiones se explican de forma original, sin reproducir artículos.

| Ref. | Fuente | Tipo / alcance consultado |
| --- | --- | --- |
| [S01] | Google, Pose Landmarker | Especificación oficial: modelos, modos y coordenadas |
| [S02] | PoseLandmarker Java API | Contrato Android/Kotlin |
| [S03] | Android CameraX ImageAnalysis | Backpressure, recursos y lifecycle |
| [S04] | Android MediaCodec.BufferInfo | `presentationTimeUs` en microsegundos |
| [S05] | Android CameraX Transform output | Transformación análisis-preview |
| [S06] | Android WorkManager long-running workers | Restricciones, foreground y cuotas |
| [S07] | Android, soporte de páginas de 16 KB | Compatibilidad de SDKs nativos |
| [S08] | Kotlin, Flow | Streams, productores y consumidores |
| [S09] | Casiez, Roussel y Vogel, One Euro Filter | Autores originales; ruido, retardo y ajuste |
| [S10] | Kinovea, Calibration mechanisms | Calibración por línea/plano y límites 3D |
| [S11] | OpenCV, Object Tracking | APIs de seguimiento; revisar bindings/artefacto Android en P0 |
| [S12] | Everett, *Dial in the Phases of the Snatch & Clean* | Referencia de entrenador, no estudio de validación |
| [S13] | Heliyon 2024, *Exercise quantification from single camera view markerless 3D pose estimation* | Artículo abierto; otro modelo, no validación de MediaPipe |
| [S14] | Sensors 2024, *Accuracy Evaluation of 3D Pose Reconstruction Algorithms… with MediaPipe Pose* | Artículo abierto; contraste monocular/estéreo |
| [S15] | Shah y colaboradores, SN Computer Science 2026, DOI 10.1007/s42979-026-04875-z | Resumen institucional; dataset pequeño de snatch |
| [S16] | Renner y colaboradores, PLOS ONE 2024, DOI 10.1371/journal.pone.0313919 | Validación comparativa de apps en powerlifting |
| [S17] | Martínez-Cava y colaboradores, PLOS ONE 2020, DOI 10.1371/journal.pone.0232465 | Fiabilidad tecnológica; página con enlace a corrección |
| [S18] | Banyard y colaboradores, 2017, DOI 10.1123/ijspp.2016-0627 | Resumen institucional sobre velocidad/fuerza/potencia en squat |
| [S19] | Nuzzo y colaboradores, Sports Medicine, publicación online 2023 / volumen 2024, DOI 10.1007/s40279-023-01937-7 | Metarregresión REPS–%1RM y variabilidad |
| [S20] | Strength Level, One Rep Max Calculator | Comparativa de UX y tabla, no validación interna |
| [S21] | Calculator.net, One Rep Max Calculator | Explicaciones de Epley, Brzycki y Lombardi |
| [S22] | Omni Calculator, One Rep Max | Explicaciones de Epley y coeficientes por ejercicio |
| [S23] | Google, MediaPipe Android setup | minSdk documentado, assets y delegados |
| [S24] | OpenCV 4.13.0, Android development | AAR Maven y carga local sin OpenCV Manager |
| [S25] | Android, shared media storage | MediaStore, permisos y acceso local |
| [S26] | Android Photo Picker | Proveedores cloud y disponibilidad; no garantiza entrada siempre local |
| [S27] | Android App Bundle | Publicación/splits frente a un APK autónomo |
| [S28] | Android manifest merger | Fusión y eliminación de permisos/componentes de librerías |
| [S29] | Android supported media formats | Contrato de formatos/codecs del sistema |
| [S30] | Android, dependencias de build | Catálogo, transitivas y versiones fijadas |
| [S31] | Google Maven, tasks-vision 1.2.3 POM | Dependencias publicadas; no certificación offline |
| [S32] | Google Maven, tasks-core 1.2.3 POM | Transitivas DataTransport; AAR inspeccionado adicionalmente |
| [S33] | MediaPipe core/BUILD, revisión fijada | Generación de factory dummy y flag de logging |
| [S34] | MediaPipe TasksStatsDummyLogger, revisión fijada | Logger oficial sin envíos |
| [S35] | MediaPipe macro de empaquetado AAR, revisión fijada | Inclusión condicional de dependencias de logging |
| [S36] | Google, bundle Pose Lite float16/1 | Archivo oficial y componentes verificados; licencia archivada |
| [S37] | Google, bundle Pose Full float16/1 | Archivo oficial y componentes verificados; licencia archivada |
| [S38] | Google, bundle Pose Heavy float16/1 | Archivo oficial y componentes verificados; 30.664.242 bytes |
| [S39] | Google, Model Card BlazePose GHUM 3D | Nombra los tres modelos y declara Apache-2.0 para los pesos; no es una inferencia desde el SDK |
| [S40] | MediaPipe en Kaggle, landmark-heavy | Corroboración de licencia de pesos Heavy; TFJS distinto del contenedor TFLite distribuido |

La evidencia estática de SDK/artefactos no sustituye una prueba de la futura
build propia. Los enlaces de código fijan la revisión consultada; las páginas
de documentación pueden cambiar. No se afirma haber ejecutado el protocolo 8.4.

[S01]: https://developers.google.com/edge/mediapipe/solutions/vision/pose_landmarker
[S02]: https://developers.google.com/edge/api/mediapipe/java/com/google/mediapipe/tasks/vision/poselandmarker/PoseLandmarker
[S03]: https://developer.android.com/media/camera/camerax/analyze
[S04]: https://developer.android.com/reference/android/media/MediaCodec.BufferInfo
[S05]: https://developer.android.com/media/camera/camerax/transform-output
[S06]: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/long-running
[S07]: https://developer.android.com/guide/practices/page-sizes
[S08]: https://kotlinlang.org/docs/coroutines-flow.html
[S09]: https://gery.casiez.net/1euro/
[S10]: https://www.kinovea.org/help/en/measurement/calibration.html
[S11]: https://docs.opencv.org/4.13.0/dc/d6b/group__video__track.html
[S12]: https://www.catalystathletics.com/article/2189/Dial-in-the-Phases-of-the-Snatch-Clean/
[S13]: https://pmc.ncbi.nlm.nih.gov/articles/PMC10951609/
[S14]: https://pmc.ncbi.nlm.nih.gov/articles/PMC11644880/
[S15]: https://digitalcommons.sacredheart.edu/pthms_exscifac/97/
[S16]: https://pmc.ncbi.nlm.nih.gov/articles/PMC11575817/
[S17]: https://journals.plos.org/plosone/article?id=10.1371/journal.pone.0232465
[S18]: https://dc.etsu.edu/etsu-works/10542/
[S19]: https://pmc.ncbi.nlm.nih.gov/articles/PMC10933212/
[S20]: https://strengthlevel.com/one-rep-max-calculator
[S21]: https://www.calculator.net/one-rep-max-calculator.html
[S22]: https://www.omnicalculator.com/sports/one-rep-max
[S23]: https://developers.google.com/edge/mediapipe/solutions/setup_android
[S24]: https://docs.opencv.org/4.13.0/d5/df8/tutorial_dev_with_OCV_on_Android.html
[S25]: https://developer.android.com/training/data-storage/shared/media
[S26]: https://developer.android.com/training/data-storage/shared/photo-picker
[S27]: https://developer.android.com/guide/app-bundle
[S28]: https://developer.android.com/build/manage-manifests
[S29]: https://developer.android.com/media/platform/supported-formats
[S30]: https://developer.android.com/build/dependencies
[S31]: https://dl.google.com/dl/android/maven2/com/google/mediapipe/tasks-vision/1.2.3/tasks-vision-1.2.3.pom
[S32]: https://dl.google.com/dl/android/maven2/com/google/mediapipe/tasks-core/1.2.3/tasks-core-1.2.3.pom
[S33]: https://github.com/google-ai-edge/mediapipe/blob/8317ba78778738ba90a521e7e4580a2ba0129c81/mediapipe/tasks/java/com/google/mediapipe/tasks/core/BUILD
[S34]: https://github.com/google-ai-edge/mediapipe/blob/8317ba78778738ba90a521e7e4580a2ba0129c81/mediapipe/tasks/java/com/google/mediapipe/tasks/core/logging/TasksStatsDummyLogger.java
[S35]: https://github.com/google-ai-edge/mediapipe/blob/8317ba78778738ba90a521e7e4580a2ba0129c81/mediapipe/tasks/java/com/google/mediapipe/tasks/mediapipe_tasks_aar.bzl
[S36]: https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task
[S37]: https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/1/pose_landmarker_full.task
[S38]: https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_heavy/float16/1/pose_landmarker_heavy.task
[S39]: https://storage.googleapis.com/mediapipe-assets/Model%20Card%20BlazePose%20GHUM%203D.pdf
[S40]: https://www.kaggle.com/models/mediapipe/blazepose-3d/TfJs/landmark-heavy/2
