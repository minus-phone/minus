# *−minus*

**Il tuo smartphone. Ma *−minus*.**
Quasi un dumbphone, ma con WhatsApp, banca e SPID.

*−minus* è una schermata principale (launcher) per Android che toglie dal telefono tutto quello che non serve. Le app spariscono e si aprono scrivendone il nome, l'interfaccia è in bianco e nero, le notifiche aspettano tranne quelle delle persone che scegli, e prima di aprire un'app che distrae ti chiede per cosa la apri e per quanto. È radicale per scelta, ma reversibile: ogni scelta si annulla e la home di prima torna con un tocco.

> Il progetto è nato con il nome di lavoro *Essenziale*: nel codice lo trovi ancora così.

## Cosa fa

- **Solo l'essenziale a portata.** La giornata (impegni, task, sveglia) e le app di tutti i giorni. Il resto si apre dalla ricerca.
- **Raggiungibile da chi conta.** Le persone e i gruppi scelti passano sempre; le altre notifiche aspettano il riepilogo.
- **Un motivo prima di aprire.** Pausa, oppure pausa e scopo, sulle app che distraggono, anche aperte fuori da *−minus*.
- **Di notte.** Se ti svegli e prendi il telefono, solo l'essenziale e tempi più brevi.
- **Niente regole da aggirare.** Livelli per app, nessun «spegni per qualche giorno», ogni modifica si annulla.

*−minus* non raccoglie dati, non ha pubblicità e non ha il permesso di accedere a internet. Tutto resta sul telefono: leggi la [privacy](PRIVACY.md).

## Installare

Scarica l'APK dall'ultima [release](https://github.com/minus-phone/minus/releases) e installalo. Serve Android 6 o successivo; è sviluppato e provato su Android 14. Su Android 13 e successivi un passo in più sblocca l'accesso alle notifiche: la [guida all'installazione](INSTALLARE.md) lo spiega passo passo, e le [domande frequenti](FAQ.md) rispondono ai dubbi più comuni.

## Da dove nasce

*−minus* nasce da una ricerca con 72 persone e dagli studi sull'uso del telefono: il problema non è il tempo in sé, ma il gesto automatico di prenderlo in mano senza un motivo. Il racconto completo, con le fonti, è sul [sito](https://minus-phone.github.io).

## Compilare

Il progetto si compila con Gradle (dalla 0.31), un JDK 17 o successivo e l'SDK Android (`ANDROID_HOME`, oppure `sdk.dir` in `local.properties`). Non usa librerie: solo il plugin Android.

```sh
./gradlew assembleVeraRelease    # −minus, firmato con una chiave di prova locale
./gradlew assembleProvaRelease   # «−minus prova»: si installa accanto a quella vera, con dati suoi
./gradlew bundleVeraRelease      # il formato AAB per il Play Store
test/logica.sh                   # test della logica e controllo del contrasto dei colori
```

`./build.sh` fa ancora la stessa cosa di prima (crea `build/Essenziale.apk`), ora passando da Gradle.

Le release ufficiali sono firmate con una chiave che non è nel repository.

## Contribuire

Le segnalazioni e le idee sono benvenute: leggi [CONTRIBUTING.md](CONTRIBUTING.md).

## Licenza

[GPL-3.0](LICENSE): puoi usare, studiare, modificare e ridistribuire *−minus*, purché le versioni modificate restino aperte con la stessa licenza.

---

# *−minus* (English)

**Your smartphone. But *−minus*.** Almost a dumbphone, but with WhatsApp.

*−minus* is an Android home screen that removes everything you don't need: apps disappear and open by typing their name, the interface is black and white, notifications wait except from the people you choose, and before opening a distracting app it asks what for and for how long. Radical by choice, reversible at any time. No data collection, no ads. Licensed under GPL-3.0. The interface is in Italian for now.
