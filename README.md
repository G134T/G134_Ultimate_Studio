# G134 Ultimate Studio 

Тот же комбайн: нарезка видео + заливка фоток в альбом VK. Собран так, чтобы открывался в **OpenIDE** (Java + Kotlin из коробки, Python плагином).

## Кто за что отвечает

| Язык | Папка | Задача |
|---|---|---|
| **Kotlin** | `src/main/kotlin` | Морда JavaFX, вкладки, логи, оркестрация |
| **Java** | `src/main/java` | Токены, AES, VK API, rate-limit, OSHI-монитор, мост к Python |
| **Python** | `python/engine/ffmpeg_worker.py` | ffprobe + нарезка кадров через ffmpeg, JSON в stdout |

JVM не пилит видео сама. Kotlin жмёт кнопку → Java поднимает процесс `python -u ffmpeg_worker.py` → воркер орёт прогресс строчками JSON → UI рисует прогресс.

## Что нужно на машине

1. **JDK 17+** (Axiom JDK / Temurin / что OpenIDE подсунет)
2. **Python 3.9+** в PATH (`python` или `python3`)
3. **ffmpeg и ffprobe** в PATH, либо в `./ffmpeg/bin/`
4. OpenIDE: File → Open → эта папка. Gradle подхватится сам.

Запуск из корня проекта:

```bash
./gradlew run
```

Windows:

```bat
gradlew.bat run
```

## Токены VK

1. Скопируй `config/config.ini.example` → `config/config.ini`
2. Либо жми «Добавить» в левой панели и суй `vk1.a....` / ссылку с `access_token=`
3. Приложение само шифрует значения в ini. Не свети сырой токен в скринах.

Нужны права `photos` (+ `offline`, если не хочешь каждый день плясать). Заливка идёт в альбом по ссылке вида `https://vk.com/album-123_456`. Токены крутятся по кругу, если ВК орёт flood (коды 6/9).

## Поток работы

1. Вкладка «Нарезка» → видео → папка → «Начать»
2. Кадры падают как `frame_00000000.jpg`
3. Вкладка «Загрузка» подхватит ту же папку, вставь альбом, жми «Залить»

Логи заливок: `logs/upload_*.txt`
