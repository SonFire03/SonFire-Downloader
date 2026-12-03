# Notices des composants tiers — stabilisation 0.30.1

État du 5 novembre 2026. **Inventaire vérifié partiellement ; dossier de distribution non certifié complet.**

Les modules du moteur et de FFmpeg sont obligatoires dans `app/build.gradle.kts`. Ils ne sont plus optionnels et aucun paramètre `enableYtDlp` n’est requis. Les indications contraires des anciennes notices étaient périmées.

## Périmètre et preuve

L’inventaire a été réalisé sur l’APK **préexistante 0.30.0 / code 40**, signée debug, et sur son modèle de dépendances AGP conservé. Il ne constitue pas une APK reconstruite depuis les corrections 0.30.1.

- Identifiant : `fr.sonfire.downloader`.
- ABI présentes : `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`.
- Les coordonnées des **83 dépendances JVM/Android** et leurs licences déclarées sont dans [dependencies.md](docs/verification/dependencies.md).
- Les archives, bibliothèques natives, indices de versions et configurations sont dans [distribution-inventory.json](docs/verification/distribution-inventory.json).
- Régénération locale : `python3 scripts/audit-distribution.py`. Le script étiquette explicitement la provenance de l’APK et du modèle AGP ; régénérer le modèle par un vrai build avant un nouvel inventaire de livraison.

Une version de bibliothèque `.so` n’est pas automatiquement le numéro de version du projet qui la produit. Les versions natives non établies restent signalées comme telles.

## Moteur et composants natifs identifiés

| Composant | Version ou preuve dans les fichiers | Licence / état |
|---|---|---|
| youtubedl-android library, common, ffmpeg | Modules Maven 0.18.1 et POM du cache | GPL-3.0 déclarée ; texte GPLv3 fourni |
| yt-dlp embarqué | `2025.11.12`, marqueur dans `res/raw/ytdlp` | Unlicense ; texte fourni ; le moteur actif peut avoir été mis à jour sur le téléphone |
| CPython embarqué | `3.12.11`, chaîne du binaire des quatre ABI | PSF License 2 et licences historiques du fichier Python LICENSE ; texte amont 3.12.11 fourni |
| QuickJS embarqué | `2025-04-26`, chaîne des quatre exécutables | MIT selon l’amont ; texte amont fourni, correspondance exacte des sources de cette construction Android à compléter |
| FFmpeg et bibliothèques libav* | `libavcodec.so.61.19.101`, `libavutil.so.59.39.100` ; numéro global de release non prouvé | Configuration avec `--enable-gpl --enable-version3` et bibliothèques x264/x265 ; ne pas présenter ce paquet comme une construction seulement LGPL |
| Dépendances natives annexes | Notamment GnuTLS, OpenSSL, libffi, codecs et bibliothèques de rendu de texte/vidéo selon les archives | Fichiers inventoriés, mais versions source et licences de chaque construction pas toutes vérifiées |

Les configurations FFmpeg extraites sont enregistrées par ABI. Les indicateurs GPL/version3 apparaissent dans chaque construction examinée. Le texte GPLv3 est inclus ; les textes LGPL 2.1 et 3 sont également fournis pour les composants auxquels ils s’appliquent. Cela ne remplace pas leurs mentions de copyright ni leurs sources correspondantes.

