# Slipi 1.3

Application Android personnelle en français, conçue pour le Fairphone 6. L’APK fonctionne sur Android 9 ou ultérieur avec un processeur ARM 64 bits. Il ne demande aucun accès à Internet.

[Télécharger Slipi 1.3 pour Android](https://github.com/saias-o/Slipi/releases/download/v1.3/Slipi.apk) · [Voir les vérifications](tests/RESULTATS.md)

## Première utilisation

1. Ouvre Slipi, touche **Autoriser le suivi** et autorise les notifications et le micro pendant l’utilisation de l’application. La notification indique si Slipi attend ou si l’analyse est en cours.
2. Si tu veux une alarme, touche **Prochain réveil** dans **Ce soir**, puis l’heure limite et l’avance maximale. Choisis éventuellement **Tous les jours**. Le réveil reste désactivé tant que tu ne l’actives pas. Le réglage initial proposé est 9 h avec une heure d’avance maximale.
3. Pose le téléphone à proximité, sur une surface stable, micro dégagé. L’analyse peut utiliser beaucoup de batterie. Garde assez de charge pour la nuit.
4. Si nécessaire, ouvre **Dernière nuit** et touche **Corriger les horaires** au réveil, ou **Journal** plus tard. Il n’y a rien à valider au quotidien.

## Les trois vues

- **Ce soir** donne les dates de la nuit à venir, le coucher conseillé et le prochain réveil. Touche l’heure de coucher pour voir son calcul et régler ton objectif par pas de 15 minutes.
- **Dernière nuit** donne les dates, la durée et les horaires du dernier sommeil. Les phases et les sons sont dans le détail. Cette vue s’ouvre le matin quand le bilan du jour est disponible.
- Fais défiler l’une de ces vues vers le bas pour afficher la dette de sommeil puis les statistiques. L’onglet **Stats** s’active à mesure que tu descends. Remonte pour retrouver le premier écran. Le chevron et les onglets permettent aussi d’y accéder directement.

## Dette et heure de coucher

La dette est un écart avec l’objectif réglé, initialement 8 h par nuit. Le calcul part de zéro et parcourt les sept derniers jours dans l’ordre. Une nuit plus courte ajoute l’écart. Une nuit plus longue le réduit, sans aller sous zéro. Les jours sans nuit enregistrée sont ignorés. Une correction recalculera le solde. Touche la carte de dette pour voir le détail par jour. Sans aucune nuit, Slipi affiche « Après ta première nuit ».

Le coucher conseillé part du début du créneau du réveil intelligent, ou de l’heure de l’alarme fixe. En l’absence d’alarme, Slipi prend l’heure médiane de réveil des 28 derniers jours, ou 8 h au départ. Il soustrait ton objectif, le délai habituel d’endormissement, initialement 15 minutes, et environ un tiers de l’écart cumulé, plafonné à 30 minutes. Le résultat est arrondi aux cinq minutes précédentes. Ce repère de planification ne modifie pas les alarmes et ne mesure pas un besoin physiologique.

## Ce qui se passe la nuit

Une fois le suivi activé, Slipi attend en conservant une notification. Le micro et les capteurs de nuit restent inactifs dans cet état. La mise en veille de l’écran entre 20 h et 6 h lance l’analyse. Slipi vérifie aussi à 20 h si l’écran est déjà éteint.

Entre 20 h et 6 h, déverrouiller le téléphone annule la tentative automatique en cours, même si elle a duré plusieurs heures. Une notification qui éclaire l’écran verrouillé ne l’annule pas. Si la dernière mise en veille est à 5 h, l’estimation de l’endormissement commence au plus tôt à 5 h. Slipi recherche ensuite une période de calme prolongé. Il reste possible de corriger les horaires à la main.

À partir de 6 h, le suivi automatique se termine après 8 minutes d’utilisation continue de l’écran déverrouillé, avec un minimum de 20 minutes de suivi. Il s’arrête aussi au déclenchement du réveil Slipi ou au bout de 14 heures. On peut l’arrêter depuis la notification ou l’application.

La rubrique **Réglages** permet de désactiver le mode automatique, de démarrer une session manuellement, de choisir l’heure de validation du soir et d’autoriser l’historique de l’écran. Cet accès facultatif aux données d’utilisation permet de retrouver des nuits récentes et de repérer des périodes sans micro. Les événements accessibles dépendent d’Android.

Après un redémarrage ou une mise à jour, ouvre Slipi pour réarmer le suivi. En cas d’arrêt forcé, de permission retirée ou de restriction de batterie, vérifie la présence de la notification. Téléphone complètement éteint, le micro, les capteurs et le réveil ne fonctionnent pas.

## Réveil

Avec une limite à 9 h et une avance d’une heure, Slipi programme d’abord l’alarme Android de 9 h. Entre 8 h et 9 h, il cherche plusieurs minutes consécutives compatibles avec un éveil ou un sommeil léger et des signaux complémentaires. L’estimation des cycles précédents pondère ces indices. Un seul bruit ou une absence de données ne suffit pas. Si l’analyse ne permet pas de choisir, le réveil reste fixé à 9 h. Le mode **Fixe** désactive l’anticipation.

La sonnerie monte progressivement et utilise le volume des alarmes du téléphone. Vérifie ce volume et les éventuelles restrictions du mode Ne pas déranger. Si l’écran de réveil ne s’ouvre pas, la notification permet d’arrêter la sonnerie. Fais un essai à une heure proche avant de compter sur le réveil pour un rendez-vous important.

## Lecture du journal

- Slipi conserve une nuit principale par date de réveil. Pour ajouter une nuit passée, utilise le signe **+** dans le journal.
- La durée affichée correspond à l’intervalle entre l’endormissement et le réveil, diminué des éveils repérés. Les minutes indéterminées restent dans cet intervalle.
- La courbe représente des hypothèses par fenêtres de deux minutes. Touche un segment pour lire ses horaires ou ouvre **Voir tous les horaires**. La ligne pointillée entre le sommeil léger et le sommeil profond indique les périodes indéterminées.
- Les statistiques couvrent la semaine civile, le mois, l’année et tout l’historique. Touche une phase pour suivre son évolution. Les pourcentages utilisent comme base l’ensemble des intervalles, y compris les éveils et les données manquantes.
- Les sons correspondent à des minutes avec détection dans la pièce. Plusieurs catégories peuvent se chevaucher au cours d’une minute. Dans une nuit, touche une catégorie détectée pour afficher ses créneaux.

## Apprentissage et limites

L’algorithme ajuste les horaires à partir des validations explicites et des corrections. Il pondère les observations selon leur ancienneté, le jour et les indices sonores. Les validations automatiques à 20 h, modifiables dans Réglages, ne servent pas de vérité pour cet apprentissage. Si Android reporte la tâche, la validation est rattrapée à la synchronisation suivante. Les seuils de bruit, de mouvement et de régularité sonore sont adaptés au fil des nuits, y compris celles sans correction.

Le modèle YAMNet reconnaît des catégories de sons. Ses poids restent fixes. L’application utilise les résultats, le volume, la régularité acoustique, le mouvement du téléphone, la lumière disponible et l’écran pour proposer des phases. Elle lisse les transitions par programmation dynamique et tient compte des cycles déduits des séquences précédentes. Les sons ambigus ne deviennent pas des ronflements sur la seule base du cycle.

Ces hypothèses n’ont pas été validées médicalement. Le téléphone ne mesure pas l’activité cérébrale ni les mouvements oculaires. Le sommeil paradoxal est particulièrement incertain. Le micro peut manquer une respiration faible, confondre des sons ou entendre une autre personne. L’application ne mesure pas le débit respiratoire et ne permet pas de diagnostiquer une apnée. [Principes des phases du sommeil, NHLBI](https://www.nhlbi.nih.gov/health/sleep/stages-of-sleep) et [étude comparative d’applications sur téléphone](https://pubmed.ncbi.nlm.nih.gov/31674096/).

## Confidentialité

Le son est traité en mémoire, sans sauvegarde audio ni transcription. L’application garde localement les horaires, les profils statistiques, les phases et des résumés par minute. La sauvegarde automatique Android est désactivée. Les réglages du réveil utilisent le stockage Android disponible avant le déverrouillage. **Exporter en CSV** crée un fichier à l’emplacement que tu choisis. Le fichier contient des données personnelles. **Effacer toutes mes données** réinitialise Slipi et désactive son réveil.

## Compilation Windows

Les sources Java, les ressources, le modèle, la police et le moteur ARM64 sont fournis. Le script utilise PowerShell 7, un JDK 17 et les outils Android SDK 36.0.0 avec la plateforme android-36. Le fichier WAV est déjà inclus. Sa génération avec Python 3 est facultative.

```powershell
./build.ps1 -Sdk $env:ANDROID_HOME -Jdk $env:JAVA_HOME -Test
```

Le script produit le fichier `Slipi.apk` dans le dossier `build` voisin et utilise le dossier privé `signature` voisin pour la clé de signature. Les paramètres `-Out` et `-Keys` permettent de changer ces emplacements. Conserve ensemble le trousseau et son mot de passe, séparément des sources. Pour mettre à jour l’installation sans perdre le journal, réutilise la même clé. Elle est restée sur le PC de création, hors de cette archive. Une nouvelle clé ne permet pas de mettre à jour l’application déjà installée.

L’option `-Test` exécute les tests de calcul. L’option `-QA` crée un APK de test distinct, avec un journal simulé et une alarme silencieuse. Les exemples audio utilisés pendant les essais sur le Fairphone ne sont pas inclus. Le test sonore complémentaire est facultatif. Pour le reproduire, placer dans le dossier voisin `qaAssets` des fichiers PCM signés 16 bits mono à 16 kHz, nommés selon les préfixes utilisés par `tests/QA.java`.

```powershell
./build.ps1 -QA -Test
adb install -r ../build/Slipi-qa.apk
adb shell am instrument -w fr.slipi.qa/fr.slipi.app.QA
```

## Licence

Le code original de Slipi, y compris celui de la version 1.3, est distribué sous la [licence publique générale GNU version 3 uniquement](LICENSE) (`GPL-3.0-only`).

Tu peux étudier, modifier et redistribuer Slipi selon les conditions de cette licence. Le logiciel est fourni sans garantie. Les composants tiers conservent leurs licences respectives.

## Composants

- [YAMNet de Google Research](https://github.com/tensorflow/models/tree/master/research/audioset/yamnet), modèle [MediaPipe float32 version 1](https://storage.googleapis.com/mediapipe-models/audio_classifier/yamnet/float32/1/yamnet.tflite), Apache 2.0. La liste des 521 classes est intégrée au fichier.
- [Google AI Edge LiteRT](https://github.com/google-ai-edge/LiteRT) 1.4.0, composants litert et litert-api, [Apache 2.0](assets/Apache-2.0.txt). Les [mentions du moteur](assets/LiteRT-LICENSE.txt) sont incluses.
- [Manrope](https://github.com/google/fonts/tree/main/ofl/manrope), The Manrope Project Authors, [SIL OFL 1.1](assets/OFL.txt).
- Les sons de vérification provenaient d’[ESC-50 de Karol J. Piczak](https://github.com/karolpiczak/ESC-50) et d’une voix de synthèse locale. Ils n’ont pas servi à entraîner le modèle et ne figurent pas dans l’APK.
