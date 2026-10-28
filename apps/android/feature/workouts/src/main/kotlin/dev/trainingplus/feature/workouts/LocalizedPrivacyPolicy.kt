package dev.trainingplus.feature.workouts

import dev.trainingplus.core.model.AppLanguage

internal fun privacyPolicy(language: AppLanguage): List<PolicySection> =
    when (language.tag) {
        "ca" -> catalanPrivacyPolicy()
        "it" -> italianPrivacyPolicy()
        else -> privacyPolicy(language.tag == "es")
    }

private fun catalanPrivacyPolicy(): List<PolicySection> =
    listOf(
        PolicySection(
            "summary",
            "Resum",
            listOf(
                "OpenTraining+ funciona sense connexió: les teves dades d'entrenament es queden al teu telèfon. " +
                    "No tenim servidors que rebin les teves dades i l'app no té anuncis, analítica ni seguiment.",
            ),
        ),
        PolicySection(
            "device",
            "Dades desades al teu telèfon",
            listOf(
                "El teu compte local (nom, data de naixement, sexe, pes corporal, unitats i idioma), entrenaments, resultats, " +
                    "marques personals, programes, rutes GPS, fotos d'entrenaments escanejats i dades de gravacions de competició.",
                "Aquestes dades no s'inclouen a les còpies de seguretat al núvol d'Android. Exporta-les des de " +
                    "Configuració › Dades i compartir, o esborra-les amb Esborra totes les dades locals. " +
                    "Desinstal·lar l'app també les esborra.",
            ),
        ),
        healthPrivacySection("ca"),
        PolicySection(
            "location",
            "Ubicació",
            listOf(
                "Quan inicies el seguiment GPS, l'app fa servir la teva ubicació precisa només mentre la sessió està activa " +
                    "i mostra una notificació. Fora d'això, mai no fa servir la ubicació en segon pla. " +
                    "Les rutes només es desen al teu telèfon.",
                "La ubicació s'obté mitjançant els serveis de Google Play, subjectes a la Política de privadesa de Google " +
                    "(policies.google.com/privacy).",
            ),
        ),
        PolicySection(
            "camera",
            "Càmera i micròfon",
            listOf(
                "La càmera només s'usa quan escaneges un entrenament o graves un vídeo de competició; el micròfon només " +
                    "grava l'àudio d'aquests vídeos. El text de les fotos es llegeix al teu telèfon. " +
                    "L'app mai no puja fotos ni vídeos.",
            ),
        ),
        PolicySection(
            "maps",
            "Mapes",
            listOf(
                "Per dibuixar la teva ruta en un mapa, l'app descarrega imatges d'OpenStreetMap (tile.openstreetmap.org). " +
                    "Com qualsevol web, aquestes sol·licituds revelen la teva adreça IP i la zona del mapa mostrada, " +
                    "mai la teva ruta ni el teu compte. Consulta la Política de privadesa de l'OpenStreetMap Foundation " +
                    "(osmfoundation.org/wiki/Privacy_Policy).",
            ),
        ),
        PolicySection(
            "sharing",
            "Compartir i prompts d'IA",
            listOf(
                "Les dades només surten del teu telèfon quan decideixes compartir-les: una imatge, un vídeo, un fitxer " +
                    "exportat o un prompt d'IA que envies a una altra app. L'app no inclou ni es connecta a cap IA. " +
                    "Un cop compartides, s'aplica la política de l'app que les rep.",
            ),
        ),
        PolicySection(
            "tips",
            "Propines opcionals",
            listOf(
                "Les propines les processa íntegrament Google Play. Mai no veiem les teves dades de pagament; Google només " +
                    "ens facilita un registre de la comanda, com en qualsevol compra a Play. Les propines no desbloquegen res.",
            ),
        ),
        PolicySection(
            "children",
            "Menors",
            listOf("L'app no està adreçada a menors de 13 anys i no en recull dades de manera conscient."),
        ),
        PolicySection(
            "rights",
            "Els teus drets i contacte",
            listOf(
                "Totes les teves dades són al teu telèfon i sota el teu control: pots veure-les, exportar-les o esborrar-les " +
                    "quan vulguis. Consultes: ${PrivacyPolicy.CONTACT_NAME}, ${PrivacyPolicy.CONTACT_EMAIL}.",
                "Si aquesta política canvia, l'actualitzarem aquí i a l'app. " +
                    "Darrera actualització: ${PrivacyPolicy.LAST_UPDATED_CA}.",
            ),
        ),
    )

