# SpotMyCar : document de contexte du projet

> Document vivant. À mettre à jour à chaque décision. Dernière mise à jour : 27 décembre 2026.

## En une phrase

Une app Android qui note toute seule où la voiture est garée, y compris en parking
souterrain où le GPS ne passe pas, et qui aide à la retrouver.

## Décisions verrouillées

| Sujet | Décision | Pourquoi |
|---|---|---|
| Plateforme | Android d'abord, iOS plus tard | Trouver le public Android avant d'investir dans iOS |
| Langage | Kotlin natif (pas Flutter) | Décision prise après le pivot ; ne plus y revenir avant le lancement |
| Interface | Jetpack Compose (Material 3) | Moins de fichiers, standard actuel d'Android |
| Stockage | Sur le téléphone uniquement (SharedPreferences) | Pas de compte, pas de serveur, confidentialité totale |
| Marché | Maroc d'abord, puis international | Français, anglais et arabe dès la v1 |
| Distribution | Lien direct (APK) + Google Play en parallèle | Google impose ~3 semaines à un compte neuf ; le lien direct est disponible tout de suite |
| Hébergement | GitHub (code, page web, fichier à télécharger) | Gratuit, et l'app n'a aucun serveur à faire tourner |
| Direction visuelle | « SpotMyCar Prototype v2 » (Claude Design) : thème clair, fond `#F4F7FD`, bleu `#1F6BFF` (garer), violet `#8B6CF6` (retrouver), police Plus Jakarta Sans | Choisie le 13 novembre 2026 ; remplace le prototype 3a « sombre technique » du 12 novembre |
| Identifiant de l'app | `app.spotmycar.android` | Définitif une fois publié sur Google Play |
| Android minimum | Android 8.0 (API 26) ; cible Android 16 (API 36) | API 36 est exigée par Google Play pour toute nouvelle app |
| Podomètre | v1 : les pas font baisser la distance pendant le guidage quand le GPS ne passe plus (≈ 0,7 m par pas). v1.1 : enregistrer le trajet voiture → sortie et le refaire à l'envers | Décidé le 18 novembre 2026 : petit et sûr pour le lancement ; le trajet complet est la grande mise à jour suivante |
| Ordre des sources pendant le guidage | Cascade du plus sûr au moins sûr : GPS précis (≤ 15 m) → pas depuis le dernier point sûr → position approximative (Wi-Fi, antennes) seulement si elle est plus précise et cohérente → dernière position connue (< 3 min) comme point de départ → au-delà de 60 m d'incertitude, les repères guident. Longueur du pas mesurée au GPS quand on marche dehors | Décidé le 26 novembre 2026 (`location/PositionFusion.kt`, testé par `PositionFusionTest`) |
| Sauvegarde automatique | La coupure Bluetooth n'enregistre plus tout de suite : attente de 2 min (une reconnexion annule), vérification que la voiture est à l'arrêt (deuxième position GPS), puis comparaison avec la place existante. Une place avec niveau, zone, note ou photo n'est jamais remplacée sans réponse à « Nouvelle place ? » (notification ou app) | Décidé le 10 décembre 2026, phase 1 de l'audit (`bluetooth/ParkingDecision.kt`, testé par `ParkingDecisionTest`) |
| Fiabilité | Deux mesures séparées : la position enregistrée (seul un GPS réel peut être « élevé » ; une dernière position connue = entrée du parking) et les repères. La boussole perturbée est signalée (« faites un 8 ») | Décidé le 10 décembre 2026, phase 1 de l'audit (`Reliability.kt`, `CompassQuality.kt`, testés) |
| Position de la voiture | La coupure est notée avant de chercher la position. Un service visible de 30 s laisse au GPS le temps de répondre. Chaque position est jugée sur son erreur réelle (précision + trajet possible entre la mesure et la coupure) ; la plus sûre est gardée. Sans position correcte, l'app en attend une pendant 20 min au plus. Une coupure est ignorée si la voiture est encore connectée | Décidé le 27 décembre 2026 (`bluetooth/ParkingFix.kt`, `ParkingFixService.kt`, `CarLink.kt`, simulé par `ParkingSimulationTest`) |

## Principes du produit

1. **Le GPS absent est le cas normal.** Étage, zone et photo sont le fonctionnement
   principal, pas un plan B.
