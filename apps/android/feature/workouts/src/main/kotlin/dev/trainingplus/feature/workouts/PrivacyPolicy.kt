package dev.trainingplus.feature.workouts

/**
 * The app's privacy policy, shown in Settings › Privacy policy and kept identical to the public copy in
 * `apps/site/{en,es,ca,it}/privacy.html` (the URL entered in Play Console). Update them together.
 */
internal object PrivacyPolicy {
    const val CONTACT_NAME = "OpenTraining+ Support"
    const val CONTACT_EMAIL = "opentrainingplus@gmail.com"
    const val LAST_UPDATED_EN = "4 December 2026"
    const val LAST_UPDATED_ES = "4 de diciembre de 2026"
    const val LAST_UPDATED_CA = "4 de desembre de 2026"
    const val LAST_UPDATED_IT = "4 dicembre 2026"
}

internal data class PolicySection(
    val id: String,
    val title: String,
    val paragraphs: List<String>,
)

@Suppress("LongMethod")
internal fun privacyPolicy(spanish: Boolean): List<PolicySection> {
    fun t(
        en: String,
        es: String,
    ) = wording(spanish, en, es)
    val contact = "${PrivacyPolicy.CONTACT_NAME}, ${PrivacyPolicy.CONTACT_EMAIL}"
    return listOf(
        PolicySection(
            "summary",
            t("Summary", "Resumen"),
            listOf(
                t(
                    "OpenTraining+ works offline: your training data stays on your phone. " +
                        "We run no servers that receive your data, and the app has no ads, analytics or tracking.",
                    "OpenTraining+ funciona sin conexión: tus datos de entrenamiento se quedan en tu teléfono. " +
                        "No tenemos servidores que reciban tus datos y la app no tiene anuncios, analítica ni rastreo.",
                ),
            ),
        ),
        PolicySection(
            "device",
            t("Data stored on your phone", "Datos guardados en tu teléfono"),
            listOf(
                t(
                    "Your local account (name, birthdate, sex, body weight, units and language), workouts, results, personal records, " +
                        "programs, GPS routes, scanned workout photos and competition recording details.",
                    "Tu cuenta local (nombre, fecha de nacimiento, sexo, peso corporal, unidades e idioma), entrenamientos, resultados, " +
                        "marcas personales, programas, rutas GPS, fotos de entrenamientos escaneados " +
                        "y datos de grabaciones de competición.",
                ),
                t(
                    "This data is not included in Android cloud backups. Export it from Settings › Data & sharing, " +
                        "or delete it with Delete all local data. Uninstalling the app also deletes it.",
                    "Estos datos no se incluyen en las copias de seguridad en la nube de Android. Expórtalos desde Ajustes › Datos y " +
                        "compartir, o bórralos con Borrar todos los datos locales. Desinstalar la app también los borra.",
                ),
            ),
        ),
        healthPrivacySection(if (spanish) "es" else "en"),
        PolicySection(
            "location",
            t("Location", "Ubicación"),
            listOf(
                t(
                    "When you start GPS tracking, the app uses your precise location only while that session is active and shows a " +
                        "notification. It never uses location in the background otherwise. Routes are saved only on your phone.",
                    "Cuando inicias el seguimiento GPS, la app usa tu ubicación precisa " +
                        "solo mientras la sesión está activa y muestra una " +
                        "notificación. Nunca usa la ubicación en segundo plano fuera de eso. " +
                        "Las rutas solo se guardan en tu teléfono.",
                ),
                t(
                    "Location is obtained through Google Play services, which is covered by Google's Privacy Policy " +
                        "(policies.google.com/privacy).",
                    "La ubicación se obtiene mediante los servicios de Google Play, sujetos a la Política de privacidad de Google " +
                        "(policies.google.com/privacy).",
                ),
            ),
        ),
        PolicySection(
            "camera",
            t("Camera and microphone", "Cámara y micrófono"),
            listOf(
                t(
                    "The camera is used only when you scan a workout or record a competition video; the microphone only records audio " +
                        "for those videos. Text in scanned photos is read on your phone. The app never uploads photos or videos.",
                    "La cámara solo se usa cuando escaneas un entrenamiento o grabas un vídeo de competición; el " +
                        "micrófono solo graba el " +
                        "audio de esos vídeos. El texto de las fotos se lee en tu teléfono. La app nunca sube fotos ni vídeos.",
                ),
            ),
        ),
        PolicySection(
            "maps",
            t("Maps", "Mapas"),
            listOf(
                t(
                    "To draw your route on a map, the app downloads map images from OpenStreetMap (tile.openstreetmap.org). Like any " +
                        "website, these requests reveal your IP address and the map area shown, never your route or account. See the " +
                        "OpenStreetMap Foundation Privacy Policy (osmfoundation.org/wiki/Privacy_Policy).",
                    "Para dibujar tu ruta en un mapa, la app descarga imágenes de OpenStreetMap " +
                        "(tile.openstreetmap.org). Como cualquier " +
                        "web, estas solicitudes revelan tu dirección IP y la zona del mapa mostrada, " +
                        "nunca tu ruta ni tu cuenta. Consulta la " +
                        "Política de privacidad de la OpenStreetMap Foundation (osmfoundation.org/wiki/Privacy_Policy).",
                ),
            ),
        ),
        PolicySection(
            "sharing",
            t("Sharing and AI prompts", "Compartir y prompts de IA"),
            listOf(
                t(
                    "Data leaves your phone only when you choose to share it: an image, video, export file or AI prompt that you send " +
                        "to another app. The app does not contain or connect to any AI. " +
                        "Once shared, the receiving app's policy applies.",
                    "Los datos solo salen de tu teléfono cuando decides compartirlos: " +
                        "una imagen, vídeo, archivo exportado o prompt de IA " +
                        "que envías a otra app. La app no incluye ni se conecta a ninguna IA. " +
                        "Al compartir, se aplica la política de esa app.",
                ),
            ),
        ),
        PolicySection(
            "tips",
            t("Optional tips", "Propinas opcionales"),
            listOf(
                t(
                    "Tips are processed entirely by Google Play. We never see your payment details; Google provides us only an order " +
                        "record, as for any Play purchase. Tips unlock nothing.",
                    "Las propinas las procesa íntegramente Google Play. Nunca vemos tus datos de pago; Google solo nos facilita un " +
                        "registro del pedido, como en cualquier compra en Play. Las propinas no desbloquean nada.",
                ),
            ),
        ),
        PolicySection(
            "children",
            t("Children", "Menores"),
            listOf(
                t(
                    "The app is not directed at children under 13 and does not knowingly collect their data.",
                    "La app no está dirigida a menores de 13 años y no recoge sus datos de forma consciente.",
                ),
            ),
        ),
        PolicySection(
            "rights",
            t("Your rights and contact", "Tus derechos y contacto"),
            listOf(
                t(
                    "All your data is on your phone and under your control: you can view, export or delete it at any time. " +
                        "Questions: $contact.",
                    "Todos tus datos están en tu teléfono y bajo tu control: puedes verlos, exportarlos o borrarlos cuando quieras. " +
                        "Consultas: $contact.",
                ),
                t(
                    "If this policy changes, we will update it here and in the app. Last updated: ${PrivacyPolicy.LAST_UPDATED_EN}.",
                    "Si esta política cambia, la actualizaremos aquí y en la app. Última actualización: ${PrivacyPolicy.LAST_UPDATED_ES}.",
                ),
            ),
        ),
    )
}
