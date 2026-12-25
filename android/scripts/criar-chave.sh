#!/usr/bin/env bash
# Cria a chave de assinatura estável dos APKs de teste. Uso: MO_KEYSTORE_PASSWORD='…' ./criar-chave.sh PASTA_FORA_DO_REPOSITORIO
set -euo pipefail
umask 077

out="$(cd "$1" && pwd)"
if git -C "$out" rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "Escolha uma pasta fora do repositório." >&2
  exit 1
fi
[ "${#MO_KEYSTORE_PASSWORD}" -ge 12 ] || { echo "Use uma senha com 12 caracteres ou mais." >&2; exit 1; }
[ ! -e "$out/mo.p12" ] || { echo "Já existe uma chave em $out; ela não será substituída." >&2; exit 1; }

# A senha vai pelo ambiente, e não na linha de comando, para não aparecer na lista de processos.
export MO_KEYSTORE_PASSWORD
keytool -genkeypair -keystore "$out/mo.p12" -storetype PKCS12 -alias mo -keyalg RSA -keysize 4096 -validity 10950 \
  -dname "CN=M.O. Intelligence (testes)" -storepass:env MO_KEYSTORE_PASSWORD
base64 -w0 "$out/mo.p12" > "$out/MO_KEYSTORE_BASE64.txt"
echo "Criados em $out: mo.p12 (guarde uma cópia) e MO_KEYSTORE_BASE64.txt (valor do segredo no GitHub)."
