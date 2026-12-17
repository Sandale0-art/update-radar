#!/data/data/com.termux/files/usr/bin/bash
set -e
USER_GH="Sandale0-art"
REPO="$USER_GH/update-radar"
OUT="$HOME/storage/downloads"
cd "$(dirname "$0")"

echo "==> Вход в GitHub (один раз)"
if ! gh auth status >/dev/null 2>&1; then
  gh auth login --hostname github.com --git-protocol https --web --scopes repo,workflow
fi
gh auth setup-git

echo "==> Загружаю проект в $REPO"
[ -d .git ] || git init -q -b main
git config user.name >/dev/null 2>&1 || git config user.name "$USER_GH"
git config user.email >/dev/null 2>&1 || git config user.email "$USER_GH@users.noreply.github.com"
git add -A
git commit -qm "update radar" 2>/dev/null || true
if gh repo view "$REPO" >/dev/null 2>&1; then
  git remote get-url origin >/dev/null 2>&1 || git remote add origin "https://github.com/$REPO.git"
  git push -q -u origin main --force
else
  gh repo create "$REPO" --public --source=. --remote=origin --push
fi

echo "==> Запускаю сборку APK на GitHub"
for i in 1 2 3 4 5 6 7 8 9 10; do
  gh workflow run build.yml -R "$REPO" --ref main 2>/dev/null && break
  sleep 5
done
sleep 8
RUN=$(gh run list -R "$REPO" --workflow build.yml -L 1 --json databaseId -q '.[0].databaseId')
echo "==> Сборка идёт (3-6 минут), жду..."
gh run watch "$RUN" -R "$REPO" --exit-status

echo "==> Скачиваю APK в Загрузки"
mkdir -p "$OUT"
for i in 1 2 3 4 5 6; do
  gh release download -R "$REPO" --pattern 'update-radar.apk' --dir "$OUT" --clobber && break
  echo "Сеть подвела, повтор $i..."; sleep 4
done
echo "Готово: $OUT/update-radar.apk"
termux-open "$OUT/update-radar.apk" || true
