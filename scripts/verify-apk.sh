#!/usr/bin/env bash
# Verifica la firma de la APK con apksigner y la compara con EXPECTED_CERT_SHA256. Falla si no coincide.
set -euo pipefail
APK="${1:?uso: verify-apk.sh <apk>}"
BT="$(ls -d "${ANDROID_HOME:?ANDROID_HOME no definido}"/build-tools/* | sort -V | tail -1)"
"$BT/apksigner" verify --verbose --print-certs "$APK" | tee /tmp/certs.txt
GOT="$(grep -m1 'certificate SHA-256 digest' /tmp/certs.txt | awk '{print $NF}' | tr -d ':' | tr 'A-F' 'a-f')"
[ -n "${EXPECTED_CERT_SHA256:-}" ] || { echo "ERROR: define el secreto EXPECTED_CERT_SHA256"; exit 1; }
WANT="$(echo "$EXPECTED_CERT_SHA256" | tr -d ': ' | tr 'A-F' 'a-f')"
[ "$GOT" = "$WANT" ] || { echo "ERROR: certificado de la APK ($GOT) != esperado ($WANT)"; exit 1; }
echo "$GOT" > "$(dirname "$APK")/cert-sha256.txt"
echo "OK: la APK está firmada con el certificado esperado."
