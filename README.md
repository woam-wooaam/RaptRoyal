# Rapt Royal

Jeu Android en 3D de combat en équipes (Rouge contre Bleu). Le but : enlever le **Roi Patate** de l'équipe adverse et le porter jusqu'à son propre trône. On change de classe en marchant sur un chapeau dans son château. Le jeu se joue en solo contre des bots ou à plusieurs en **LAN via le Wi-Fi**, et il intègre un **système de mise à jour**.

Le jeu, son nom, ses règles, ses cartes, son interface et le Roi Patate sont originaux. Les personnages et les décors 3D viennent des packs **KayKit** de Kay Lousberg (licence CC0, domaine public) et la police est **Lilita One** (licence SIL OFL) : voir `assets/licences/`.

## Prise en main

- **Pouce gauche** : bouger (le joystick apparaît sous le doigt).
- **Bouton rouge** : attaquer la cible entourée de rouge (visée assistée). Glisser depuis le bouton pour viser soi-même : une ligne ou un cône s'affiche au sol.
- **Bouton bleu** : roulade, invulnérable pendant 0,24 s, recharge 2,2 s.
- **Zone rouge au sol** devant un ennemi : son coup arrive, il faut s'écarter.
- **SAISIR** apparaît seulement quand le roi ennemi est à portée.
- Une **balise lumineuse** et une flèche au sol montrent toujours l'objectif du moment.
- Un tutoriel en 4 cartes s'affiche à la première partie (et peut être revu depuis « Comment jouer »).
- Trois niveaux de difficulté des bots : Facile, Normal, Difficile.

## Cartes et relief