Références amont : [wrapper 0.18.1](https://github.com/yausername/youtubedl-android/tree/0.18.1), [licence wrapper](https://github.com/yausername/youtubedl-android/blob/0.18.1/LICENSE), [yt-dlp 2025.11.12](https://github.com/yt-dlp/yt-dlp/tree/2025.11.12), [CPython 3.12.11](https://github.com/python/cpython/tree/v3.12.11), [QuickJS](https://bellard.org/quickjs/), [licences FFmpeg](https://ffmpeg.org/legal.html).

## Principales dépendances JVM/Android

Les versions ci-dessous sont confirmées dans les déclarations et le modèle de dépendances résolu conservé. Le tableau complet inclut les dépendances transitives.

| Famille / composant | Versions identifiées | Licence déclarée / preuve |
|---|---|---|
| Kotlin stdlib | 2.0.21 | Apache-2.0, POM |
| kotlinx.coroutines Android / core | 1.9.0 | Apache-2.0, POM |
| AndroidX Compose UI et modules associés | 1.7.4 | Apache-2.0, POM |
| Material 3 | 1.3.0 | Apache-2.0, POM |
| AndroidX Activity | 1.9.3 | Apache-2.0, POM |
| AndroidX Lifecycle | 2.8.7 | Apache-2.0, POM |
| AndroidX Core | 1.13.1 | Apache-2.0, POM |
| OkHttp / Okio | 4.12.0 / 3.6.0 | Apache-2.0, POM |
| Gson | 2.10.1 | Apache-2.0, POM |
| Jackson | 2.11.1 | Apache-2.0, POM |
| Commons IO / Commons Compress | 2.5 / 1.12 | Licence et NOTICE extraites des JAR ; absence de licence directement déclarée dans ces POM enfants |
| Guava listenablefuture | 1.0 | Licence non déclarée dans le POM examiné ; provenance parent/notice à compléter |
| Autres modules AndroidX | Versions dans l’inventaire | Licences des POM ; audit des notices propres encore à compléter |

JUnit 4.13.2 et Hamcrest utilisés pour les tests ne font pas partie du modèle runtime de l’APK principale. Les outils Gradle/AGP, le compilateur Kotlin et les outils de génération du PDF sont des outils de construction, pas des fonctions embarquées de l’application.

## Textes fournis et mentions à conserver

Les textes disponibles sont placés dans `docs/licenses/` et copiés dans `app/src/main/assets/third_party/` par `python3 scripts/sync-notices.py` pour la prochaine compilation. Les fichiers LICENSE/NOTICE réellement trouvés dans les JAR sont conservés dans le sous-dossier `artifact-notices`, sans réécriture de leurs attributions.

Pour les composants Apache-2.0/MIT et analogues, conserver les licences, attributions, mentions de modification et NOTICE applicables. Pour Python, conserver les accords et copyrights requis, ainsi que les licences des composants incorporés. La seule copie d’une licence générique ne prouve pas que toutes les mentions propres aux dépendances ont été réunies.

## Conditions de distribution restant à terminer

Les composants GPL ne sont pas couverts par la seule licence MIT du code original de SonFire. Une distribution combinée doit respecter les conditions applicables à l’ensemble distribué, notamment les notices et l’accès aux sources correspondantes avec leurs scripts et modifications nécessaires. Le fichier `LICENSE` du projet reste inchangé ; il ne constitue pas une licence alternative des composants tiers.

Avant une distribution publique, terminer :

1. La correspondance exacte entre chaque paquet natif, ses versions/sources, ses options de compilation et ses licences ; les archives actuelles ne livrent pas toutes ces informations.
2. Le dossier de sources correspondantes des composants copyleft réellement distribués, ses scripts et son mode de fourniture aux destinataires. **Aucune offre de sources déjà opérationnelle n’est prétendue ici.** Il n’est pas nécessaire de publier un dépôt distant pour préparer ce dossier.
3. Les attributions et notices transitives manquantes, dont listenablefuture et les sous-composants Python/FFmpeg ; les simples noms de fichiers de l’inventaire ne suffisent pas.
4. La vérification du contenu de l’APK reconstruite et de la disponibilité des notices pour les destinataires. Les assets ajoutés aux sources ne sont pas encore attestés dans une nouvelle APK.

Les sources amont et métadonnées ont été consultées, mais l’audit des composants natifs et la conformité de distribution restent **partiels**, pas terminés.

## Icônes Its Hover — 0.32.1

Copyright 2026 itshover. Apache-2.0. Tracés modifiés pour un rendu natif Compose. Révision 98237f797ee2bae270ca61d95527b14e201f69e8. Licence intégrale et provenance embarquées dans assets/third_party/itshover ; voir docs/itshover.md. Les mentions antérieures d’icônes originales décrivent les anciennes versions. Les ressources Flaticon déjà distribuées conservent leurs crédits.
