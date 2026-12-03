# Volta o banco para um backup. APAGA os dados atuais.
# Uso, nesta pasta: sh restaurar.sh backups/almoxarifado-AAAA-MM-DD_HHMM.dump
set -eu
cd "$(dirname "$0")"

arquivo="${1:-}"
if [ ! -f "$arquivo" ]; then
  echo "Informe o arquivo de backup. Ex.: sh restaurar.sh backups/almoxarifado-2027-02-01_0800.dump"
  exit 1
fi

printf 'Isso apaga os dados atuais e volta para %s.\nDigite RESTAURAR para continuar: ' "$arquivo"
read -r resposta
[ "$resposta" = "RESTAURAR" ] || { echo "Cancelado."; exit 1; }

docker compose stop api backup
docker compose exec -T db dropdb -U almoxarifado --if-exists almoxarifado
docker compose exec -T db createdb -U almoxarifado almoxarifado
docker compose exec -T db pg_restore -U almoxarifado -d almoxarifado --no-owner < "$arquivo"
docker compose start api backup
echo "Restaurado."