private fun italianPrivacyPolicy(): List<PolicySection> =
    listOf(
        PolicySection(
            "summary",
            "Riepilogo",
            listOf(
                "OpenTraining+ funziona offline: i tuoi dati di allenamento restano sul tuo telefono. " +
                    "Non gestiamo server che ricevono i tuoi dati e l'app non ha pubblicità, analisi o tracciamento.",
            ),
        ),
        PolicySection(
            "device",
            "Dati salvati sul tuo telefono",
            listOf(
                "Il tuo account locale (nome, data di nascita, sesso, peso corporeo, unità e lingua), allenamenti, risultati, " +
                    "record personali, programmi, percorsi GPS, foto di allenamenti scansionati e dettagli delle registrazioni di gara.",
                "Questi dati non sono inclusi nei backup cloud di Android. Esportali da Impostazioni › Dati e condivisione, " +
                    "oppure eliminali con Elimina tutti i dati locali. Anche la disinstallazione dell'app li elimina.",
            ),
        ),
        healthPrivacySection("it"),
        PolicySection(
            "location",
            "Posizione",
            listOf(
                "Quando avvii il tracciamento GPS, l'app usa la tua posizione precisa solo mentre la sessione è attiva e " +
                    "mostra una notifica. Al di fuori di questo, non usa mai la posizione in background. " +
                    "I percorsi vengono salvati solo sul tuo telefono.",
                "La posizione è ottenuta tramite Google Play Services, soggetti all'Informativa sulla privacy di Google " +
                    "(policies.google.com/privacy).",
            ),
        ),
        PolicySection(
            "camera",
            "Fotocamera e microfono",
            listOf(
                "La fotocamera è usata solo quando scansioni un allenamento o registri un video di gara; il microfono " +
                    "registra solo l'audio di quei video. Il testo delle foto viene letto sul tuo telefono. " +
                    "L'app non carica mai foto o video.",
            ),
        ),
        PolicySection(
            "maps",
            "Mappe",
            listOf(
                "Per disegnare il tuo percorso su una mappa, l'app scarica immagini da OpenStreetMap (tile.openstreetmap.org). " +
                    "Come qualsiasi sito web, queste richieste rivelano il tuo indirizzo IP e l'area della mappa mostrata, " +
                    "mai il tuo percorso o il tuo account. Consulta l'Informativa sulla privacy della OpenStreetMap Foundation " +
                    "(osmfoundation.org/wiki/Privacy_Policy).",
            ),
        ),
        PolicySection(
            "sharing",
            "Condivisione e prompt per l'IA",
            listOf(
                "I dati lasciano il tuo telefono solo quando scegli di condividerli: un'immagine, un video, un file " +
                    "esportato o un prompt per l'IA che invii a un'altra app. L'app non contiene né si collega ad alcuna IA. " +
                    "Una volta condivisi, si applica l'informativa dell'app che li riceve.",
            ),
        ),
        PolicySection(
            "tips",
            "Mance facoltative",
            listOf(
                "Le mance sono gestite interamente da Google Play. Non vediamo mai i tuoi dati di pagamento; Google ci " +
                    "fornisce solo un registro dell'ordine, come per qualsiasi acquisto su Play. Le mance non sbloccano nulla.",
            ),
        ),
        PolicySection(
            "children",
            "Minori",
            listOf("L'app non è rivolta a minori di 13 anni e non raccoglie consapevolmente i loro dati."),
        ),
        PolicySection(
            "rights",
            "I tuoi diritti e contatti",
            listOf(
                "Tutti i tuoi dati sono sul tuo telefono e sotto il tuo controllo: puoi visualizzarli, esportarli o " +
                    "eliminarli in qualsiasi momento. Domande: ${PrivacyPolicy.CONTACT_NAME}, ${PrivacyPolicy.CONTACT_EMAIL}.",
                "Se questa informativa cambia, la aggiorneremo qui e nell'app. " +
                    "Ultimo aggiornamento: ${PrivacyPolicy.LAST_UPDATED_IT}.",
            ),
        ),
    )
