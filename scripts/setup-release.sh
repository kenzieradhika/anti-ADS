#!/usr/bin/env bash
# Initial setup only. Run on the owner's trusted Linux machine.
set +x
set -euo pipefail
umask 077
export GH_HOST=github.com
repo=kenzieradhika/anti-ADS
for tool in gh keytool openssl base64; do
  command -v "$tool" >/dev/null || { echo "Belum terpasang: $tool"; exit 1; }
done
gh auth status --hostname github.com >/dev/null
admin=$(gh api "repos/$repo" --jq '.permissions.admin')
[[ "$admin" == true ]] || { echo "Gunakan akun admin $repo."; exit 1; }
dir="$HOME/.anti-ads-signing"
names=$(gh api --paginate "repos/$repo/actions/secrets?per_page=100" --jq '.secrets[].name')
releases=$(gh api "repos/$repo/releases" --jq 'length')
if [[ "$releases" != 0 ]]; then
  echo "Rilis sudah ada. Gunakan kunci asli."; exit 1
fi
if [[ ! -d "$dir" ]]; then
  if grep -Eq '^ANDROID_(KEYSTORE_BASE64|KEYSTORE_PASSWORD|KEY_ALIAS|KEY_PASSWORD)$' <<< "$names"; then
    echo "Secret sudah ada. Pulihkan kunci asli dahulu."; exit 1
  fi
  mkdir -m 700 "$dir"
  openssl rand -hex 32 > "$dir/password"
  keytool -genkeypair -alias antiads -keystore "$dir/release.p12" -storetype PKCS12 \
    -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Anti-ADS" \
    -storepass:file "$dir/password" -keypass:file "$dir/password"
fi
cd "$dir"
keytool -list -alias antiads -keystore release.p12 -storepass:file password >/dev/null
echo "Cadangkan $dir secara aman. Jangan unggah folder ini ke repositori."
put() {
  if grep -Fxq "$1" <<< "$names"; then cat >/dev/null; echo "Dipertahankan: $1"
  else gh secret set "$1" --repo "$repo"; fi
}
base64 -w0 release.p12 | put ANDROID_KEYSTORE_BASE64
printf '%s' "$(cat password)" | put ANDROID_KEYSTORE_PASSWORD
printf '%s' antiads | put ANDROID_KEY_ALIAS
printf '%s' "$(cat password)" | put ANDROID_KEY_PASSWORD
gh workflow run android.yml --repo "$repo" --ref main
echo "Periksa https://github.com/$repo/actions lalu https://github.com/$repo/releases"
