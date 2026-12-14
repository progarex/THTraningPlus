package dev.trainingplus.feature.workouts

import dev.trainingplus.core.model.AppLanguage

/** Explicit offline help translations; no network translation or process-wide locale state. */
internal fun helpContent(language: AppLanguage): HelpContent {
    if (language == AppLanguage.ENGLISH) return helpContent(false)
    if (language == AppLanguage.SPANISH) return helpContent(true)

    fun t(
        ca: String,
        it: String,
    ) = if (language == AppLanguage.CATALAN) ca else it

    fun entry(
        id: String,
        caTitle: String,
        itTitle: String,
        ca: String,
        it: String,
        caPoint: String,
        itPoint: String,
    ) = HelpEntry(id, t(caTitle, itTitle), t(ca, it), listOf(t(caPoint, itPoint)))
    return HelpContent(
        features =
            listOf(
                entry(
                    "home",
                    "Inici",
                    "Home",
                    "Registra, cerca o segueix un entrenament i consulta l’activitat recent.",
                    "Registra, cerca o traccia un allenamento e consulta l’attività recente.",
                    "Diari ràpid registra les sèries i els WODs d’avui com un sol resultat. Més obre Nou entrenament, " +
                        "l’escàner, el vídeo de competició i el cronòmetre. El resum mostra sessions, temps, " +
                        "distància i calories estimades; toca la distància per veure-la per activitat.",
                    "Diario rapido registra le serie e i WOD di oggi come un solo risultato. Altro apre Nuovo " +
                        "allenamento, scansione, video gara e timer. Il riepilogo mostra sessioni, tempo, distanza e " +
                        "calorie stimate; tocca la distanza per suddividerla per attività.",
                ),
                entry(
                    "library",
                    "Biblioteca d’entrenaments",
                    "Libreria allenamenti",
                    "Sessions i moviments preparats i desats al telèfon, incloent-hi força, cursa, ciclisme i entrenament funcional.",
                    "Sessioni e movimenti pronti e salvati sul telefono, tra cui forza, corsa, ciclismo e allenamento funzionale.",
                    "Cerca per nom o moviment; filtra per puntuació, durada i material. Ordena per nom, més recent o " +
                        "més registrat. Obre una sessió per veure la prescripció i els músculs.",
                    "Cerca per nome o movimento; filtra per punteggio, durata e attrezzatura. Ordina per nome, più " +
                        "recente o più registrato. Apri una sessione per prescrizione e muscoli.",
                ),
                entry(
                    "builder",
                    "Crea un entrenament",
                    "Crea un allenamento",
                    "Construeix sessions amb la biblioteca local de moviments.",
                    "Costruisci sessioni con la libreria locale dei movimenti.",
                    "Afegeix blocs de temps, AMRAP, EMOM, intervals, Tabata, força o resistència, amb repeticions, " +
                        "càrrega, distància, calories, rondes i temps límit. Els entrenaments propis apareixen a la " +
                        "biblioteca.",
                    "Aggiungi blocchi a tempo, AMRAP, EMOM, intervalli, Tabata, forza o resistenza, con ripetizioni, " +
                        "carico, distanza, calorie, round e tempo limite. Gli allenamenti personali appaiono nella " +
                        "libreria.",
                ),
                entry(
                    "logging",
                    "Registra resultats",
                    "Registra risultati",
                    "Desa la puntuació de l’entrenament per consultar-la als resultats i als rècords personals.",
                    "Salva il punteggio dell’allenamento per consultarlo nei risultati e nei record personali.",
                    "Introdueix temps com mm:ss o hh:mm:ss. Segons el format, registra temps, rondes i repeticions, " +
                        "repeticions o càrrega màxima. Les càrregues utilitzen kg o lb; pots afegir notes.",
                    "Inserisci tempi come mm:ss o hh:mm:ss. In base al formato registra tempo, round e ripetizioni, " +
                        "ripetizioni o carico massimo. I carichi usano kg o lb; puoi aggiungere note.",
                ),
                entry(
                    "scan",
                    "Escaneja un entrenament",
                    "Scansiona un allenamento",
                    "Converteix una foto de pissarra o pantalla en un entrenament. L’OCR funciona al telèfon, sense " +
                        "internet ni serveis d’IA.",
                    "Trasforma una foto di lavagna o schermo in un allenamento. L’OCR funziona sul telefono, senza " +
                        "internet o servizi di IA.",
                    "També pots escriure o enganxar text. Revisa sempre el reconeixement, les unitats i els " +
                        "moviments abans de desar. El registre ràpid conserva el text com a descripció; l’estructurat " +
                        "requereix revisar cada bloc.",
                    "Puoi anche digitare o incollare testo. Controlla sempre riconoscimento, unità e movimenti prima " +
                        "di salvare. La registrazione rapida conserva il testo come descrizione; quella strutturata " +
                        "richiede la verifica di ogni blocco.",
                ),
                entry(
                    "gps",
                    "Seguiment GPS privat",
                    "Tracciamento GPS privato",
                    "Registra ruta, distància, ritme i desnivell quan hi ha mesures fiables.",
                    "Registra percorso, distanza, ritmo e dislivello quando ci sono misure affidabili.",
                    "Cal ubicació precisa. Pots pausar, reprendre o desar des de l’app i la notificació. La pausa " +
                        "automàtica separa les aturades del temps en moviment. Els buits de senyal no s’inventen; la " +
                        "ruta es queda al dispositiu si no la comparteixes.",
                    "Serve la posizione precisa. Puoi mettere in pausa, riprendere o salvare dall’app e dalla " +
                        "notifica. La pausa automatica separa le soste dal tempo in movimento. I vuoti di segnale non " +
                        "sono inventati; il percorso resta sul dispositivo se non lo condividi.",
                ),
                entry(
                    "timer",
                    "Cronòmetre d’entrenament",
                    "Timer allenamento",
                    "Configura compte ascendent, compte enrere, AMRAP, EMOM, intervals o Tabata.",
                    "Configura conteggio crescente, conto alla rovescia, AMRAP, EMOM, intervalli o Tabata.",
                    "Tria durada, rondes, treball, descans, compte enrere inicial i sons. Comprova el volum; els " +
                        "senyals poden quedar silenciats pel dispositiu. El cronòmetre no desa automàticament cap " +
                        "resultat.",
                    "Scegli durata, round, lavoro, riposo, conto alla rovescia iniziale e suoni. Controlla il " +
                        "volume; il dispositivo può silenziare i segnali. Il timer non salva automaticamente un " +
                        "risultato.",
                ),
                entry(
                    "competition",
                    "Vídeo de competició",
                    "Video gara",
                    "Grava amb la càmera posterior, identitat i cronòmetre incrustat. Requereix Android 10 o superior.",
                    "Registra con fotocamera posteriore, identità e timer impresso. Richiede Android 10 o successivo.",
                    "Cal permís de càmera; l’àudio original requereix micròfon o acceptar explícitament vídeo sense " +
                        "so. Màxim 60 minuts i 512 MiB lliures. Pausar marca la presa com a no contínua; sortir o " +
                        "bloquejar atura la gravació. Revisa el vídeo i les normes abans de compartir-lo.",
                    "Serve il permesso fotocamera; l’audio originale richiede il microfono oppure l’accettazione " +
                        "esplicita di video senza audio. Massimo 60 minuti e 512 MiB liberi. La pausa marca la ripresa " +
                        "come non continua; uscire o bloccare ferma la registrazione. Controlla video e regolamento " +
                        "prima di condividere.",
                ),
                entry(
                    "results",
                    "Resultats i calendari",
                    "Risultati e calendario",
                    "Consulta les sessions en llista o al calendari.",
                    "Consulta le sessioni nell’elenco o nel calendario.",
                    "Obre una sessió per veure puntuacions, notes i GPS. Pots repetir-la o eliminar-la. Eliminar un " +
                        "resultat també elimina la ruta associada i recalcula els rècords.",
                    "Apri una sessione per punteggi, note e GPS. Puoi ripeterla o eliminarla. Eliminare un risultato " +
                        "rimuove anche il percorso associato e ricalcola i record.",
                ),
                entry(
                    "records",
                    "Rècords personals",
                    "Record personali",
                    "Compara resultats compatibles del mateix entrenament.",
                    "Confronta risultati compatibili dello stesso allenamento.",
                    "La comparació respecta el format, la prescripció i les adaptacions. Les sessions de registre " +
                        "ràpid o sense dades comparables poden no generar rècords.",
                    "Il confronto rispetta formato, prescrizione e adattamenti. Le sessioni rapide o senza dati " +
                        "confrontabili potrebbero non generare record.",
                ),
                entry(
                    "share",
                    "Comparteix resultats",
                    "Condividi risultati",
                    "Crea targetes PNG o vídeos amb dades registrades.",
                    "Crea schede PNG o video con dati registrati.",
                    "Tria estil, mida, foto o vídeo local i revisa la previsualització. Els extrems de la ruta " +
                        "oculten almenys 200 m; afegeix zones privades. Els fitxers no surten del dispositiu fins que " +
                        "els comparteixes; les còpies temporals caduquen al cap de 24 hores.",
                    "Scegli stile, dimensione, foto o video locale e controlla l’anteprima. Le estremità del " +
                        "percorso nascondono almeno 200 m; aggiungi zone private. I file non lasciano il dispositivo " +
                        "finché non li condividi; le copie temporanee scadono dopo 24 ore.",
                ),
                entry(
                    "programs",
                    "Programes",
                    "Programmi",
                    "Segueix plans inclosos o crea un programa propi.",
                    "Segui piani inclusi o crea un programma personale.",
                    "Tria data d’inici i dies d’entrenament. La sessió prevista apareix a Inici. Completar, ometre, " +
                        "pausar o abandonar només canvia el seguiment local; les exportacions s’han de revisar abans " +
                        "d’importar.",
                    "Scegli data di inizio e giorni di allenamento. La sessione prevista appare nella Home. " +
                        "Completare, saltare, sospendere o abbandonare cambia solo il monitoraggio locale; controlla le " +
                        "esportazioni prima di importarle.",
                ),
                entry(
                    "data",
                    "Dades i còpies",
                    "Dati e copie",
                    "Exporta o importa entrenaments i programes amb fitxers JSON.",
                    "Esporta o importa allenamenti e programmi con file JSON.",
                    "Revisa la previsualització abans d’importar. Exporta les dades personals des de Configuració i " +
                        "guarda-les en privat. Esborra totes les dades locals elimina el perfil, els resultats i el GPS, " +
                        "però no els fitxers exportats ni els vídeos de la galeria.",
                    "Controlla l’anteprima prima di importare. Esporta i dati personali dalle Impostazioni e " +
                        "custodiscili in privato. Elimina tutti i dati locali rimuove profilo, risultati e GPS, ma non i " +
                        "file esportati o i video nella galleria.",
                ),
                entry(
                    "ai",
                    "Intercanvi amb assistents d’IA",
                    "Scambio con assistenti IA",
                    "Prepara una petició de text i copia-la a l’assistent extern que triïs.",
                    "Prepara una richiesta testuale e copiala nell’assistente esterno che preferisci.",
                    "L’app no envia peticions automàticament. Revisa el text abans de compartir-lo, enganxa la " +
                        "resposta i comprova el contingut importat. Les dades de Health Connect no s’inclouen en " +
                        "aquestes peticions.",
                    "L’app non invia richieste automaticamente. Controlla il testo prima di condividerlo, incolla la " +
                        "risposta e verifica il contenuto importato. I dati Health Connect non sono inclusi in queste " +
                        "richieste.",
                ),
                entry(
                    "appearance",
                    "Aparença i idioma",
                    "Aspetto e lingua",
                    "Personalitza mode clar o fosc, paleta, mida del text, fons i idioma.",
                    "Personalizza modalità chiara o scura, tavolozza, dimensione testo, sfondo e lingua.",
                    "Els quatre idiomes són anglès, castellà, català i italià. Restablir l’aparença no canvia l’idioma ni les unitats.",
                    "Le quattro lingue sono inglese, spagnolo, catalano e italiano. Ripristinare l’aspetto non cambia lingua o unità.",
                ),
                entry(
                    "account",
                    "Compte local",
                    "Account locale",
                    "El perfil local personalitza l’entrenament i les estimacions.",
                    "Il profilo locale personalizza allenamenti e stime.",
                    "Nom i categoria Rx s’utilitzen als resultats. Les estimacions de calories requereixen dades del " +
                        "perfil i durada; no són mesures mèdiques. Pots editar el perfil a Configuració.",
                    "Nome e categoria Rx sono usati nei risultati. Le stime caloriche richiedono dati del profilo e " +
                        "durata; non sono misure mediche. Puoi modificare il profilo nelle Impostazioni.",
                ),
            ),
        questions =
            listOf(
                entry(
                    "faq-offline",
                    "Funciona sense internet?",
                    "Funziona senza internet?",
                    "Sí. Biblioteca, registre, GPS, OCR, cronòmetre i exportació funcionen localment.",
                    "Sì. Libreria, registrazione, GPS, OCR, timer ed esportazione funzionano localmente.",
                    "El mapa base opcional descarrega mosaics d’OpenStreetMap; les compres i els assistents externs " +
                        "necessiten els seus serveis.",
                    "La mappa base facoltativa scarica riquadri OpenStreetMap; acquisti e assistenti esterni " +
                        "richiedono i rispettivi servizi.",
                ),
                entry(
                    "faq-calories",
                    "Com es calculen les calories?",
                    "Come si calcolano le calorie?",
                    "Les calories estimades depenen del perfil i del temps conegut.",
                    "Le calorie stimate dipendono da profilo e tempo noto.",
                    "No són mesures mèdiques. L’activitat importada de Health Connect es mostra separadament i no se " +
                        "suma als totals manuals.",
                    "Non sono misure mediche. L’attività importata da Health Connect è mostrata separatamente e non " +
                        "viene sommata ai totali manuali.",
                ),
                entry(
                    "faq-quick-pr",
                    "Per què no tinc un rècord ràpid?",
                    "Perché non ho un record rapido?",
                    "Calen resultats estructurats i comparables per calcular rècords.",
                    "Servono risultati strutturati e confrontabili per calcolare i record.",
                    "El text lliure no determina la prescripció ni una puntuació comparable. Revisa el format i registra els blocs.",
                    "Il testo libero non determina prescrizione o punteggio confrontabile. Controlla il formato e registra i blocchi.",
                ),
                entry(
                    "faq-scan-miss",
                    "L’escàner s’ha equivocat?",
                    "La scansione è sbagliata?",
                    "L’OCR pot confondre lletres, nombres o unitats.",
                    "L’OCR può confondere lettere, numeri o unità.",
                    "Retalla la foto, evita reflexos i revisa el text. Pots corregir-lo manualment abans de desar.",
                    "Ritaglia la foto, evita riflessi e controlla il testo. Puoi correggerlo manualmente prima di salvare.",
                ),
                entry(
                    "faq-gps-distance",
                    "Per què difereix la distància GPS?",
                    "Perché la distanza GPS è diversa?",
                    "Només es compten les mesures fiables rebudes pel dispositiu.",
                    "Vengono conteggiate solo le misure affidabili ricevute dal dispositivo.",
                    "Edificis, arbres, túnels i pauses poden crear buits. L’app no inventa la distància perduda.",
                    "Edifici, alberi, tunnel e pause possono creare vuoti. L’app non inventa la distanza persa.",
                ),
                entry(
                    "faq-gps-accuracy",
                    "Com milloro la precisió GPS?",
                    "Come miglioro la precisione GPS?",
                    "Activa la ubicació precisa i espera a l’exterior amb el cel visible.",
                    "Abilita la posizione precisa e attendi all’aperto con una visuale libera del cielo.",
                    "Comprova la bateria i els permisos. Pots començar igualment, però la ruta només s’inicia amb posicions fiables.",
                    "Controlla batteria e autorizzazioni. Puoi iniziare comunque, ma il percorso parte solo con posizioni affidabili.",
                ),
                entry(
                    "faq-countdown",
                    "Per què no sento el compte enrere?",
                    "Perché non sento il conto alla rovescia?",
                    "Els senyals depenen del volum multimèdia i de la sortida d’àudio.",
                    "I segnali dipendono dal volume multimediale e dall’uscita audio.",
                    "Revisa el silenci, els auriculars i els ajustos. El compte enrere visual continua encara que no hi hagi so.",
                    "Controlla silenzioso, cuffie e impostazioni. Il conto alla rovescia visivo continua anche senza suono.",
                ),
                entry(
                    "faq-video-location",
                    "On és el meu vídeo?",
                    "Dov’è il mio video?",
                    "Els vídeos de competició finalitzats es desen a la galeria.",
                    "I video gara finalizzati vengono salvati nella galleria.",
                    "Obre els intents locals per revisar-los. No es pot garantir la recuperació d’un fitxer eliminat externament.",
                    "Apri i tentativi locali per rivederli. Non è garantito il recupero di un file eliminato esternamente.",
                ),
                entry(
                    "faq-video-start",
                    "Gravar inicia el cronòmetre?",
                    "Registrare avvia il timer?",
                    "No. La gravació i el cronòmetre tenen controls independents.",
                    "No. Registrazione e timer hanno controlli indipendenti.",
                    "Comença a gravar, inicia el cronòmetre quan estiguis preparat i atura el vídeo en acabar. " +
                        "Revisa l’àudio i la superposició.",
                    "Avvia la registrazione, avvia il timer quando sei pronto e termina il video alla fine. " +
                        "Controlla audio e sovrapposizione.",
                ),
                entry(
                    "faq-hybrid",
                    "Hi ha entrenaments HYROX o DEKA?",
                    "Ci sono allenamenti HYROX o DEKA?",
                    "La biblioteca inclou simulacions no oficials de curses híbrides.",
                    "La libreria include simulazioni non ufficiali di gare ibride.",
                    "No hi ha afiliació amb les marques. Comprova sempre les normes i prescripcions oficials de l’esdeveniment.",
                    "Non c’è affiliazione con i marchi. Controlla sempre regolamento e prescrizioni ufficiali dell’evento.",
                ),
                entry(
                    "faq-time-format",
                    "Com introdueixo el temps?",
                    "Come inserisco il tempo?",
                    "Utilitza mm:ss o hh:mm:ss, per exemple 35:10 o 01:09:30.",
                    "Usa mm:ss o hh:mm:ss, per esempio 35:10 o 01:09:30.",
                    "Els camps de durada del cronòmetre indiquen les unitats. Comprova-les abans de començar.",
                    "I campi durata del timer indicano le unità. Controllale prima di iniziare.",
                ),
                entry(
                    "faq-backup",
                    "Com faig una còpia?",
                    "Come faccio una copia?",
                    "Utilitza Exporta les meves dades i desa el fitxer en un lloc privat.",
                    "Usa Esporta i miei dati e salva il file in un luogo privato.",
                    "L’exportació JSON no inclou fotos escanejades, vídeos ni dades importades de Health Connect. " +
                        "Comparteix els vídeos separadament.",
                    "L’esportazione JSON non include foto scansionate, video o dati importati da Health Connect. " +
                        "Condividi i video separatamente.",
                ),
                entry(
                    "faq-undo-import",
                    "Puc desfer una importació?",
                    "Posso annullare un’importazione?",
                    "Revisa la previsualització i les advertències abans de confirmar.",
                    "Controlla anteprima e avvisi prima di confermare.",
                    "No hi ha una desfer global. Pots eliminar els entrenaments o programes propis importats.",
                    "Non esiste un annullamento globale. Puoi eliminare allenamenti o programmi personali importati.",
                ),
                entry(
                    "faq-ai-create",
                    "Com creo amb IA?",
                    "Come creo con l’IA?",
                    "Copia la petició preparada a un assistent extern.",
                    "Copia la richiesta preparata in un assistente esterno.",
                    "L’app no tria ni contacta automàticament cap servei. Enganxa la resposta i revisa la importació.",
                    "L’app non sceglie né contatta automaticamente alcun servizio. Incolla la risposta e controlla l’importazione.",
                ),
                entry(
                    "faq-ai-which",
                    "Quin assistent puc utilitzar?",
                    "Quale assistente posso usare?",
                    "Qualsevol assistent que pugui respondre amb el format JSON sol·licitat.",
                    "Qualsiasi assistente in grado di rispondere nel formato JSON richiesto.",
                    "L’assistent és extern i aplica les seves condicions. Una resposta invàlida no es desa automàticament.",
                    "L’assistente è esterno e applica le proprie condizioni. Una risposta non valida non viene salvata automaticamente.",
                ),
                entry(
                    "faq-ai-safe",
                    "És segur compartir la petició?",
                    "È sicuro condividere la richiesta?",
                    "Revisa tot el text abans de copiar-lo o compartir-lo.",
                    "Controlla tutto il testo prima di copiarlo o condividerlo.",
                    "Elimina les dades que no vulguis revelar. Les dades de Health Connect no s’inclouen; " +
                        "l’assistent extern pot tractar el que li enviïs.",
                    "Rimuovi i dati che non vuoi rivelare. I dati Health Connect non sono inclusi; l’assistente " +
                        "esterno può trattare ciò che gli invii.",
                ),
                entry(
                    "faq-look",
                    "Com canvio l’aparença?",
                    "Come cambio l’aspetto?",
                    "Obre Configuració per triar mode, paleta, text i fons.",
                    "Apri Impostazioni per scegliere modalità, tavolozza, testo e sfondo.",
                    "Restablir l’aparença conserva l’idioma, les unitats i la resta de dades.",
                    "Ripristinare l’aspetto conserva lingua, unità e gli altri dati.",
                ),
                entry(
                    "faq-tips",
                    "Cal pagar per entrenar?",
                    "Devo pagare per allenarmi?",
                    "El suport al desenvolupador és opcional.",
                    "Il sostegno allo sviluppatore è facoltativo.",
                    "Les aportacions utilitzen Google Play i no desbloquegen funcions ni canvien les dades d’entrenament.",
                    "I contributi usano Google Play e non sbloccano funzioni né cambiano i dati di allenamento.",
                ),
            ),
    )
}
