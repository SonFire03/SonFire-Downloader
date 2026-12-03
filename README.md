<h1 align="center">SonFire Downloader</h1>

<p align="center">
  <img src="assets/banner.svg" width="880" alt="SonFire Downloader 0.32.1, application Android">
</p>

<p align="center">
  <strong>Partage un lien, suis le téléchargement, retrouve ton fichier.</strong>
  <br>
  Android 8.0+ · Kotlin / Jetpack Compose
</p>

## Du lien à la bibliothèque

| Écran | Ce que tu peux faire |
| :--- | :--- |
| **Accueil** | Colle un lien ou partage-le vers SonFire Downloader depuis une autre application. |
| **File** | Suis la progression et les erreurs des transferts, même si tu quittes l’écran. |
| **Bibliothèque** | Recherche et filtre tes fichiers, ouvre-les ou partage-les. |
| **Réglages** | Choisis le dossier de destination et personnalise l’apparence de l’application. |

La bibliothèque distingue deux actions : retirer une entrée de l’historique sans toucher au fichier, ou supprimer aussi le fichier après confirmation.

## Compatibilité

Le téléchargement dépend du lien, du format et des conditions de la source. Une relance peut recommencer le transfert depuis le début. Télécharge uniquement des contenus que tu es autorisé à conserver.

## Compiler et tester

La branche principale contient le code de **SonFire Downloader 0.32.1**. Le projet se construit avec **JDK 17** et le **SDK Android 35**. Configure le SDK dans Android Studio ou via `ANDROID_HOME`.

```sh
./gradlew testDebugUnitTest assembleDebug
```

La commande compile une APK de débogage en local. Une [APK de test 0.32.1](https://github.com/SonFire03/SonFire-Downloader/releases/tag/v0.32.1-debug) est disponible dans la préversion privée.

[Licence MIT du code SonFire](LICENSE) · [Licences et notices des composants tiers](THIRD_PARTY_NOTICES.md)

[Voir la collection SonFire](https://github.com/SonFire03/SonFire-Library)
