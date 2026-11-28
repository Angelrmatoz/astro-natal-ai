# Oracle Cloud · backend

Despliegue del backend y del motor en una instancia AMD64 con Ubuntu.

## Requisitos

- Docker Engine y Compose plugin.
- Nginx y Certbot.
- Puertos TCP 80 y 443 abiertos en la Security List/VCN de Oracle.
- Un dominio que resuelva a la IP pública. Para una prueba temporal se puede usar un dominio comodín de DNS dinámico, pero no debe quedar como dominio definitivo.
- Acceso de lectura a GHCR mediante un PAT con `read:packages` (el paquete es privado).

## Imágenes

El workflow `.github/workflows/publish-images.yml` publica:

```text
ghcr.io/<owner>/astro-natal-ai-backend:latest
ghcr.io/<owner>/astro-natal-ai-engine:latest
```

## Instalación

```bash
sudo apt-get update
sudo apt-get install -y docker.io docker-compose-v2 nginx certbot python3-certbot-nginx
sudo usermod -aG docker ubuntu
```

Cerrar y volver a abrir la sesión SSH después de agregar el grupo `docker`.

## Swap en instancias de 1 GB

El backend JVM y Docker necesitan margen. Sin swap, un `docker compose pull` puede agotar la memoria y dejar el daemon de Docker sin responder.

```bash
sudo fallocate -l 2G /swapfile
sudo chmod 600 /swapfile
sudo mkswap /swapfile
sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
echo 'vm.swappiness=10' | sudo tee /etc/sysctl.d/99-swap.conf
sudo sysctl --system
free -h
```

El workflow de deploy usa `timeout` para el pull, `up --wait --wait-timeout` para los healthchecks y un límite total de 15 minutos.

```bash
mkdir -p /opt/astro-natal-ai
cd /opt/astro-natal-ai
cp .env.example .env
chmod 600 .env
```

Completar `.env` con Supabase y los secretos de producción. No commitear ese archivo.

```bash
docker login ghcr.io -u <usuario>
docker compose pull
docker compose up -d
```

## Nginx y TLS

Reemplazar `__DOMAIN__` en la plantilla. Para el certificado, emitir primero con el bloque HTTP y luego habilitar el bloque TLS, o usar:

```bash
sudo certbot certonly --webroot -w /var/www/certbot -d <dominio>
```

Copiar la configuración a `/etc/nginx/sites-available/astro-natal-ai`, enlazarla en `sites-enabled`, y ejecutar:

```bash
sudo nginx -t
sudo systemctl reload nginx
```

El backend queda escuchando solo en `127.0.0.1:8080`; Nginx publica únicamente `/api/` y `/actuator/health` por HTTPS. La plantilla sobrescribe `X-Forwarded-For` con `$remote_addr`: el backend usa esa cabecera para los límites por IP, así que no debe conservar valores enviados por el cliente.