2. **Zéro effort.** L'enregistrement automatique par Bluetooth est ce qui distingue
   l'app : les concurrents échouent parce qu'ils demandent un geste au moment où
   l'on est le moins motivé.
3. **Automatique par défaut.** Après « Park my car », aucune saisie : le téléphone écoute
   ses capteurs. Le mode de secours ne s'affiche que si la fiabilité est trop basse, et ne
   demande qu'un seul geste (confirmer l'étage ou prendre une photo).
4. **La fiabilité est toujours visible** : un pourcentage à l'enregistrement, une pastille
   « Direction fiable » ou « Direction estimée · ± N m » pendant le guidage.
5. **Règle du pic et de la fin.** L'écran « Trouvée ! » clôt le parcours sur une note heureuse.
6. **Deux gestes sur l'accueil** : « Park my car » et « Find my car ». Celle qui sert est mise
   en avant (bleue sans voiture enregistrée, violette avec).
7. **Thème clair bleu**, cartes blanches très arrondies, gros chiffres.

## Ce que fait la v1

- **Lancement** : la spirale, le nom, la phrase d'accroche (une seconde et demie).
- **Introduction** (une fois) : trois pages — la place s'enregistre seule ; niveau, zone, place ; on vous ramène.
- **Mise en route** (juste après l'introduction) : une autorisation par écran, avec sa raison et un seul bouton —
  position, choix de la voiture (Bluetooth), position « toujours », notifications. Chaque étape peut être remise à
  « Plus tard » ; celles déjà réglées ne s'affichent pas.
- **Refus définitif** : après deux refus, Android n'affiche plus sa fenêtre. L'app le détecte et le bouton ouvre
  alors directement les paramètres de l'app (mise en route, Réglages, guidage, alertes).
- **Accueil** (onglet) : deux grands boutons **ronds**, « Park my car » et « Find my car ». Voiture enregistrée :
  « Find my car » passe **en premier et en grand**, « Park my car » devient petit et discret (26 nov. 2026). Avec une voiture
  enregistrée : ses repères, sa fiabilité, la photo, « Modifier la place » et le partage. Les places précédentes
  ne sont plus sur l'accueil : elles sont dans l'Historique. Seule exception (26 nov. 2026) : quand aucune
  voiture n'est enregistrée, l'accueil montre le **dernier stationnement** (une seule ligne) ; tous les autres sont dans l'Historique.
- **Park** : « Détection automatique » (GPS, Bluetooth de la voiture, baromètre : l'état réel de chaque
  signal) → « Voiture localisée automatiquement » avec le pourcentage de fiabilité, ou « Position
  incertaine » (mode de secours) → « Confirmez l'étage » (niveau, zone, numéro, photo, repère ; tout est
  facultatif) → « Votre voiture est enregistrée ! » avec les sources utilisées.
