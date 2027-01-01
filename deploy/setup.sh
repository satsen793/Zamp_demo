#!/usr/bin/env bash
# Installs or updates Invoice Desk on a fresh Ubuntu 24.04 EC2 instance. Safe to run again.
set -euo pipefail
DIR="$HOME/invoice-desk"; OWNER=https://github.com/satsen793

# The build needs more memory than the app. 2 GB of swap covers it on a small instance.
if ! sudo swapon --show | grep -q /swapfile; then
  sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile >/dev/null && sudo swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

if ! command -v docker >/dev/null || ! sudo docker compose version >/dev/null 2>&1; then
  sudo apt-get update -q && sudo apt-get install -y -q docker.io docker-compose-v2 docker-buildx git
  sudo usermod -aG docker "$USER"
fi

mkdir -p "$DIR" && cd "$DIR"
for repo in Zamp_demo Zamp_demo_frontend; do
  if [[ -d $repo ]]; then git -C "$repo" pull --ff-only; else git clone "$OWNER/$repo.git"; fi
done

cd Zamp_demo
if [[ ! -f .env ]]; then
  token=$(curl -sf -m 3 -X PUT http://169.254.169.254/latest/api/token -H 'X-aws-ec2-metadata-token-ttl-seconds: 60' || true)
  ip=$(curl -sf -m 3 -H "X-aws-ec2-metadata-token: $token" http://169.254.169.254/latest/meta-data/public-ipv4 || true)
  cp .env.example .env && chmod 600 .env
  sed -i "s/^DB_PASSWORD=.*/DB_PASSWORD=$(openssl rand -hex 16)/; s/^APP_ACCESS_CODE=.*/APP_ACCESS_CODE=$(openssl rand -hex 4)/" .env
  [[ -n $ip ]] && sed -i "s/^SITE_ADDRESS=.*/SITE_ADDRESS=${ip//./-}.sslip.io/" .env
fi

# One image at a time, so that two builds never compete for memory.
sudo docker compose build backend
sudo docker compose build frontend
sudo docker compose up -d
sudo docker compose ps
echo; grep -E '^(SITE_ADDRESS|APP_ACCESS_CODE)=' .env
echo "To turn on AI reading, set AI_API_KEY in $DIR/Zamp_demo/.env and run: sudo docker compose up -d"
