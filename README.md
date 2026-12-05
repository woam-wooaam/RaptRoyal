# Rapt Royal

Jeu Android de combat en équipes (Rouge contre Bleu). Le but : enlever le **Roi Patate** de l'équipe adverse et le porter jusqu'à son propre trône. On change de classe en marchant sur un chapeau dans son château. Le jeu se joue en solo contre des bots ou à plusieurs en **LAN via le Wi-Fi**, et il intègre un **système de mise à jour**.

Les personnages, les graphismes et le nom sont originaux : tout est dessiné en code, sans aucune image externe.

## Règles

| Classe | Rôle |
|---|---|
| Paysan | Classe de départ, bâton |
| Guerrier | 160 PV, épée puissante |
| Archer | Flèches à longue portée |
| Mage | Boule de feu à dégâts de zone |
| Soigneur | Ses tirs soignent les alliés et piquent les ennemis |
| Ouvrier | Casse les portes ×4, répare la sienne, extrait le minerai |

- Chaque château n'a qu'**une porte**. La porte ennemie bloque l'entrée : il faut la détruire. Une porte détruite reste ouverte jusqu'à ce qu'un ouvrier l'ait **entièrement** réparée.
- **Minerai** : 4 coups de pioche sur un rocher doré. On le rapporte au trône pour ajouter une pièce d'armure à son roi (6 au maximum). Plus le roi est blindé, plus celui qui l'enlève avance lentement.
- Un roi lâché au sol rentre seul au château au bout de 30 s, ou tout de suite si un allié le touche.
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
app/src/main/java/fr/raptroyal/
  game/   Moteur en Java pur (sans Android) : carte, règles, bots, sérialisation
  net/    Réseau : découverte UDP, hôte/client TCP, serveur APK, sessions solo/hôte/client
  *.java  Android : menus, surface de jeu, rendu Canvas, contrôles tactiles, mises à jour
tools/jvmtest/  Tests exécutables sur un PC (simulation de bots, test LAN complet)
```

Les tests se lancent sans Android :

```
javac -d out $(find app/src/main/java/fr/raptroyal/game app/src/main/java/fr/raptroyal/net -name '*.java') tools/jvmtest/*.java
java -cp out SimTest 4 30   # 30 min de partie entre bots
java -cp out LanTest        # hôte + clients en local, refus de version, APK, découverte
```

Pour faire évoluer le jeu : toute modification des règles ou du protocole doit incrémenter `Net.PROTOCOL`. Les versions différentes refusent de jouer ensemble, et la mise à jour LAN prend le relais.
