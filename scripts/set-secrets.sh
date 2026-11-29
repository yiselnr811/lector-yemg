#!/usr/bin/env bash
# Sube TU JKS y sus datos a GitHub Secrets. Nada queda en el repositorio.
# Uso: scripts/set-secrets.sh /ruta/a/mi.jks usuario/repositorio
set -euo pipefail
JKS="${1:?ruta al .jks}"; REPO="${2:?usuario/repositorio}"
read -r -p "Alias de la clave: " ALIAS
read -r -s -p "Contraseña del keystore: " STOREPASS; echo
read -r -s -p "Contraseña de la clave (Enter = igual): " KEYPASS; echo
KEYPASS="${KEYPASS:-$STOREPASS}"
SHA="$(keytool -list -v -keystore "$JKS" -alias "$ALIAS" -storepass "$STOREPASS" | grep -m1 'SHA256:' | awk '{print $2}')"
[ -n "$SHA" ] || { echo "No pude leer el SHA-256 (¿alias/contraseña correctos?)"; exit 1; }
base64 -w0 "$JKS" | gh secret set KEYSTORE_BASE64 -R "$REPO"
printf %s "$STOREPASS" | gh secret set KEYSTORE_PASSWORD -R "$REPO"
printf %s "$ALIAS"     | gh secret set KEY_ALIAS -R "$REPO"
printf %s "$KEYPASS"   | gh secret set KEY_PASSWORD -R "$REPO"
printf %s "$SHA"       | gh secret set EXPECTED_CERT_SHA256 -R "$REPO"
echo "Secretos cargados. SHA-256 de tu certificado: $SHA"