- **Find** : directement le guidage (l'écran « Recherche de votre voiture » est retiré le 26 nov. 2026) : des pas
  mènent vers la voiture, distance en gros, aucun message technique (recherche, GPS, précision estimée) ;
  seule la pastille « Direction fiable » quand c'est le cas, changement d'étage estimé par le
  baromètre, podomètre sous terre (la distance baisse à chaque pas sans GPS), itinéraire Google Maps, photo → « Trouvée ! ».
- **Historique** (onglet) : places du mois, durée moyenne, liste des places précédentes (sans photo, 50 au plus).
- **Réglages** (onglet) : mise en route de l'automatique en étapes à cocher, aide Xiaomi / Oppo / Huawei,
  politique de confidentialité, revoir l'introduction, et l'entrée **Alertes**.
- **Alertes** (depuis les Réglages, plus un onglet) : parking qui ferme (rappel 15 min avant), durée maximale,
  stationnement gratuit, et l'enregistrement automatique par coupure Bluetooth. Alarmes programmées sur le téléphone.
- **Partage** : message prêt (lien de carte, niveau, zone, place, repère) à copier, ou à envoyer par
  WhatsApp, SMS ou une autre app (avec la photo).

## Plan des fichiers

```
app/src/main/java/app/spotmycar/android/
  MainActivity.kt              l'unique écran Android
  data/ParkingSpot.kt          ce qu'est une « place » (niveau, zone, place, repère, photo, position)
  data/ParkingStore.kt         la place en cours
  data/HistoryStore.kt         l'historique des places précédentes
  data/AppSettings.kt          réglages (automatique, introduction, alertes)
  location/LocationFetcher.kt  obtenir la position sans bloquer
  location/Guidance.kt         position en direct et boussole pour le guidage
  location/PlaceNamer.kt       nom du lieu (« Carrefour Anfa »), si Internet le permet
  bluetooth/CarBluetoothReceiver.kt   LE cœur : (dé)connexion Bluetooth -> coupure notée ou annulée
  bluetooth/ParkingDecision.kt  règles : coupure courte, encore en route, même place, « Nouvelle place ? »
  bluetooth/ParkingCommitReceiver.kt  vérification 2 min après la coupure ; réponse à « Nouvelle place ? »
  bluetooth/ParkingFix.kt      quelle position dit le mieux où est la voiture, et à combien de mètres près
  bluetooth/ParkingFixService.kt  30 secondes de GPS juste après la coupure, app fermée
  bluetooth/CarLink.kt         la voiture est-elle connectée en ce moment ?
  data/PendingParking.kt       la coupure en attente de vérification ou de réponse
  bluetooth/BluetoothHelper.kt appareils associés, état de l'automatique
  alerts/AlertScheduler.kt     programme les alertes (fermeture, durée, gratuité)
  alerts/AlertReceiver.kt      affiche l'alerte ; reprogramme après redémarrage
  notify/Notifier.kt           notifications
  util/Photos.kt, Actions.kt, SpotText.kt   photos ; cartes, partage ; petites phrases
  location/StepCounter.kt      podomètre : signal à chaque pas (capteur du téléphone)
  location/PositionFusion.kt   « où suis-je ? » : cascade GPS → pas → position approximative, longueur du pas mesurée
  location/Barometer.kt        baromètre : pression près de la voiture, écart de niveaux au retour
  location/Reliability.kt      fiabilité de la position (GPS réel ou entrée du parking) et score des repères
  location/CompassQuality.kt   boussole fiable ou perturbée (calibration)
  ui/theme/Theme.kt            couleurs et police de la direction « clair bleu » (prototype v2)
  ui/Common.kt, Widgets.kt     briques visuelles : boutons, cartes, spirale, lignes de signal, fiabilité
  ui/HomeScreen.kt             accueil : cartes « Park my car » et « Find my car »
  ui/ParkFlowScreens.kt        lancement, détection auto, voiture localisée, mode de secours, enregistrée
  ui/FindScreens.kt            recherche, « Trouvée ! »
  ui/GuideScreen.kt            guidage par pas, fiabilité, changement d'étage
  ui/SetupScreen.kt            mise en route : les autorisations, une par écran
  ui/Permissions.kt            demande d'autorisation qui gère le refus définitif
  ui/…                         Introduction, repères (SaveScreen), Historique, Alertes, Réglages,
                               photo et partage (Overlays.kt)
app/src/main/res/font/         Plus Jakarta Sans (licence : licenses/PlusJakartaSans-OFL.txt)
app/src/main/res/values*/strings.xml   textes EN / FR / AR (générés par tools/gen_strings.py)
docs/                          page web + politique de confidentialité (GitHub Pages)
.github/workflows/build.yml    compilation automatique et publication de l'APK
```

## État

- [x] Code de l'app écrit (v1 complète)
- [x] Page web et politique de confidentialité rédigées
- [x] Compilation automatique préparée
- [x] Première compilation réussie sur GitHub (13 nov. 2026)
- [x] Nouvelle interface : « SpotMyCar Prototype v2 » appliqué (13 nov. 2026) : thème clair bleu, parcours Park / Find,
      baromètre et score de fiabilité. Compilé ; **pas encore testé sur téléphone.**
- [x] Mise en route des autorisations et gestion du refus définitif (13 nov. 2026). **Pas encore testé sur téléphone.**
- [x] Dépôt remis en ordre (16 nov. 2026) : les fichiers envoyés en vrac à la racine cassaient la compilation ;
      la dernière version qui compilait a été rétablie, avec la nouvelle spirale.
- [x] Accueil à boutons ronds, historique retiré de l'accueil, troisième onglet = Réglages (16 nov. 2026).
      **Pas encore testé sur téléphone.**
- [x] Page web aux couleurs du thème bleu ; bouton de téléchargement relié au dépôt (16 nov. 2026)
- [x] Phase 1 de l'audit (10 déc. 2026) : 4 défauts P0 corrigés (sauvegarde automatique vérifiée et protégée,
      entrée du parking ≠ voiture, boussole perturbée signalée). Testé par des tests automatiques ;
      **pas encore testé sur téléphone.**
