<h1 align="center">SonFire Downloader</h1>

<p align="center">
  <img src="assets/banner.svg" width="880" alt="SonFire Downloader 0.32.1, application Android">
</p>

<p align="center">
  <strong>Partage un lien, suis le téléchargement, retrouve ton fichier.</strong>
  <br>
  Android 8.0+ · Kotlin / Jetpack Compose
</p>

<p align="center">
  <a href="#compiler-et-tester"><strong>Compiler depuis le code</strong></a> ·
  <a href="#du-lien-au-fichier">Voir le parcours</a> ·
  <a href="https://github.com/SonFire03/SonFire-Library">SonFire Library</a>
</p>

## Du lien au fichier

![Parcours illustré : ajouter un lien depuis l’accueil, suivre le transfert dans la file et retrouver le fichier dans la bibliothèque.](assets/parcours.svg)

1. **Accueil** : colle un lien ou partage-le vers Downloader depuis une autre application.
2. **File** : suis la progression et repère les transferts à relancer.
3. **Bibliothèque** : recherche, filtre, ouvre et partage les fichiers terminés.

Tu peux retirer un élément de l’historique sans supprimer le fichier. La suppression du fichier est une action distincte, avec confirmation.

## Disponibilité

**Code source public · Pas d’APK officielle à télécharger pour le moment.** La distribution de l’APK attend la vérification des sources correspondantes des composants natifs, dont FFmpeg. Les [notices des composants tiers](THIRD_PARTY_NOTICES.md) détaillent ce qui reste à vérifier.

Le téléchargement dépend du lien, du format et des conditions de la source. Une relance peut repartir de zéro. Télécharge uniquement ce que tu es autorisé à conserver.

## Compiler et tester

Prérequis : **JDK 17** et **SDK Android 35**. Configure le SDK dans Android Studio ou via `ANDROID_HOME`.

```sh
./gradlew testDebugUnitTest assembleDebug
```

**Vérifié en local pour la 0.32.1 :** compilation réussie et 153 tests unitaires passés. La validation sur téléphone n’a pas encore été faite pour cette APK.


[Licence MIT du code SonFire](LICENSE) · [Licences et notices des composants tiers](THIRD_PARTY_NOTICES.md)
