# CleanTube

Минималистичный Android-клиент для YouTube без рекламы и Shorts, построенный на Jetpack Compose, Media3 (ExoPlayer) и движке [MediaServiceCore](https://github.com/yuliskov/MediaServiceCore).

## Возможности
- **Без рекламы и без Shorts** — только видео, подписки, поиск и история.
- **3 темы оформления**:
  - **Кремовая бумага** (по умолчанию)
  - **Светлая** (в стиле YouTube Light)
  - **Тёмная** (в стиле YouTube Dark)
- **Безопасный вход по TV-коду** (`youtube.com/activate`) — без MicroG и сторонних сервисов.
- **Фоновое воспроизведение** и **картинка в картинке (PiP)** (Android 10+).
- **SponsorBlock** — автоматический пропуск рекламных интеграций (включается/выключается в настройках).
- **Удобный плеер**: выбор качества (до 4K/1080p/720p/Audio-Only), скорости, таймер сна, свайп вниз для сворачивания в мини-плеер, двойной тап ±10с.

## Установка (для пользователей)
1. Скачайте `app-release.apk` со страницы **Releases** этого репозитория.
2. Установите APK на Android-устройство (Android 8.0+ / API 26+).

## Сборка из исходников
Требования: **JDK 17**, **Android SDK (API 35)**.

```bash
git clone --recursive https://github.com/robocatjj/CleanTube.git
cd CleanTube
```

Сборка debug-версии:
```bash
./gradlew :app:assembleDebug
```

Сборка подписанной release-версии:
1. Скопируйте `keystore.properties.example` в `keystore.properties` и укажите путь к вашему `.jks` ключу и пароли (или передайте переменные окружения `CLEANTUBE_STORE_FILE`, `CLEANTUBE_STORE_PASSWORD`, `CLEANTUBE_KEY_ALIAS`, `CLEANTUBE_KEY_PASSWORD`).
2. Запустите:
```bash
./gradlew :app:assembleRelease
```

## Благодарности и лицензия
- Использует [yuliskov/MediaServiceCore](https://github.com/yuliskov/MediaServiceCore) и [yuliskov/SharedModules](https://github.com/yuliskov/SharedModules) (GPL-3.0).
