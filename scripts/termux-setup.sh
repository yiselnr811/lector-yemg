#!/data/data/com.termux/files/usr/bin/bash
# Instala lo necesario en Termux: git, GitHub CLI, Java (para la herramienta de licencias) y keytool.
set -e
pkg update -y
pkg install -y git gh openjdk-17 zip unzip
echo "Ahora ejecuta:  gh auth login"
