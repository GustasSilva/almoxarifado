# Instalação local

Banco, API, tela e backup diário, tudo no Docker.

## Primeira vez

1. Instale o Docker Desktop e deixe ligado "Start Docker Desktop when you sign in".
2. Nesta pasta, copie `.env.example` para `.env` e preencha.
3. Rode `docker compose up -d --build`.
4. Abra http://localhost:3000 e entre com o `ADMIN_EMAIL` e a `ADMIN_SENHA`.

O sistema volta sozinho quando o computador liga.

## Atualizar

```
git pull
docker compose up -d --build
```

## Backup

Sai um backup ao subir e depois a cada 24 horas, na `PASTA_BACKUP`. Copie essa pasta para fora do computador (outro disco, pendrive ou nuvem): se o disco morrer, o backup vai junto.

Para voltar a um backup (apaga os dados atuais):

```
sh restaurar.sh backups/almoxarifado-AAAA-MM-DD_HHMM.dump
```