Cinq cartes, au choix dans le menu (l'hôte LAN impose la sienne aux joueurs qui rejoignent) :

| Carte | Particularités |
|---|---|
| Vallée de la Rivière | Châteaux sur plateaux, rivière et 3 ponts, collines d'archers |
| Le Grand Lac | Lac central traversé par une chaussée, étangs |
| Les Collines | Relief en escalier, colline centrale à 2 niveaux |
| Les Forteresses | Châteaux perchés, douves et pont-levis, longues rampes |
| La Citadelle | Grands châteaux à trois niveaux : neuf salles meublées, escaliers, salle du trône |

- On ne grimpe pas une falaise : il faut passer par les **pentes**.
- Tirer depuis les hauteurs porte plus loin (+15 % par niveau), et le relief arrête les tirs venus d'en bas.
- L'**eau peu profonde** ralentit ; l'**eau profonde** ne se traverse que par les ponts.

Les cartes sont de simples fichiers texte dans `core/src/main/resources/maps/` (le format est décrit dans `GameMap.java`). Le script `tools/maps/gen_maps.py` les génère, avec une symétrie gauche/droite garantie. Après une modification, lancez `MapTest` pour vérifier que tout reste accessible.

## Règles

| Classe | Rôle |
|---|---|
| Paysan | Classe de départ, bâton |
| Guerrier | 160 PV, épée puissante |
| Archer | Flèches à longue portée |
| Mage | Boule de feu à dégâts de zone |
| Soigneur | Ses tirs soignent les alliés et piquent les ennemis |
| Ouvrier | Casse les portes ×4, répare la sienne, extrait le minerai |

- Chaque château n'a qu'**une porte**. La porte ennemie bloque l'entrée : il faut la détruire. Une porte détruite reste ouverte jusqu'à ce qu'un ouvrier l'ait **entièrement** réparée. Une porte intacte peut être **renforcée** par l'ouvrier : ferrée, puis blindée (solidité doublée). Son apparence suit son état.
- **Minerai** : 4 coups de pioche sur un rocher doré. On le rapporte au trône pour ajouter une pièce d'armure à son roi (6 au maximum). Plus le roi est blindé, plus celui qui l'enlève avance lentement.
- Un roi lâché au sol rentre seul au château au bout de 30 s, ou après 2,5 s si un allié reste près de lui sans ennemi autour.
- 3 livraisons = victoire. Sinon, le meilleur score gagne au bout de 8 minutes. Une nouvelle manche démarre ensuite automatiquement.
- Les équipes sont complétées par des bots (de 1 à 8 joueurs par équipe, réglable dans le menu). Un humain qui rejoint la partie prend la place d'un bot.

**Commandes** : le pouce gauche déplace le personnage. Le pouce droit sert à viser en glissant et à attaquer. Un simple appui à droite vise automatiquement l'ennemi le plus proche. Le bouton **SAISIR** enlève ou lâche le roi : il clignote quand le roi est à portée.

## Mode LAN (Wi-Fi)

1. Tous les téléphones doivent être sur le **même Wi-Fi**. On peut aussi utiliser le **point d'accès** d'un des téléphones.
2. Un joueur choisit **Créer une partie LAN**. Son IP s'affiche en bas à gauche de l'écran.
3. Les autres choisissent **Rejoindre une partie LAN**. La partie apparaît automatiquement. Sinon, ils saisissent l'IP de l'hôte.

Fonctionnement technique : l'hôte fait tourner la simulation à 30 Hz. Les clients envoient leurs commandes et reçoivent l'état complet du monde 30 fois par seconde.

| Port | Usage |
|---|---|
| UDP 47777 | Annonce des parties |
| TCP 47778 | Partie |
| TCP 47779 | Distribution de l'APK |

Certains Wi-Fi publics ou d'entreprise isolent les appareils entre eux. Le mode LAN n'y fonctionne pas : utilisez alors un point d'accès mobile.

## Mises à jour

L'application se met à jour de deux façons.

1. **En ligne.** Au lancement, l'application lit `update.json` dans la dernière release GitHub du dépôt. Si une version plus récente existe, elle propose de l'installer. Le bouton « Mises à jour » permet aussi de vérifier à la main.
2. **Par le Wi-Fi, sans Internet.** Quand un joueur rejoint un hôte qui a une version plus récente, l'application propose de télécharger l'APK **directement depuis l'hôte**, puis de l'installer.

L'installation passe par `PackageInstaller`. Avant d'installer, l'application vérifie que le fichier téléchargé est bien un APK de Rapt Royal, et qu'il est plus récent. Android refuse toute mise à jour qui n'est pas signée avec la même clé. Un APK piégé sur le réseau ne peut donc pas remplacer l'application. Lors de la première mise à jour, Android demande d'autoriser « Rapt Royal » à installer des applications.

## Compiler

### Option A : GitHub Actions (recommandée, active les mises à jour en ligne)

1. Créez un dépôt GitHub **public** et poussez-y ce dossier. Les releases d'un dépôt privé ne sont pas téléchargeables par l'application.
2. Une seule fois, lancez `./scripts/creer-cle-signature.sh`. Il faut Java installé, et de préférence la commande `gh` connectée. Le script crée la clé de signature et l'enregistre dans les secrets du dépôt. **Sauvegardez `release.jks` et `signing.txt`** en lieu sûr.
Sans ces secrets, chaque push produit seulement un **APK de test**, signé avec une clé jetable. On le télécharge dans l'onglet *Actions*, dans la section *Artifacts* de l'exécution. Il ne peut pas recevoir de mises à jour.
3. Poussez sur `main`. Le workflow `.github/workflows/release.yml` compile l'APK signé et publie une release `v1.0.N` qui contient l'APK et `update.json`. L'adresse de mise à jour est intégrée automatiquement.
4. Installez l'APK de la release sur les téléphones. Chaque push suivant sur `main` publie une nouvelle version, que les téléphones proposeront d'installer.

### Option B : Android Studio

Ouvrez le dossier dans Android Studio, puis lancez **Run**. L'APK de debug fonctionne en solo et en LAN. Les mises à jour par Wi-Fi marchent entre des APK compilés sur la même machine. La mise à jour en ligne n'est active que si vous compilez avec `-PupdateRepo=pseudo/RaptRoyal`.

Ligne de commande : `./gradlew assembleRelease -PupdateRepo=pseudo/RaptRoyal -PversionCode=2`.

## Architecture

```
core/     Moteur partagé
  game/   Règles, carte à relief, bots, sérialisation (Java pur)
  net/    Réseau : découverte UDP, hôte/client TCP, serveur APK, sessions
  scene/  Rendu 3D libGDX : terrain, modèles, caméra
app/      Android : menus, activité de jeu libGDX, interface tactile, mises à jour
desktop/  Version ordinateur qui produit des captures d'écran du rendu (CI)
tools/    Tests JVM, générateurs de cartes, de textures et de sons (tous originaux)
```

Chaque push sur une branche autre que `main` lance le workflow *Aperçu* : il compile un APK de test et publie des captures du rendu 3D de chaque carte sur la branche `screenshots`.

Les tests se lancent sans Android :

```
javac -d out $(find core/src/main/java/fr/raptroyal/game core/src/main/java/fr/raptroyal/net -name '*.java') tools/jvmtest/*.java
cp -r core/src/main/resources/maps out/
java -cp out MapTest              # chaque carte : lecture, symétrie, objectifs accessibles
java -cp out SimTest 4 30 lac     # 30 min de partie entre bots sur une carte
java -cp out LanTest              # hôte + clients en local, carte transmise, refus de version, APK
```

Pour faire évoluer le jeu : toute modification des règles ou du protocole doit incrémenter `Net.PROTOCOL`. Les versions différentes refusent de jouer ensemble, et la mise à jour LAN prend le relais.
