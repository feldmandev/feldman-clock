#!/usr/bin/env bash
# Publishes the site to https://clock.album.style. Needs CLOUDFLARE_ACCOUNT_ID, CLOUDFLARE_API_KEY and CLOUDFLARE_EMAIL.
set -euo pipefail
cd "$(dirname "$0")"
rm -rf public
mkdir -p public/fonts
cp ../privacy-policy.html public/privacy.html
cp ../fonts/* public/fonts/
cp _redirects public/
"${WRANGLER:-wrangler}" deploy
