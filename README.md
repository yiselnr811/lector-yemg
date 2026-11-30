# LECTOR YEMG — Fases 1 y 2 (base, firma, CI, licencias)

Estado: fases 1-2 compiladas por CI y activadas en un teléfono real. **Fase 3 (escáner + OCR) escrita, sin compilar ni probar.** Pendientes: audio, PDF/TXT/DOCX, biblioteca.

Fase 3: CameraX + OpenCV (bordes, perspectiva, mejora) + Tesseract (spa/eng). Los modelos OCR los descarga el CI (`scripts/fetch-tessdata.sh`) y quedan dentro de la APK; sin ellos el workflow falla.

## Puesta en marcha (Termux)
1. `bash scripts/termux-setup.sh` y `gh auth login`
2. Crea un repo privado en GitHub, `git init`, `git remote add origin ...`
3. `bash scripts/set-secrets.sh /ruta/mi.jks usuario/repo`  (sube JKS + contraseñas + SHA-256 esperado a Secrets)
4. Genera tu clave maestra: descarga el artefacto `yemg-license-tool`, `unzip`, y
   `yemg-license/bin/yemg-license keygen --dir ~/yemg-master`
   (primera vez: haz un push inicial sin clave pública; el CI genera la herramienta aunque la app muestre "falta clave maestra")
5. Copia `~/yemg-master/master.pub` a `app/src/main/assets/master_public.b64`, commit y `bash scripts/release.sh`
6. Descarga la APK de `./dist` e instálala.

## Flujo de activación (simple)
Teléfono: muestra su **ID** (`XXXXX-XXXXX-XXXXX-XXXXX`) con botones Copiar / Compartir -> el usuario te lo envía.
Tú (offline, Termux):
`export YEMG_CERT_SHA256=<SHA-256 de tu JKS>` (una vez; ponlo en ~/.bashrc)
`yemg-license key --id <ID> --master ~/yemg-master/master.key --holder "Nombre" --out ~/storage/downloads`
-> crea `<ID>.png` (QR) y `<ID>.txt` (clave). Se lo envías por WhatsApp/correo.
Teléfono: "Escanear código QR", "Elegir imagen del QR" o pegar la clave -> "Activar".
La clave solo vale para ese ID y esa APK firmada con tu certificado. Los QR/claves antiguos (archivo .yemglic) siguen funcionando.

## Cambio de teléfono / reinstalación
Desinstalar borra la clave del Keystore, por lo que la licencia vieja deja de servir. El teléfono nuevo (o la reinstalación) muestra un ID distinto;
haz `yemg-license revoke --license-id <id>` de la anterior y emite otra con `key` (o `key --force`).
Limitación: la app es offline, así que revocar no apaga un teléfono que aún conserve su clave.

## Qué impide copiar
La licencia contiene la clave pública del teléfono A. En el teléfono B el Keystore tiene otra clave privada: la comparación falla (`WRONG_DEVICE`)
y además la app exige que el Keystore firme un desafío verificable con esa clave. Copiar APK, datos o licencia no copia la clave del Keystore.
`allowBackup=false` y reglas de extracción excluyen los datos de respaldos.
No hay protección absoluta contra root, hooking o APK parcheada.

## Reglas permanentes
- `applicationId` = `com.yemg.lector` (cámbialo ANTES de la primera publicación si quieres otro; luego nunca).
- Mismo JKS siempre. `versionCode` = número de ejecución del workflow (siempre creciente).
- master.key y el JKS jamás en el repo (.gitignore los excluye).

## Verificación pendiente (se ejecuta en CI/Termux, no se ha ejecutado)
`gradle :license-core:test` (8 pruebas de licencias), `assembleRelease`, `scripts/verify-apk.sh`, y las pruebas en dispositivo físico del punto 9.
