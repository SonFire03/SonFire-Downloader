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
  <a href="https://github.com/SonFire03/SonFire-Downloader/releases/tag/v0.32.1-debug"><strong>Télécharger l’APK de test 0.32.1</strong></a> ·
  <a href="#du-lien-au-fichier">Voir le parcours</a> ·
  <a href="https://github.com/SonFire03/SonFire-Library">SonFire Library</a>
</p>

## Du lien au fichier

![Parcours illustré : ajouter un lien depuis l’accueil, suivre le transfert dans la file et retrouver le fichier dans la bibliothèque.](assets/parcours.svg)

1. **Accueil** : colle un lien ou partage-le vers Downloader depuis une autre application.
2. **File** : suis la progression et repère les transferts à relancer.
3. **Bibliothèque** : recherche, filtre, ouvre et partage les fichiers terminés.

Tu peux retirer un élément de l’historique sans supprimer le fichier. La suppression du fichier est une action distincte, avec confirmation.

## Installer la préversion

- Télécharge **l’APK jointe à la préversion**, pas l’archive « Source code ». Le téléchargement fait environ **202 Mio**.
- C’est une **version de test**, pas une version stable. Le fichier `SHA256SUMS.txt` permet de vérifier l’empreinte de l’APK.
- Si Android refuse une mise à jour à cause d’une signature différente, ne désinstalle pas l’appli existante sans sauvegarder ce que tu veux conserver.

Le téléchargement dépend du lien, du format et des conditions de la source. Une relance peut repartir de zéro. Télécharge uniquement ce que tu es autorisé à conserver.

<details>
<summary><strong>Compiler et tester</strong></summary>

Prérequis : **JDK 17** et **SDK Android 35**. Configure le SDK dans Android Studio ou via `ANDROID_HOME`.

```sh
./gradlew testDebugUnitTest assembleDebug
```

**Vérifié en local pour la 0.32.1 :** compilation réussie et 153 tests unitaires passés. La validation sur téléphone n’a pas encore été faite pour cette APK.

</details>

[Licence MIT du code SonFire](LICENSE) · [Licences et notices des composants tiers](THIRD_PARTY_NOTICES.md)
