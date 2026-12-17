# Апдейт-радар (APK через GitHub)

1. Скачай update-radar-apk.zip в Загрузки телефона.
2. Поставь Termux из F-Droid и вставь одну команду:

    pkg install -y unzip git gh && termux-setup-storage && sleep 5 && cd ~ && unzip -oq ~/storage/downloads/update-radar-apk.zip && cd update-radar-apk && bash setup.sh

3. Один раз войди в GitHub: gh покажет код, открой github.com/login/device и введи его (аккаунт Sandale0-art).
4. Скрипт сам создаст репозиторий update-radar, соберёт APK на GitHub, скачает в Загрузки и откроет установщик. Разреши установку из Termux, если Android спросит.

Прямая ссылка на последнюю сборку:
https://github.com/Sandale0-art/update-radar/releases/latest/download/update-radar.apk

Список приложений и игр правится в app/src/main/assets/config.json, потом снова запусти: bash setup.sh