- [ ] Test sur le Xiaomi : parcours manuel, parking sans GPS, Bluetooth automatique, alertes, boussole,
      baromètre (changement d'étage) et mode de secours
- [ ] Clé de signature créée et mise à l'abri
- [ ] Version 1.0.0 publiée en lien direct
- [ ] Compte Google Play Console ouvert et vérifié
- [ ] Test fermé : 12 testeurs pendant 14 jours
- [ ] Déclaration « position en arrière-plan » (formulaire + courte vidéo)
- [ ] Mise en production sur Google Play

## Points de vigilance

- **Clé de signature** : la même clé doit signer le lien direct ET la version Google
  Play (option « utiliser ma propre clé » à la première mise en ligne), sinon les
  personnes ayant installé le lien direct ne pourront pas passer à la version Play.
- **Position en arrière-plan** : Google Play l'examine à part (formulaire, vidéo,
  explication dans l'app, déjà en place). C'est le point le plus susceptible de retarder
  la validation.
- **Service de premier plan « location »** : depuis le 27 décembre 2026, l'app en utilise un pendant 30 s.
  Google Play demande de le déclarer aussi (« Foreground service permissions »), avec une vidéo.
- **Textes générés** : `tools/gen_strings.py` a une cinquantaine de textes de retard sur les fichiers XML.
  Ne pas le relancer avant la fusion de la PR #15, qui le resynchronise : il les effacerait.
- **Bluetooth de la voiture éteinte** : contact coupé, l'autoradio n'émet plus rien. Il ne peut donc pas servir
  de balise ; seule la position notée à la coupure ramène à la voiture.
- **Xiaomi / MIUI** : sans « démarrage automatique » et « pas de restriction de
  batterie », le téléphone peut ne pas réveiller l'app à la déconnexion Bluetooth.
- **Vérification des développeurs Android** : en 2027, Google étendra au monde entier
  l'obligation d'être un développeur vérifié, même pour un APK en lien direct.
- **Textes arabes** : à relire par un arabophone avant publication (y compris les nouveaux textes du 13 novembre).
- **Baromètre** : tous les téléphones n'en ont pas, et la pression change avec la météo. L'écart de
  niveaux n'est donc affiché que si la voiture a été garée il y a moins de deux heures, et il est
  présenté comme une estimation. La valeur « 0,36 hPa par niveau » (environ 3 m) est à vérifier sur le terrain.
- **Fiabilité** : le pourcentage est un score maison (GPS, Bluetooth, baromètre, repères confirmés), pas
  une mesure physique. Les seuils sont dans `location/Reliability.kt` et devront être ajustés après les tests.
- **Non repris du prototype v2** : le signal Wi-Fi (il faudrait scanner les réseaux, donc une autorisation
  de plus, et aucune carte des Wi-Fi de parking n'existe), le scan de QR code ou de pilier, et les photos
  d'illustration (remplacées par des dessins). Les pas du guidage sont une animation qui indique la
  direction ; ils ne comptent pas les vrais pas.
- **Page web** (`docs/`) : aux couleurs du thème bleu. Elle n'est pas encore en ligne : il faut activer
  GitHub Pages (voir `LANCEMENT.md`). Son bouton pointe vers la dernière version publiée, qui n'existe
  qu'après la v1.0.0.
- **Envoi de fichiers sur GitHub** : ne jamais déposer les fichiers en vrac à la racine du dépôt
  (« Add files via upload ») : chaque fichier a son dossier, sinon la compilation casse.

## Pour modifier un texte de l'app

Modifier la table dans `tools/gen_strings.py`, puis lancer :

```
python3 tools/gen_strings.py app/src/main/res
```

## Lancer l'app

Les étapes qui restent, dans l'ordre, sont dans [LANCEMENT.md](LANCEMENT.md).
