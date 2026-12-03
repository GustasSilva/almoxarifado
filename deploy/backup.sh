# Roda dentro do serviço "backup": um backup ao subir e depois a cada 24 horas.
set -u

while true; do
  arquivo="/backups/almoxarifado-$(date +%Y-%m-%d_%H%M).dump"
  if pg_dump --format=custom --file="$arquivo.tmp"; then
    mv "$arquivo.tmp" "$arquivo"
    echo "backup ok: $arquivo"
  else
    rm -f "$arquivo.tmp"
    echo "BACKUP FALHOU em $(date)" >&2
  fi
  find /backups -name 'almoxarifado-*.dump' -mtime +"$BACKUP_DIAS" -delete
  sleep 86400
done
