#!/usr/bin/env bash
# Crée la clé de signature de Rapt Royal et l'envoie dans les secrets GitHub du dépôt.
# À lancer UNE SEULE FOIS, depuis le dossier du projet, après avoir créé le dépôt GitHub.
# Prérequis : keytool (fourni avec Java) et, idéalement, la commande gh connectée (gh auth login).
set -euo pipefail
cd "$(dirname "$0")/.."

KS=release.jks
ALIAS=raptroyal

if [ -f "$KS" ]; then
  echo "Une clé $KS existe déjà : je ne l'écrase pas (toutes les mises à jour doivent garder la même clé)."
  exit 1
fi

PASS=$(LC_ALL=C tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24)
keytool -genkeypair -keystore "$KS" -storetype PKCS12 -alias "$ALIAS" -keyalg RSA -keysize 4096 \
  -validity 36500 -storepass "$PASS" -keypass "$PASS" -dname "CN=Rapt Royal"

{
  echo "Fichier : $KS"
  echo "Alias   : $ALIAS"
  echo "Mot de passe (magasin et clé) : $PASS"
} > signing.txt

B64=$(base64 < "$KS" | tr -d '\n')

if command -v gh >/dev/null 2>&1; then
  printf '%s' "$B64"  | gh secret set KEYSTORE_BASE64
  printf '%s' "$PASS" | gh secret set KEYSTORE_PASSWORD
  printf '%s' "$ALIAS" | gh secret set KEY_ALIAS
  printf '%s' "$PASS" | gh secret set KEY_PASSWORD
  echo "✔ Secrets GitHub enregistrés. Poussez sur main : GitHub Actions publiera l'APK."
else
  echo "La commande gh n'est pas installée. Ajoutez ces 4 secrets à la main"
  echo "(GitHub > Settings > Secrets and variables > Actions > New repository secret) :"
  echo "  KEYSTORE_BASE64   = contenu de keystore.base64.txt"
  echo "  KEYSTORE_PASSWORD = $PASS"
  echo "  KEY_ALIAS         = $ALIAS"
  echo "  KEY_PASSWORD      = $PASS"
  printf '%s' "$B64" > keystore.base64.txt
fi

echo
echo "IMPORTANT : sauvegardez $KS et signing.txt hors du dépôt (ils sont ignorés par git)."
echo "Si cette clé est perdue, les téléphones ne pourront plus se mettre à jour sans désinstaller."
