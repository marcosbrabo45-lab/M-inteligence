#!/usr/bin/env bash
# Instala o APK final em um emulador e mede abertura, RAM e estabilidade.
# Resultados de emulador não comprovam compatibilidade com aparelhos reais.
set -euo pipefail

apk="$1"
out="$2"
pkg="com.mocriative.intelligence.dev"
activity="$pkg/com.mocriative.intelligence.ui.MainActivity"
mkdir -p "$out"

say() { echo "$*" | tee -a "$out/resumo.txt"; }

adb uninstall "$pkg" >/dev/null 2>&1 || true
adb install "$apk"
api="$(adb shell getprop ro.build.version.sdk | tr -d '\r')"
say "Emulador API $api • RAM $(adb shell cat /proc/meminfo | awk '/MemTotal/ {printf "%d MB", $2/1024}')"

worst=0
for _ in 1 2 3 4 5 6 7 8 9 10; do
  adb shell am force-stop "$pkg"
  sleep 1
  ms="$(adb shell am start -W -n "$activity" | tr -d '\r' | awk '/TotalTime/ {print $2}')"
  [ -n "$ms" ] || { say "FALHA: o aplicativo não abriu"; exit 1; }
  (( ms > worst )) && worst=$ms
done
say "Abertura a frio (pior de 10): $worst ms"

# Toca no elemento cujo atributo de texto contém o trecho indicado (aspas delimitam o texto inteiro), localizado pela árvore de acessibilidade.
tap() {
  adb shell uiautomator dump /data/local/tmp/tela.xml >/dev/null
  local point
  point="$(adb shell cat /data/local/tmp/tela.xml | tr '>' '\n' | grep -F "$1" | head -1 |
    sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' |
    awk 'NF == 4 {print int(($1 + $3) / 2), int(($2 + $4) / 2)}')"
  [ -n "$point" ] || { say "FALHA: elemento não encontrado na tela: $1"; exit 1; }
  # shellcheck disable=SC2086 # São duas coordenadas separadas.
  adb shell input tap $point
  sleep 2
}
photo() {
  adb exec-out screencap -p > "$out/api$api-$1.png"
}

# O emulador do Android 15 cai (falha gráfica "ColorBuffer") nas trocas seguidas de perfil, sem falha do aplicativo.
# Nele, a troca de perfil é verificada só pelos testes de interface.
if [ "$api" = 35 ]; then
  say "Percurso externo pelas telas: não executado nesta versão do emulador"
else
  for profile in Lite Performance; do
    tap 'text="Sistema"'
    tap "text=\"$profile: "
    photo "$profile-sistema"
    tap 'text="Central"'
    photo "$profile-central"
    tap 'text="Módulos"'
    photo "$profile-modulos"
    tap 'text="Conversa"'
    tap 'text="Ajuda"'
    photo "$profile-conversa"
  done
  say "Telas percorridas nos dois perfis"
fi

adb logcat -c
# Semente fixa: a mesma sequência de 1.000 eventos em toda execução.
if ! adb shell monkey -p "$pkg" --pct-syskeys 0 --throttle 20 -s 5 1000 > "$out/monkey.txt" 2>&1; then
  tail -30 "$out/monkey.txt"
  say "FALHA: 1.000 eventos aleatórios"
  exit 1
fi
if grep -qE "CRASH|NOT RESPONDING" "$out/monkey.txt"; then
  tail -30 "$out/monkey.txt"
  say "FALHA: o aplicativo falhou nos eventos aleatórios"
  exit 1
fi
say "1.000 eventos aleatórios: sem falhas"

adb shell am start -W -n "$activity" >/dev/null
sleep 3
adb shell dumpsys meminfo "$pkg" | tr -d '\r' > "$out/meminfo.txt"
# "TOTAL PSS:" existe nas versões novas; "TOTAL:" nas antigas.
pss="$(awk '/TOTAL PSS:/ {print $3; exit} /^ *TOTAL:/ {print $2; exit}' "$out/meminfo.txt")"
[ -n "$pss" ] || { say "FALHA: RAM não medida"; exit 1; }
say "RAM após uso (PSS total): $(( pss / 1024 )) MB"

(( worst < 5000 )) || { say "FALHA: abertura acima de 5 s"; exit 1; }
(( pss < 90 * 1024 )) || { say "FALHA: RAM acima de 90 MB"; exit 1; }
say "Metas atendidas no emulador"
