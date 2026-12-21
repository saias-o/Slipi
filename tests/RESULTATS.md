# Vérifications de Slipi 1.3

## Calculs

Les 55 contrôles de `Checks.java` ont réussi avec le JDK 17. Ils couvrent les mises en veille, le passage de minuit, le changement d’heure, la validation automatique, les corrections, les périodes sans signal, les statistiques, la décision de réveil et l’influence des cycles déjà estimés.

## Fairphone 6 sous Android 16

Les essais avec données simulées ont utilisé l’application distincte `fr.slipi.qa`, désinstallée après vérification. La version personnelle `fr.slipi.app` a été installée avec un journal vide. La signature APK v3 et la correspondance entre l’APK fourni et celui installé ont été vérifiées.

- Chargement du modèle YAMNet sur le téléphone, stockage des résumés, affichage de l’accueil, du journal, de la fenêtre du réveil et des graphiques.
- La tentative abandonnée avant 5 h est ignorée. L’intervalle de 5 h à 9 h est retenu dans la simulation. La dette varie avec l’objectif enregistré.
- Dans la version de test, les sept nuits fictives totalisent 47 h 42 pour un objectif de 56 h, soit une dette simulée de 8 h 18. Aucun de ces relevés n’est fourni dans le journal personnel.
- Vérification du défilement sur le Fairphone. La dette reste sous le premier écran, puis la barre du bas passe à Stats et revient à Ce soir quand on remonte.
- Estimation d’une nuit avec capteurs simulés sans autorisation d’historique de l’écran, y compris un début de sommeil décalé à cause de voix détectées.
- Rattrapage de la validation du soir, confirmation manuelle, correction persistante, suppression d’une nuit et effacement du journal de test.
- Programmation de la limite à 9 h et essai accéléré de l’alarme silencieuse en version de test. L’entrée dans le service d’alarme a été observée environ 1,4 seconde après la cible de test. Le fichier de sonnerie a été décodé sans lecture audible.
- Sur la version personnelle, service d’attente au premier plan, autorisations de notifications et de micro présentes, événement Android de 20 h programmé et écoute de la mise en veille enregistrée.

## Reconnaissance sonore

Test de fonctionnement ciblé sur des extraits de la [collection ESC-50](https://github.com/karolpiczak/ESC-50) et sur une phrase de synthèse locale. Le tableau compte des fenêtres d’environ une seconde. L’étiquette du fichier s’applique à l’extrait entier, qui peut aussi contenir du silence, d’autres sons ou des transitions. Ces chiffres ne mesurent donc pas la précision sur une nuit et ne constituent pas une validation indépendante. Les mêmes extraits ont servi à ajuster les seuils.

| Extraits | Fenêtres | Ronflement | Respiration | Voix | Déplacement | Autre | Sans attribution |
|---|---:|---:|---:|---:|---:|---:|---:|
| Ronflements, 8 fichiers | 40 | 27 | 2 | 7 | 0 | 0 | 4 |
| Respiration, 8 fichiers | 40 | 1 | 12 | 1 | 1 | 5 | 20 |
| Pas, 8 fichiers | 40 | 0 | 0 | 0 | 26 | 0 | 14 |
| Parole synthétique, 1 fichier | 11 | 0 | 0 | 11 | 0 | 0 | 0 |

## Limites

Il n’y a pas eu de nuit complète de test, de comparaison à une polysomnographie, de capture réelle du micro de l’utilisateur, de mesure d’autonomie nocturne ou de réveil sonore réel sur écran verrouillé. Les données de phase restent expérimentales. Les faux positifs, les sons manqués et les différences de placement du téléphone peuvent influencer les résultats.
