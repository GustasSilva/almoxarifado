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

## NF-e

A emissão usa a Focus NFe e fica desligada até preencher `FISCAL_PROVEDOR` no `.env`. Antes, a loja precisa do certificado A1 e do credenciamento na SEFAZ-GO. O certificado vai no painel da Focus, não neste computador.

1. Crie a conta na Focus, cadastre a empresa e envie o certificado.
2. No `.env`, preencha `FISCAL_PROVEDOR=focus`, `FOCUS_AMBIENTE=homologacao` e o `FOCUS_TOKEN` de homologação.
3. Rode `docker compose up -d`, emita notas de teste e mande os XMLs ao contador.
4. Com o aval dele, troque para `FOCUS_AMBIENTE=producao` e o token de produção.

Nota de homologação aparece com o aviso "sem valor fiscal". O sistema consulta a Focus sozinho a cada poucos segundos. O webhook é opcional e só serve com endereço público: URL `/api/fiscal/webhook`, cabeçalho `X-Fiscal-Token` com o valor de `FISCAL_WEBHOOK_TOKEN`.

## Backup

Sai um backup ao subir e depois a cada 24 horas, na `PASTA_BACKUP`. Copie essa pasta para fora do computador (outro disco, pendrive ou nuvem): se o disco morrer, o backup vai junto.

Para voltar a um backup (apaga os dados atuais):

```
sh restaurar.sh backups/almoxarifado-AAAA-MM-DD_HHMM.dump
```
