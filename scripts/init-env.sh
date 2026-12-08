#!/usr/bin/env bash
set -euo pipefail

environment=${1:-}
if [[ "$environment" != dev && "$environment" != prod ]]; then
    echo "Uso: bash scripts/init-env.sh dev|prod" >&2
    exit 1
fi

cd "$(dirname "${BASH_SOURCE[0]}")/.."
command -v openssl >/dev/null
umask 077
env_file=".env.$environment"
if [[ ! -e "$env_file" ]]; then
    password=$(openssl rand -hex 32)
    sed "s/^DB_PASSWORD=$/DB_PASSWORD=$password/" "$env_file.example" > "$env_file"
    echo "Criado $env_file com senha aleatória."
else
    echo "$env_file já existe; preservado."
fi

if [[ "$environment" == prod ]]; then
    secrets_dir=.secrets/prod
    mkdir -p "$secrets_dir"
    chmod 700 .secrets "$secrets_dir"
    if [[ ! -e "$secrets_dir/private.pem" && ! -e "$secrets_dir/public.pem" ]]; then
        openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:3072 \
            -out "$secrets_dir/private.pem" 2>/dev/null
        openssl pkey -in "$secrets_dir/private.pem" -pubout -out "$secrets_dir/public.pem"
        # Compose mounts local secrets as files; the container's non-root user
        # must read them. The parent directory is accessible only by the owner.
        chmod 644 "$secrets_dir/private.pem" "$secrets_dir/public.pem"
        echo "Par RSA criado em $secrets_dir; mantenha um backup seguro."
    elif [[ ! -s "$secrets_dir/private.pem" || ! -s "$secrets_dir/public.pem" ]]; then
        echo "Par RSA incompleto. Restaure as chaves antes de iniciar a produção." >&2
        exit 1
    else
        echo "Chaves RSA existentes preservadas."
    fi
    echo "Edite PUBLIC_DOMAIN no $env_file antes do deploy."
fi
