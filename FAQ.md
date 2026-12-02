# Domande frequenti

[Installare](#installare) · [Permessi e privacy](#permessi-e-privacy) · [Notifiche](#notifiche) · [Uso di tutti i giorni](#uso-di-tutti-i-giorni) · [Tornare indietro](#tornare-indietro) · [La beta](#la-beta)

## Installare

**Perché non è sul Play Store?**
È in prova. Arriverà sul Play Store, gratis, dopo la beta. Intanto si installa dall'APK: la [guida](INSTALLARE.md) spiega come.

**Play Protect dice che l'app non è sicura. Lo è?**
Play Protect avvisa per ogni app che non conosce. Il codice di *−minus* è [pubblico](https://github.com/minus-phone/minus), chiunque può leggerlo, e l'app non ha il permesso di accedere a internet: non può inviare niente da sola.

**L'interruttore dell'accesso alle notifiche è grigio.**
Su Android 13 e successivi le app installate da APK devono essere sbloccate a mano: Impostazioni di Android › App › *−minus* › menu ⋮ › «Consenti impostazioni con restrizioni». I passi esatti sono nella [guida](INSTALLARE.md#5-sblocca-le-impostazioni-con-restrizioni-android-13-e-successivi).

**Funziona sul mio telefono?**
Serve Android 6 o successivo. È provato su Android 14 (Crosscall Core M5); su altri modelli i nomi delle impostazioni possono cambiare. Se qualcosa non va, segnalacelo con il modello del telefono.

**Esiste per iPhone?**
No. Su iPhone un'app non può sostituire la home né filtrare le notifiche. Ci stiamo pensando come «metodo più app», più avanti.

## Permessi e privacy

**Perché chiede così tanti permessi?**
Ognuno serve a una cosa sola: il calendario per la giornata, i contatti per scegliere chi conta, le notifiche per far passare solo loro, i dati di utilizzo per la pausa prima delle app. Ogni permesso si può negare: la funzione che lo usa si spegne, il resto continua. Il dettaglio è nella [privacy](PRIVACY.md).

**Legge i miei messaggi?**
Vede titolo e testo delle notifiche, come la tendina di Android, per decidere se farle passare o tenerle da parte. Le conserva solo sul telefono e non le manda a nessuno.

**Cosa sa chi ha fatto *−minus* di me?**
Niente, finché non ci mandi tu qualcosa: una segnalazione o, se partecipi alla beta, il registro. Vedi tutto il testo prima di inviarlo.

## Notifiche

**Non mi arriva una notifica importante.**
Controlla che la persona sia in Impostazioni › Meno notifiche › Chi conta, per l'app giusta. Codici di accesso, banca, SPID e app IO passano sempre. Se non ti torna, «Cosa vede −minus» (in fondo alle Impostazioni) mostra dove è finita ogni notifica di chat.

**Dove finiscono le notifiche che non passano?**
In Notifiche, nella home. «Per te» tiene persone e servizi: anche quelle di chi conta, che hanno già suonato, così le ritrovi. «Altro» tiene il resto, senza suono né vibrazione, e si svuota da solo dopo 24 ore.

**Non voglio filtrare le notifiche, solo una home più semplice.**
Spegni l'obiettivo «Meno notifiche» in Impostazioni: le notifiche tornano come prima e il resto di *−minus* continua.

## Uso di tutti i giorni

**Dove sono le mie app?**
Tutte nella ricerca: tocca il campo e scrivi le prime lettere. Quelle di tutti i giorni le metti in «A portata», e compaiono appena tocchi la ricerca.

**La pausa prima di un'app mi blocca quando mi serve davvero.**
La pausa dura pochi secondi e poi l'app si apre: non è un divieto. Puoi cambiarne il livello o toglierla per quell'app in Impostazioni › Meno doomscrolling › App che rapiscono.

**Il pulsante delle app recenti non fa niente.**
Può succedere dopo aver scelto *−minus* come home: è un limite di Android con le home diverse da quella di serie. Riavvia il telefono e torna a funzionare.

**Ho cambiato qualcosa per sbaglio.**
Ogni scelta mostra «Annulla» per qualche secondo. Dopo, la trovi in Impostazioni › Modifiche recenti, da dove si torna indietro.

## Tornare indietro

**Come torno alla home di prima?**
Impostazioni di Android › App › App predefinite › «App Home», e scegli quella di prima. Icone e notifiche tornano come prima; *−minus* resta installata e la riprendi quando vuoi.

**Se la disinstallo perdo qualcosa?**
Le impostazioni di *−minus* e le notifiche tenute da parte. Calendario, contatti e le stelle in rubrica restano. Se avevi acceso il silenzio, controlla che «Non disturbare» di Android sia spento.

**Posso tenere una copia dei miei task e delle mie scelte?**
Sì, dalla 0.29: Impostazioni › Altro › «Esporta task e scelte» salva un file sul telefono, «Importa una copia» lo rimette. Non serve nessun permesso e il file non va in rete. Fallo prima di disinstallare o di cancellare i dati dell'app.

## La beta

**Come rivedo il primo avvio senza perdere niente?**
Impostazioni › Altro › Registro per la beta › «Prova il primo avvio da zero». Lo vedi come una persona nuova; quando arrivi alla fine, o chiudi la configurazione, torna tutto com'era. Non serve cancellare i dati dell'app.

**Posso provare una versione nuova senza toccare la mia −minus?**
Sì: l'APK delle pull request si chiama «−minus prova» e si installa accanto, con dati suoi. Per provarla come home o come filtro delle notifiche, scegli lei e poi torna a −minus: non darle l'accesso alle notifiche insieme a −minus.

**Cos'è il registro per la beta?**
Un riepilogo giornaliero di numeri (sblocchi, pause, notifiche passate e trattenute), senza nomi di persone o app e senza testi. È spento di default e serve solo a chi partecipa alla beta. Si accende in Impostazioni › Registro per la beta, si vede, si invia e si cancella da lì.

**Come partecipo alla beta?**
Scrivici a [minus-phone@proton.me](mailto:minus-phone@proton.me). Cerchiamo persone maggiorenni con un telefono Android, per 4 settimane.

**Ho trovato un problema.**
Usa «Segnala un problema» dentro l'app (in fondo alle Impostazioni) oppure apri una [segnalazione](https://github.com/minus-phone/minus/issues/new/choose) su GitHub. Su GitHub è pubblica: non scrivere nomi o numeri di altre persone.
