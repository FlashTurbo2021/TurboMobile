# Порт Vaporworks 2.1.33 на Minecraft 26.3

Дата: 4 ноября 2026. Обе версии поддерживаются отдельно.

## База и сборки

Единственный эталон поведения и внешнего вида — актуальная клиентская версия 2.1.33 из `src/client12111`, а не ранняя 2.0 из `src/clientOnly`. Исходная метаинформация указывает MIT; лицензии сторонних компонентов сохранены, исходники GPL DOOM по-прежнему включены в отдельный runtime-sources.zip. Публикация не выполнялась.

- 1.21.11: исходный `build.gradle`, `src/client12111`, `src/client12111Test`, Java 21, Fabric API 0.141.6+1.21.11.
- 26.3: `build.26.3.gradle`, `src/client263`, `src/client263Test`, Java 25, Fabric API 0.165.0+26.3.
- Fabric Loader 0.19.5; Loom 1.17.21; Gradle 9.6.1 / JDK 25.
- Команды: `gradle build` и `gradle -PminecraftTarget=26.3 build`.
- `-PvoicechatJar=/path/to/voicechat.jar` задаёт compile-only зависимость Simple Voice Chat. Для dev-запуска с ней: `-PwithVoicechat`.

## Матрица адаптации

| Область | Решение |
|---|---|
| Каталог, имена, дым, relay, MAX, звонки, игры, музыка, сохранения | Скопирована актуальная реализация; адаптированы обращения к API Minecraft |
| Телефон, ноутбуки, планшеты, браузер и DOOM | Сохранены приложения, размеры, координаты и графика; интерфейс переведён на GuiGraphicsExtractor |
| Клавиатура и захват мыши | GLFW заменён на SDL; сохранён протокол виртуальных клавиш для браузера, игр и экранной клавиатуры |
| Модели, позы, руки, кальян, бумбокс | Адаптированы render state, сигнатуры и mixin-хуки |
| Постэффекты | Сохранены расчёты и параметры; адаптированы RenderPearl GPU types, GameRenderer hook и обязательные location-декларации входов/выходов семи GLSL-шейдеров |
| Текстуры, модели, интерфейс, шрифты, звуки | В обоих JAR по 1950 assets: 1943 побайтово совпадают, в семи шейдерах изменены только объявления для компилятора 26.3; расчёты совпадают |
| Сборка | Две независимые цели и выходные папки; для 26.3 отключён remapping |

## Проверки

- 1.21.11: `build` успешно; 50 159 проверок каталога/relay, 696 проверок игр/лаунчера, карточные правила и 500 партий ботов.
- 26.3: `build` успешно с теми же проверками.
- Реальный клиент 26.3 / OpenGL, отдельный vanilla 26.3 сервер на loopback: сценарий телефона прошёл. Проверены открытие и разблокировка, магазин приложений, семь мини-игр, косынка, дурак с ботами, сохранение темы и PIN, MAX с настоящим подписанным HTTP relay, кадры Chromium и DOOM, галерея, WAV/перемотка, удалённая анимация и дым. Результат: `port-26.3/phone-verification.txt`.
- Общий сценарий прошёл: 681 комбинация моделей и контекстов GUI/первого/третьего лица, наковальня, дым, кальян/шланг, MAX HTTP, переподключение, удержание/отмена снюса, реальный шейдер в трёх видах камеры и окончание эффекта через 30 секунд. Результат: `port-26.3/general-verification.txt`.
- Побайтовое сравнение assets: `port-26.3/assets-audit.json`.

## Ограничения доказательств

Побайтовое совпадение ресурсов не доказывает полное совпадение изображения при всех настройках движка. Проверки сторонних сборок Sodium, VulkanMod, CreateBB, Fox Mobile и двухстороннего голосового звонка не заменяются запуском vanilla-клиента. Их отдельные сценарии пока не выполнены. Полный ручной проход пользователем не проводился.

## Следующее действие

Завершить общий сценарий и сценарий ноутбука, обновить результаты ниже; пересобрать окончательный JAR 26.3.

## Ultimate DOOM — 4 ноября 2026

По запросу пользователя обе цели теперь обязательно включают `/home/flash/DOOM.WAD` (путь переопределяется `-PpersonalDoomWad=...`). Freedoom WAD исключён из сборки и извлечения; запасной запуск Freedoom удалён. Встроенный Ultimate DOOM обновляет локальный `vaporworks/doom/DOOM.WAD` при запуске.

Выполнены `JAVA_HOME=/usr/lib/jvm/java-25-openjdk gradle --offline -PminecraftTarget=26.3 build` и аналогичный `gradle --offline build` для 1.21.11: обе сборки успешны. В обоих итоговых JAR проверены точное побайтовое совпадение `doom/DOOM.WAD` с исходным файлом и отсутствие Freedoom WAD. В исходном IWAD проверено наличие всех 36 карт E1M1–E4M9; SHA-256: `6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`. Новая проверка запуска игры после этой правки не выполнялась.

## MAX 2.1.34 — 4 ноября 2026

В обеих целях MAX вызывает через подписанный relay и группу Simple Voice Chat независимо от готовности установленного Fox/Legacy. Прямые контакты `svc:` сохраняют внешний движок; его зависшее ожидание ограничено 30 секундами, выход абонента сбрасывает вызов. Ответ relay сразу обновляет уже открытый телефон, включая самый первый ответ; глобальный клиентский tick также обновляет открытый список каждые 500 мс.

При выборе фото через скрепку MAX в просмотре появляется «Отправить фото». Изображение уменьшается до PNG не более 48 КБ и передаётся частями через существующий подписанный текстовый транспорт. Получатель проверяет SHA-256 и собирает полное фото; неполные/повреждённые части скрываются. Обновление требуется обоим клиентам. Размер/детализация фото уменьшаются; очереди отправки не переживают закрытие игры. Сервер Minecraft и развернутый relay менять не требуется.

Обе production-сборки 2.1.34 успешны. Автоматические проверки: 50 162 проверки каталога/relay, включая реальный HTTP Ed25519 обмен фото с проверкой доступа; 696 проверок игр/лаунчера, карточные правила и 500 партий ботов. Отдельно проверены границы фото, перестановка и дублирование частей, неполные части, разделение отправителей, контрольная сумма и сохранение кэша.

На двух реальных клиентах 1.21.11 с установленным Simple Voice Call проверены первая загрузка онлайна без переоткрытия, входящий вызов при закрытом телефоне, создание рингтона, принятие, одинаковый UUID настоящей SVC-группы, отбой, отклонение и офлайн после выхода. Проверен скриншот экрана принятия. Физический звук/качество микрофона не проверялись: тест использует null audio driver. Проверки Fox Mobile и сторонних сборок Sodium/Vulkan в этом обновлении не проводились.

26.3: итоговый двухклиентский сценарий также прошёл: первая живая загрузка контактов, рингтон при закрытом телефоне, принятие в одну SVC-группу, отбой, отклонение и офлайн после выхода. Дополнительно пройдена отправка фото реальной кнопкой GUI через HTTP relay и открытие его на втором клиенте; скриншот полученного фото просмотрен. Предварительные прогоны стенда не прошли из-за whitelist, заблокированного телефона в тесте и загрузочного DeathScreen; окончательный сценарий учитывает эти условия. Результаты и журналы: `verification-2.1.34/`. GUI-передача фото между двумя клиентами 1.21.11 отдельно не запускалась; общий транспорт проверен её HTTP-тестами.

Установлены 2.1.34 в Vulkan и Vulkan2 (1.21.11), vapetest (26.3). Старые JAR перенесены в `vaporworks-backups/<дата-время>` соответствующей сборки; конфигурация и ключи аккаунтов сохранены. SHA-256 установленных JAR проверен относительно сборочных артефактов.

## Шланг кальяна 2.1.35 — 4 ноября 2026

Обе цели используют одинаковую кривую шланга. Провисание ограничено поверхностями collision shape блоков: гибкая часть оставляет зазор 0.055 блока для толщины трубки, при этом крепление кальяна и положение руки сохранены. Геометрия и поверхность снимаются на стадии extraction; render submission использует готовый неизменяемый список точек. Модели, текстуры, подключения и радиус 6 блоков не изменены. Это ограничение провисания по высоте, а не полноценная симуляция обхода стен.

Обе production-сборки успешны: `gradle --offline build` и `gradle --offline -PminecraftTarget=26.3 build` на Java 25. Выполнены проверки зазора, креплений, плавности на ровной земле, приподнятой поверхности и свободного провисания; также прошли существующие 50 162 проверки каталога/relay, 696 проверок игр и 500 партий карточных ботов.

Реальный клиент 26.3 на отдельном vanilla-сервере прошёл общий сценарий (наковальня, дым, подключение шланга, отрисовка кальяна, ограничение дистанции, MAX HTTP, переподключение и снюс). Снимки шланга просмотрены, но не показывают целиком нижнюю часть изгиба; визуальное отсутствие пересечения со всеми видами поверхности этим сценарием не доказано. Новый игровой прогон 1.21.11 и проверки Sodium/Vulkan не выполнялись. Журналы: `verification-2.1.35/`.

2.1.35 установлена в Vulkan, Vulkan2 (1.21.11) и vapetest (26.3) с резервными копиями старых JAR и проверкой SHA-256; конфиги и ключи не менялись.

## Каталог наковальни 2.1.36 — 4 ноября 2026

По запросу пользователя прежняя кнопка перебора заменена сеткой превью справа от наковальни: поиск по русскому/английскому имени и ID, страницы, выделение выбранной модели, подсказки ванильного предмета и имени, сворачивание панели. Нажатие ячейки выбирает модель и подставляет имя при подходящем предмете в левом слоте. Сохранены вкус, ваттность и отдельная кнопка применения после их настройки. Каталог берёт только зарегистрированные в моде пресеты, включая встроенные ноутбуки/планшеты; ресурс-паки не сканируются. Компоненты настоящих предметов и серверная механика наковальни не изменены. Обе цели используют одинаковый интерфейс, отличаются только API отрисовки превью.

Обе сборки прошли существующие проверки каталога/relay, игр и карточных правил. Первоначальный параллельный запуск Gradle дал сбой общей компиляции карточного теста; отдельный повторный build 1.21.11 успешен.

26.3: реальный клиент на отдельном vanilla-сервере прошёл общий сценарий, дополненный проверками превью сетки, следующей/предыдущей страницы, сворачивания/раскрытия, поиска с клавиатуры и переименования нажатием ячейки с получением результата от сервера. Снимки каталога и поиска просмотрены; после этого длинные подписи ограничены шириной панели с полным текстом в tooltip и пересобран итоговый JAR.

1.21.11: окончательный реальный игровой прогон также успешен, включая те же проверки каталога и серверного результата; снимок сетки просмотрен. Первый прогон остановился на ошибке remapping обращения тестового класса к унаследованному полю custom-widget; в тесте использован явный тип AbstractWidget, повторный полный прогон прошёл. Общие сценарии обеих целей также проверили дым, кальян, переподключение, MAX HTTP и косметический снюс. Новые прогоны с Sodium/Vulkan или сторонними ресурс-паками не выполнялись.

Итоговые JAR 2.1.36 установлены в Vulkan, Vulkan2 (1.21.11) и vapetest (26.3); старые версии сохранены в vaporworks-backups, SHA-256 копий проверены, ключи и конфиги сохранены. Журналы и просмотренные снимки: `verification-2.1.36/`.

## Привязка каталога к наковальне 2.1.37 — 4 ноября 2026

В обеих целях панель использует фактические leftPos/topPos/imageWidth контейнера вместо центра окна. При изменении позиции наковальни после init (например, при переключении RP Renames) весь каталог, включая скрытые элементы, перемещается на ту же дельту каждый containerTick. Убрано ограничение X, которое возвращало панель поверх наковальни у правого края окна. При слишком узком окне часть панели может выходить за экран; переработка компактного режима в это исправление не входит.

Последовательные production build 1.21.11 и 26.3 успешны, включая существующие автоматические проверки. Новый игровой прогон и проверка с установленным RP Renames не выполнялись. Версия 2.1.37 установлена в Vulkan, Vulkan2 и vapetest; предыдущие JAR сохранены, SHA-256 копий проверен.

## Встроенный Broken Bad и никотиновая ломка 2.1.38 — 4 ноября 2026

В обе цели перенесён весь существующий клиентский Broken Bad 4.1.0-client.7 из create-broken-bad/port12111: 12 пресетов, 67 исходных ресурсов без изменения байтов, бонги, пузырьки, локальные анимации/дым, три вида зависимости и опьянения, ломка, набор восстановления и сохранения createbb-client. Это не промышленный NeoForge/Create аддон: серверные производства, рецепты и экономика не входят. Отдельный createbb объявлен несовместимым, чтобы исключить двойные mixin; установщик сохраняет его JAR в резервной копии.

Завершённые обычные затяжки Vaporworks (включая подключённую кальянную трубку) добавляют 4 единицы никотиновой зависимости, полное использование снюса — 8. Порог 20, задержка ломки 2400 тиков; после 3600 тиков зависимость уменьшается на 2 каждые 200 тиков. Самокрутка сохраняет травяной эффект. Сила Broken Bed доступна в настройках без внешнего мода; 0% отключает изображение, не сбрасывая состояние. Нет серверных эффектов, урона и расхода предметов. Подробнее: BROKEN_BAD_RU.md.

На 26.3 игровой прогон выявил ранее не проверенный несовместимый #moj_import globals.glsl в шести существующих createbb-шейдерах. В этой цели время передано через Intensity.y из того же игрового времени / 24000; формулы и интенсивность Intensity.x сохранены. Повторный прогон успешен. Первый запуск 1.21.11 не подключился из-за оставленного тестового сервера 26.3 на том же порту; после остановки сервера выполнен успешный полный повторный прогон.

Реальные production-клиенты 1.21.11 и 26.3 подключались к отдельным vanilla-серверам соответствующих версий без createbb JAR. Проверены 12 моделей в 3 контекстах (36 на цель), шесть реальных post-pass Broken Bad и отдельное никотиновое состояние, запуск затяжки бонга огнивом, травяная зависимость, неизменность бутылочки и огнива, сброс всех зависимостей набором восстановления. Общий сценарий также проверил наковальню, дым, кальянную трубку, MAX HTTP, переподключение, снюс, обе F5-камеры и истечение эффекта. Снимки никотинового шейдера и бонга просмотрены для обеих целей; журналы и все 7 снимков шейдеров сохранены в verification-2.1.38. Чистые тесты VisualState проверили три прежних состояния, новый порог, задержку, повторное использование, предел 100 и угасание никотиновой зависимости.

Новый прогон Sodium/Vulkan, совместимость с внешними шейдер-паками и передача дыма бонга между двумя реальными игроками в этот раз не проверялись. Звук в игровом тесте использовал null-драйвер.

Окончательные последовательные offline build/check обеих целей успешны (1.21.11: 18 задач; 26.3: 16). JAR 2.1.38 установлены в Vulkan, Vulkan2 и vapetest; прежние Vaporworks/createbb JAR перенесены в vaporworks-backups, SHA-256 каждой установленной копии проверен. Конфиги и ключи не изменялись.

## Прогрессирование ломки 2.1.39 — 4 ноября 2026

Длительность завершённой затяжки теперь влияет на зависимость: никотиновая 4..16 за 12..80 тиков; для самокрутки и бонгов минимальная прежняя доза до удвоенной при полном удержании. Отмена остаётся без дозы. При большей зависимости задержка ломки уменьшается вплоть до четверти исходной; её изображение плавно нарастает по smoothstep за 2400..600 тиков, пик зависит от текущей зависимости, хвост ослабляется перед порогом окончания. Сохранённые поля совместимы с 2.1.38. Опьянение и длительность его таймеров сохранены. Общий пользовательский ползунок умножает вычисленную силу; обе цели передают её через прежний Intensity.x, формулы шейдеров и интерфейс не изменены.

Расширенные чистые тесты проверяют отменённую, короткую и полную затяжки, удвоение дозы бонга без продления опьянения, более раннее начало и больший пик при сильной зависимости, гладкое нарастание, ограничение силы и угасание. Обе последовательные production build/check успешны. Сначала исправлена ошибка компиляции из-за совпадения имени параметра с локальной переменной; окончательные сборки прошли.

Реальные production-прогоны обеих целей на отдельных vanilla-серверах успешны: три заданных состояния прогрессии дали силу 0.0032592597, 0.5, 1.0 и выполняли реальные post-pass; пройдены прежние проверки моделей, наковальни, дыма, кальянной трубки, MAX HTTP, снюса/F5, бонга и восстановления. Просмотрены изображения средней стадии обеих целей; снимки асинхронные и могут включать соседнее состояние, поэтому численные стадии подтверждаются журналом и чистыми тестами. Новый игровой прогон с Sodium/Vulkan/внешними шейдер-паками не выполнялся. Журналы и снимки: verification-2.1.39/. Версия 2.1.39 установлена в Vulkan, Vulkan2 и vapetest, прежние JAR сохранены, SHA-256 копий проверен.

## Облачные NBT восстановления 2.1.40 — 4 ноября 2026

Обе цели получают правила восстановления из подписанного sync внешнего relay,
по нормализованному адресу Minecraft-сервера. В JAR нет разрешённых шаблонов;
правила не сохраняются на диск клиента, только в памяти до 10 секунд после ответа.
Ошибка связи, смена мира/сервиса и пустой список запрещают восстановление.
Набор теперь бутылочка воды без эффектов; требуется непустой совпавший шаблон
minecraft:custom_data (типизированное сравнение подмножества NBT). Переименование
без разрешения показывает сообщение о необходимости обратиться к докторам.
Реальные компоненты и количество предмета не меняются. Список на хосте:
/var/lib/vaporworks-relay/recovery-rules.json, изначально play.neft.games: [].
Оператор меняет файл без пересборки и перезапуска; API записи правил нет.

Обе последовательные offline build/check успешны. Новые проверки прошли для
типов NBT, вложенных полей, альтернатив, пустых/повреждённых шаблонов и подделок;
реальные HTTP-тесты — для перечитывания файла, изоляции комнат и запрета при
пустом/повреждённом файле. Production relay обновлён с резервной копией скрипта;
служба active, настоящий подписанный HTTPS sync подтвердил пустой recoveryRules.
JAR установлены в Vulkan, Vulkan2 и vapetest, предыдущие сохранены, SHA-256 проверены.
Игровой прогон, Sodium/Vulkan и визуальная проверка в этом изменении не запускались.
Игровой сценарий адаптирован к запрету восстановления без облачного разрешения,
но новый сценарий ещё не запускался. Исправление коллизий шланга остаётся отдельной
незавершённой работой; в 2.1.40 его геометрия не менялась.

## Веб-панель и формы дыма 2.1.41 — 4 ноября 2026

Развёрнута HTTPS-панель /admin/ с отдельным scrypt-логином, часовыми сеансами,
защищённой cookie, проверкой Origin/CSRF, лимитом попыток входа и аудитом.
Игроки, чтение MAX/групп, редактирование облачных правил восстановления и команды
цветного дыма доступны только после входа. Обе цели получили обработку ограниченных
админских событий дыма и пресеты кольца/сердца/спирали через вкусы. В MAX добавлено
уведомление о хранении сообщений и доступе администратора. Остальные правила и
общие модели сохранены.

Обе offline build/check успешны, включают проверки геометрии форм и кодека имён.
Шесть HTTP-тестов admin прошли: закрытый доступ, Origin/CSRF/logout, правила и
изоляция комнат, сообщения/дым, лимит входа, запрет подделки админского события
подписанным игровым клиентом. JavaScript syntax check успешен. nginx -t успешен,
nginx и relay active. Реальный HTTPS-вход и переход в студию проверены в браузере;
предпросмотр сердца сохранён verification-2.1.41/admin-panel.png.
Нового игрового/визуального прогона, проверки Sodium/Vulkan и фактического дыма
между двумя игроками в этом обновлении не было. Установлено в Vulkan, Vulkan2
(1.21.11) и vapetest (26.3), старые JAR сохранены, SHA-256 копий совпал.

## Шланг и студия дыма 2.1.42 — 4 ноября 2026

Обе цели: плотная кривая шланга с учётом ширины трубки, полублоков и краёв
коллизии; начальная точка учитывает смещение модели в рамке. Геометрические тесты
проверяют узкую ступеньку и плиту. Это обход поверхностей по высоте, а не полная
физическая симуляция верёвки с обходом стен сбоку.

В HTTPS-панели добавлено свободное рисование мышью/касанием, отмена линии и
очистка. До 128 нормализованных точек передаются через защищённое admin API;
клиент и сервер проверяют размеры и конечность координат. Предпросмотр, отмена и
повторное рисование проверены в браузере (drawing-panel.png). Семь HTTP-тестов
admin и node --check прошли. Сервер панели обновлён.

Фигуры дыма используют фиксированные мировые оси вместо направления взгляда
игрока. Для различимости витков уменьшены частицы фигур и убрана их турбулентность;
обычная затяжка остаётся прежней. Предпросмотр спирали согласован с её 3D-геометрией.
Из разных точек наблюдения объёмная фигура имеет естественную перспективу.

Обе offline build/check успешны. Реальный production-клиент 1.21.11 прошёл прогон
на отдельном vanilla-сервере: модели, наковальня, трубка/радиус/затяжка, MAX HTTP,
перезаход, снюс в трёх камерах, встроенные шейдеры Broken Bad и восстановление без
авторизации. Исправлена устаревшая тестовая заготовка recovery_kit: водная potion
вместо paper. Снимки шланга сохранены; они не доказывают отсутствие пересечения
во всех конфигурациях блоков. Проверка дыма двумя реальными игроками и новый
прогон Sodium/Vulkan не выполнялись. Спираль после изменения ещё не оценивалась
визуально в игре.

Production-прогон 26.3 на отдельном vanilla-сервере также завершился PASS.
Логи и результаты обоих прогонов находятся в verification-2.1.42/. Установлено
в Vulkan, Vulkan2 и vapetest, предыдущие JAR сохранены в vaporworks-backups,
SHA-256 установленных копий совпал с артефактами сборки.

## Именной набор 2.1.43 — 4 ноября 2026

Облачные SNBT-шаблоны поддерживают {player} внутри строк, включая текст lore и
вложенные extra. Подстановка допускает только Minecraft-ник из букв, цифр и
подчёркивания длиной до 16. Правила с components/id проверяются по сериализованному
ItemStack, прежние правила — по custom_data. Обязательны вода без эффектов и
непустое облачное правило; локального списка разрешений не добавлено. Панель
получила пояснение, существующий облачный список не изменён.

Обе offline build/check прошли, включая совпадение своего ника, отказ чужому,
некорректному/пустому нику, вложенный текст, components/lore и отказ при другом
цвете. Новый игровой прогон не выполнялся. Версия установлена в Vulkan, Vulkan2
и vapetest с резервными копиями и проверкой SHA-256. Логи: verification-2.1.43/.

В облачной политике play.neft.games разрешена подпись выдающего
«© FlashTurbo2021» с цветом #FF5733 и остальным оформлением из пользовательского
NBT. Без {player}: получатель набора может иметь другой ник. Существующие правила
сохранены, сделана серверная резервная копия; чтение правила relay проверено.
Оба checkClientOnly прошли с дополнительными сценариями вложенного extra,
чужого выдающего, другого цвета и нескольких разрешённых выдающих.
Изменение политики не требует нового JAR; действует в 2.1.43 после облачного sync.

## Перетаскивание окна 2.1.44 — 4 ноября 2026

Исправлен переход к координатам рабочего стола: desktopBounds теперь использует
неподвижные desktopLeft/desktopTop, исключающие windowX/windowY. Фон, рамка экрана,
панель задач и их области клика больше не наследуют смещение окна приложения.
Изменение одинаково в обеих целях, размеры и анимация крышки сохранены.

Проверка: оба offline build прошли (включая checkClientOnly). Первая проверка
1.21.11 остановилась из-за отсутствующего HoseCurveTest в скомпилированных тестах;
после принудительной перекомпиляции тестов повторный build прошёл. Логи сохранены
в verification-2.1.44. JAR установлен в Vulkan, Vulkan2 и vapetest; SHA-256 копий
сверен с артефактами сборки, предыдущие JAR сохранены в vaporworks-backups.
Новый визуальный прогон перетаскивания в игре не выполнялся.

## Public-content candidate 2.2.0 — 5 ноября 2026

Обе цели сохранены. Каталог получил стабильные нейтральные ID/названия, дополнительные
алиасы из ресурс-пака и перезагрузку через Fabric resource loader. В 26.3 использован
registerReloadListener, в 1.21.11 — registerReloader. Нейтральные ID эффектов/классы
заменили прежние обозначения; значения, длительности и механика сохранены. Wire key
hookah оставлен для совместимости с существующим relay. Старые переименования
требуют локального контент-пака. Это намеренное изменение публичного оформления.

Каталоги portable_devices.json и vaporfx/renames.json также читаются через менеджер
ресурсов. Публичные модели спорных предметов заменены ванильными fallback-моделями;
KSEPS не требуется. Оригиналы сохранены вне проекта. Публичный шаблон пака и утилита
упаковки находятся в content-pack-template/ и tools/build_content_pack.py.

Сборка больше не требует personalDoomWad и не включает IWAD. Runtime не переписывает
локальный WAD. Добавлены выбор IWAD в настройках DOOM и drag-and-drop; проверяются
заголовок, размер, каталог, диапазоны ресурсов и E1M1. Неудачная замена сохраняет
прежний файл. Данные не отправляются в relay. GPL runtime и исходники сохранены.

Добавлены собственные процедурные обои/иконки; OEM source artwork исключён.
Пользовательские обои доступны и на рабочем столе. Остальные лицензированные glyph
источники и их уведомления сохранены.

Фактически выполнено: clean build/check обеих целей; независимые IWAD import tests
обеих целей; 63736 проверок с локальным прежним каталогом и реальным HTTP-тестом
тестового relay; тесты RU/EN aliases, удаления алиасов при снятии пака и отказа
пустому каталогу. Аудит обоих JAR проверил отсутствие WAD (включая source archive),
исключённых путей/проверенных брендов и разрешение всех custom model texture refs.
Логи и SHA-256 установки: verification-2.2.0/.

Установлено в Vulkan, Vulkan2 (1.21.11) и vapetest (26.3), с резервными копиями
JAR/options. Старые локальные модели/имена сохранены отдельным personal content
паком в сборках; этот пак не входит в публичные артефакты и не предназначен для
распространения без разрешений. Options настроен на пак; запущенная игра может
перезаписать options при выходе — тогда его надо включить после перезапуска.

Не выполнялись: новый игровой/визуальный прогон resource reload, выбора IWAD,
анимаций и ОС file picker; проверка загрузки pack metadata реальным клиентом;
юридическая проверка всех оставшихся ресурсов и модерация площадок. Сайт не создан
и не развёрнут; ничего не опубликовано. Нейтральные названия не являются гарантией
допуска Modrinth. Дополнительные ограничения: docs/PUBLIC_CONTENT.md.


## 2.2.1 — gallery limit (2026-11-05)
Removed the 100-file cap from screenshot enumeration on both supported targets.
Gallery and attachment picker now list all PNG screenshots; the existing 24-texture
LRU cache and visible-cell rendering remain unchanged. Both offline Gradle builds
passed. Installed in Vulkan, Vulkan2 and vapetest with JAR backups and SHA-256
verification. No real-client gallery check performed.


## 2.2.3 — neutral models and effect label (2026-11-05)
Restored 248 preserved model geometries previously replaced by vanilla fallback
models, using new procedural unbranded textures. The personal resource pack
continues to supply original artwork and names; geometry redistribution rights
are not certified. Renamed the settings slider to Эффекты Vaporworks on both targets.
26.3 full offline build passed. 1.21.11 compiled and assembled, but checkClientOnly
failed twice on HTTP relay request (header parser received no bytes); earlier
state/photo/hose/ringtone checks passed. Both JAR asset audits passed. Installed
2.2.3 in Vulkan, Vulkan2, vapetest with backups and SHA-256 verification.
No in-game visual check of neutral or personal resource-pack models performed.


## 2.2.4 — original name residue (2026-11-05)
Excluded obsolete unused assets.zip from both targets; it contained original item
IDs. Phone deviceName now resolves the active resource-pack catalog label instead
of hardcoded OEM names. Renamed internal effect settings class/mixin and uniform
blocks consistently in Java, JSON, and GLSL; visual behavior is unchanged by intent.
Both full offline builds ultimately passed; the first 1.21.11 HTTP relay run failed
with EOF, then passed when rerun alone. Both public-JAR audits passed, and a scan
of filenames and uncompressed entries found no old mapped IDs (length >5) on
either target. Credits/third-party notices retained. Installed in Vulkan, Vulkan2,
vapetest with JAR backups and SHA256 verification. No real-client visual check.


## Personal resource-pack icons (2026-11-05)
Added preserved phone app-pack and desktop app icons to the external personal
resource pack (not public JAR). Original catalog labels and item models were
already present. Copied updated pack to Vulkan, Vulkan2 and vapetest and verified
icon entry bytes. No client resource reload or visual check performed.


## Personal pack tooltip-title correction (2026-11-05)
The personal pack catalog labels were correct, but core lang translations still
won in ItemNameMixin. Added matching original item-name translations for every
personal catalog entry to ru_ru/en_us in the external pack. Verified all 237 keys
and emitter_027 on each installed copy. No public JAR changes; no real-client
resource reload or tooltip visual check performed.

## VaperWorks / фото — 5 ноября 2026

Обе цели: просмотр фото получил кнопку «Закрыть фото»; Esc возвращает из
просмотра/выбора вложения вместо закрытия устройства. Отмена очищает выбранное
фото и получателя. Отправка оставлена отдельным действием. Превью укорочено,
чтобы не перекрывать обе кнопки. Отображаемое имя изменено на VaperWorks,
технический mod ID и пути сохранены. Модель emitter_027 получила короткий
непрозрачный RDA-корпус вместо высокого стеклянного бака; то же изменение
внесено в личный RP вне проекта. Визуальная проверка в клиенте пока не выполнена.

Обе полные Gradle build прошли (1.21.11 после повторного запуска из-за HTTP EOF
в relay-тесте). JAR установлен в Vulkan/Vulkan2 и vapetest, SHA-256 копий совпадает.

## VaperWorks 2.2.5 — 5 ноября 2026

Разделены бак emitter_027 и новая дрипка emitter_204 (личный RP: M200 RDA).
Атомайзеры семейства центрированы по X=8. Для моделей семейства добавлен
OLED с диапазоном 5–200 Вт через range_dispatch; мощность передаётся только
в визуальную копию стека, исходные серверные компоненты не меняются.
Создан генератор tools/build_device_display.py, обновлены личный RP и шаблон.
Обе полные offline Gradle build прошли. Аудит обоих JAR прошёл: исключённые
пути/термины/WAD отсутствуют, ссылки на текстуры разрешаются. Проверены центры
бака/дрипки и 196 порогов мощности. Установлено в Vulkan, Vulkan2, vapetest;
SHA-256 установленных JAR совпадает с артефактами. Внешний вид и динамическое
обновление OLED в реальном клиенте пока не проверены.

Сайт опубликован через Sites:
https://vaperworks.carefulmallard.chatgpt.site
Публичная версия 1, исходный commit 14dc1ff7da55399e1bc53d1a1c4088bb8b6bb1b8.
Страница открыта в браузере; переключение 1.21.11 -> 26.3 обновляет инструкцию
и Java 21 -> Java 25. Локальный preview недоступен. Мобильная проверка не проведена.
На сайте доступен нейтральный шаблон RP и инструкции; JAR ещё не опубликован
на Modrinth, аудит прав на геометрию остаётся открытым.

## 2.2.6 — 2026-11-05: online tables, audio, Author edition, own domain

Both client targets retain the same layouts/assets and receive the same changes:
- Durak lobby exposes local bots and online tables. Signed relay owns online
  rules/state, limits tables to six seats and allows the owner to add bots/start.
  Only the requesting account's hand is included in its view; UUID mapping is
  client presentation only. Tables are server-scoped, in-memory, expire after
  30 minutes without seated-user traffic, and do not survive relay restarts.
- Voice music advances by consecutive 960-sample frames, independent of callback
  timing; pause/resume/seek reset the cursor. No wall-clock overlap/gaps per packet.
- Portable profile RP can override UI skin. Private Apple Android label becomes
  iPad · iPadOS, retaining old aliases/stable ID for compatibility.
- tools/package_author_edition.py overlays private assets in a separate JAR,
  changes displayed edition name, retains mod ID, rejects WAD. Install one JAR
  edition only. Private Author artifacts are not uploaded to the public site.

Validation actually run: offline Gradle build/check for 1.21.11 and 26.3 passed
(64,023 client checks and 696 game/launcher checks each). Added jittered PCM
continuity check and real signed HTTP online-table checks to both target suites.
Nine Python relay tests passed, including bot completion/card conservation,
private hands, cross-room isolation, owner controls and existing admin tests.
Public JAR audit passed for both targets. Author embedded resources were compared
byte-for-byte with the private source pack and checked for no WAD entries.
An initial HTTP fixture run failed with an empty-response transport error; the
subsequent full runs passed. No in-game visual/listening or two-game-client
multiplayer session was run; those results are not claimed.

Installed final Author 1.21.11 in Vulkan and Vulkan2, moved replaced JAR/RP to
vaporworks-private-backups/replaced-226. Installed public 26.3 in vapetest.
Installed JAR hashes match final artifacts. Restart running clients to load them.

Site now served at https://suppresor.ru/ on user's VPS via separate nginx vhost;
MAX host/loopback port 8787 preserved. HTTPS certificate obtained, renewal timer
already enabled. Verified HTTP 200, WAD placeholder text, template ZIP, rendered
site download section in browser. Screenshot: /tmp/vaperworks-site-226.png.
Relay updated with server.py/durak.py after backup, service active. Live HTTPS
signed test: two ephemeral verification accounts + bot started and received
private hands; both explicitly left afterward. Existing MAX admin returns 200.

## 2.2.7 — 2026-11-05: device update notices and release history

Both supported targets check the public HTTPS release feed when a device opens,
with an hourly session cache, bounded response size and connection/request timeouts.
Requests run on a daemon worker; no player/server/account identifiers are included.
Settings exposes installed version/edition/target, manual retry, newer-version
notice, matching edition download, and a scrollable wrapped release history.
Download opens the browser (clipboard fallback); no running JAR is replaced.
Manifest download destinations are restricted to HTTPS suppresor.ru/downloads JARs.

Validation run: both full offline Gradle builds passed, including added numeric
version/edition suffix, target filtering, changelog and foreign-host rejection
checks. Both public JAR audits passed. No in-game visual test has been run for
this new screen. Author 1.21.11 installed in Vulkan/Vulkan2, standard 26.3 in
vapetest; replaced files backed up under private-backups/replaced-227.

Following explicit user instruction, the website now offers Author and standard
JAR downloads for both targets and a separate original-content RP; this supersedes
the earlier 2.2.6 note that Author artifacts were not published on the site.
Release metadata is website/vaperworks/dist/updates.json. Publish new JARs first,
then update this manifest; retain old paths for existing client links.
Live Java UpdateFeed.check against published HTTPS manifest passed: 2.2.6 Author
sees 2.2.7 with the matching 1.21.11 Author link and three changelog entries;
2.2.7 does not report a false update. All five published downloads matched local
SHA256 and HTTPS Content-Length; installed JAR hashes also matched.


## 2.2.8 — laptop placement in item frames

Both targets now return item-frame interactions to vanilla before checking the
held laptop when the frame is empty, contains another item, or Shift is held.
An installed laptop still opens its attached interface on ordinary right-click.
Both offline full Gradle builds and public JAR audits passed. Author 1.21.11 was
installed in Vulkan/Vulkan2 and standard 26.3 in vapetest; installed SHA256 hashes
matched the artifacts. Old JARs are in private-backups/replaced-228.
No in-game placement/rotation/opening scenario was run for this fix.
All five 2.2.8 website artifacts matched remote SHA256; the published HTTPS
update feed reports 2.2.8. Artifacts were uploaded before publishing metadata.

## 2.2.9 — remove Navigator from application menus

Removed Navigator from the aligned core title/color/ID lists and downloadable
application catalog on both supported targets. Saved installed IDs no longer
expose the app through phone/tablet/desktop home lists. Navigation implementation
is retained internally. Both offline full Gradle builds passed; 1.21.11 passed
on retry after an HTTP relay fixture transport failure. Author 1.21.11 installed
in Vulkan and Vulkan2 with prior JAR backups under replaced-229 and matching
SHA256. No real-client visual check. Modrinth's submitted 2.2.8 is unchanged.

## 2.2.10 — contacts, operator photos and custom ringtones

Both targets include the MAX contact warning height in the scrollbar content
height, allowing the last rows to be reached. Presence now uses the relay's
15-second clock-based result rather than requiring a matching vanilla tab UUID.
Skin heads are resolved from the current client player entity (tab info fallback)
on every display, so server skin providers and live texture changes can be used.
Last observed textures remain cached during that server session; unknown skins
still use initials. No external premium-account skin lookup is used.

Sounds settings accepts MP3/WAV imports and drag/drop, storing a private PCM copy
per server/account. Imports are limited to 8 MB/30 seconds, converted to 48 kHz
mono, and peak-limited. Incoming custom ringtones feed local playback and the
existing SVC injection; cancellation closes the local clip. Preview stays local.
MP3 decoding requires Simple Voice Chat. Tests cover WAV conversion, peak bounds
and preservation of a saved ringtone after a rejected import.

Admin has an authenticated server catalog/native dropdown and authenticated PNG
photo reconstruction with checksum, dimensions, size and room/sender/target
isolation. Multipart service records are replaced with clickable previews.
All 10 relay tests passed; both offline full builds and updated client checks
passed. The relay/admin files were deployed with SQLite/source backup at
/opt/vaporworks-relay/backups/update-2210-20261106-085045. Only the stale
play.neft.games FlashTurbo2021 account dafd6a... and RelayPolicyCheck user rows
were deleted; messages and the active 0c897b... profile were retained. Production
admin assets return 200; unauthenticated catalog/photo calls return 401.
No real-game scrolling, skin-change or two-client ringtone listening test ran.
Final author 1.21.11 JAR installed in Vulkan and Vulkan2; standard 26.3 installed
in vapetest, with matching SHA256. Prior installed JARs backed up in
private-backups/replaced-2210. Browser UI on a local isolated authenticated fixture
confirmed the native server dropdown and rendered reconstructed photo preview;
screenshot /tmp/vaperworks-admin-2210.png. Production credentials were unchanged.

## 2.2.11 — independent call engine and group settings

Both targets now always offer VaperWorks and Legacy in call settings, plus Fox
Mobile when installed. Selecting VaperWorks persists independently of Fox's own
CallStandard; it uses signed MAX signalling. Direct SVC contacts are resolved to
MAX accounts for this engine instead of silently using the Legacy protocol.
Legacy can use the existing standalone C/D group implementation without another
phone mod; with Simple Voice Call installed, its manager/adapter is reused.
Fox still requires the optional svc-fox-mobile installation. Switching engines
and settings is blocked during calls, including an optional manager's live call.

Phone settings exposes Fox's actual passwordProtectedCalls config and saves it
through Fox's config API. SVC group type (NORMAL, OPEN, ISOLATED) has separate
VaperWorks/Fox preferences under config/vaporworks-client/call-options.properties.
A pseudo optional mixin changes only Fox's CreateGroupPacket type argument in
createGroup/createPrivateGroup, preserving signalling and password handling.
Until explicitly configured, Fox retains each method's original group type.
These are SVC group audio modes, not multi-party MAX conference implementation.
Legacy signalling groups preserve their compatibility password convention.

Both final offline full Gradle builds passed, including existing checks. An
initial simultaneous build attempt hit a shared test-output ClassNotFound error;
sequential final builds passed. Author JARs packaged for both versions; Author
1.21.11 installed in Vulkan/Vulkan2 and standard 26.3 in vapetest, SHA256 verified.
Prior jars backed up under private-backups/replaced-2211. No real-client Fox,
Legacy, cross-engine call, optional mixin application or listening test ran.


## 2.2.12 — browser framebuffer copy and FPS investigation

Both maintained targets copy browser RGBA frames into NativeImage storage in a
single bulk operation, replacing the Render-thread pixel loop. Dimensions,
frequency, texture upload and layout stay unchanged. Sequential offline full
builds passed; byte-for-byte NativeImage comparison at 1920x1080 passed on both
runtime classpaths. Author editions packaged; Author 1.21.11 installed into
Vulkan/Vulkan2 and standard 26.3 into vapetest, SHA256 verified. Prior jars are
in private-backups/replaced-2212.

Two live 30-second JFR recordings of 2.2.11 showed VaperWorks frames in 10/2335
and 10/2456 Render-thread samples. These are not FPS-loss percentages and cannot
exclude GPU costs or rare freezes. No controlled mod/no-mod comparison, severe
FPS-drop reproduction, or real-game verification of the new browser change ran.
See docs/performance/2026-11-06-idle-audit.md for evidence and remaining findings.

### Sodium follow-up, 2026-11-06

Actual 1.21.11 production clients ran with Sodium 0.8.12 and 2.2.12 Author, plus baselines omitting VaperWorks. Two minimal and three adapted full-pack runs completed. Five 30-second samples had no frame >50ms; the severe reported drop did not reproduce. Full-pack mean render throughput varied 1095–1442 FPS with mod vs 1147 without; concurrent main-client load and hidden-window testing prevent causal FPS conclusions. No browser benchmark or visual check ran; 26.3 was not tested on Sodium here. User-launchable Prism copy: VaperWorks Sodium Test. Main instances unchanged. See docs/performance/2026-11-06-sodium.md for setup, exclusions, results, limitations and reproduction.

## 2.2.13 — local music player

Both supported targets now autoplay selected library tracks (when a boombox is
available), offer off/repeat-one/repeat-library modes, seek and volume sliders,
and persist the selected file/title, sample position, volume and repeat mode in
config/vaporworks-client/music-player.properties. Restored tracks start paused.
State checkpoints run on the decoder executor every five seconds, with a final
shutdown/disconnect save. Library editing supports rename and bounded up/down
ordering; repeat-library follows that stored order. Long music row and player
titles scroll within clipped bounds. No original shared assets changed.

Sequential offline full builds passed for 1.21.11 and 26.3. Existing audio-frame
jitter tests pass; added checks verify seek cursor alignment, repeat-one voice
restart and library rename/order persistence and boundary handling. Author jars
packaged for both targets. No real-client GUI/audio, restart persistence or
cross-client Voice Chat listening test ran. No installed Prism instance was
updated, as requested; no website files or remote update feed were deployed.

### 2.2.13 website publication

On 2026-11-06, all four standard/Author 2.2.13 jars were uploaded to
suppresor.ru. Server SHA256 matched each local artifact and public HTTPS HEAD
Content-Length matched each file. Then index.html and updates.json were replaced
via .next files. Public GET verified the live manifest against the local JSON,
seven changelog entries, newest version 2.2.13 and all four index download links.
Site/manifest backups: /var/backups/vaperworks-site-2213 on VPS. Installed Prism
jars remain 2.2.12; no in-game notification observation was performed. Existing
clients can use Settings > Updates > manual check to bypass the session cache.

## 2.2.14 — mutual contact exchange

Both supported clients implement Shift + right-click on a nearby player while
holding a phone. The signed relay resolves the clicked UUID among active users
in the same room and delivers an expiring request. MAX/Contacts expose a scrollable
request list with Accept/Decline; incoming requests show an overlay even with the
phone closed. Acceptance inserts both contact directions transactionally. Private
messages and new group invitations require contacts; outgoing VaperWorks/Fox/Legacy
calls resolve through confirmed contacts. Existing groups and messages are retained.
The relay now returns only self and confirmed contacts in its user directory.
Contacts are persisted per server/account in SQLite, not imported automatically
from historical conversations. Requests expire after seven days and are throttled.
UUID/nickname claims remain client supplied; proximity is a client interaction
check, not cryptographic verification by the Minecraft server.

Validation: all 13 Python contact/admin/card tests passed, including decline,
recipient authorization, ambiguous/offline target, server isolation, preservation
across relay restart and messaging/group gates. Final sequential offline full
builds passed for 1.21.11 and 26.3; each reports 64,026 catalog/actual signed HTTP
relay checks plus 696 phone game/launcher checks and the existing audio/terrain
checks. An intermediate 1.21.11 HTTP fixture run failed with EOF; the final rerun
passed. No two-player real-game interaction, request-layout visual check or live
Fox/Legacy call scenario was performed for this change. Shared assets unchanged.

Relay deployed with source/SQLite backup under
/opt/vaporworks-relay/backups/update-2214; service active, admin HTTP 200 and both
new SQLite tables verified. Author 1.21.11 installed in Vulkan/Vulkan2 with matching
SHA256; prior jars backed up under private-backups/replaced-2214. Running clients
need a restart to load this version.

All four standard/Author 2.2.14 jars were uploaded to suppresor.ru with remote
SHA256 matching the local files. index.html and updates.json were then atomically
replaced; previous files are in /var/backups/vaperworks-site-2214. Shared assets
were compared against 2.2.13: all 2,456 assets match in each target.

## 2.2.15 — additional device variants

Added emitter_205, emitter_206 and emitter_207 to the shared catalog and shared
assets: original block geometry, beveled shell, ribbed inset, mouthpiece and
indicator, in three colors. Private content pack and Author editions provide
Pod Salt Onyx 4000 naming/branding and aliases Onyx, Onyx 4000, Оникс (blue),
Onyx Green and Onyx Violet. No brand strings or source product imagery were added
to the standard assets. Power range 5–25 W / default 12 W is a gameplay setting,
not a claimed hardware specification. Reference: official Pod Salt Onyx 4000 page.

Validation: sequential offline full builds passed for Fabric 1.21.11 and 26.3;
each reported 64,875 client catalog/HTTP checks (241 models, 70 flavors), 696 game
logic checks, and existing visual/audio tests. All six public/private model texture
references and nonzero element dimensions checked. Both standard and Author jars
verified for catalog separation and new item definitions. No real-game visual or
input test performed for this change. Author 1.21.11 installed in Vulkan and Vulkan2;
previous jars preserved under private-backups/replaced-2215. Restart required.

Published all four 2.2.15 jars and the updated private resource pack to
suppresor.ru: remote/local SHA256 match for all five downloads. Live HTTPS
manifest equals local JSON; current resource-pack link and five Content-Length
values verified. Website metadata backup: /var/backups/vaperworks-site-2215.

## 2.2.16 — watertight hose bends

The hose renderer previously constructed a separate hexagonal cross section for
each segment. Adjacent faces disagreed about their shared endpoints at bends,
leaving visible gaps; the vertical-axis fallback could also twist those sections.
Both targets now use HoseMesh to construct one shared ring per path point, with
averaged tangents and a transported orientation. The terrain curve, collision
clearance, radius, textures and attachment positions remain unchanged.

Validation: sequential offline full builds passed for 1.21.11 and 26.3, including
64,875 catalog/HTTP checks, 696 phone game checks and existing terrain/audio tests.
New regression checks exercise a block-edge bend and a nearly vertical run:
finite vertices, constant radius, normalized normals, no ring flip, and every
interior mesh edge shared by exactly two faces. First 1.21.11 build encountered
the existing HTTP fixture EOF; final rerun passed. No real-game visual check was
performed. Author 1.21.11 installed in Vulkan/Vulkan2; previous jars preserved in
private-backups/replaced-2216. Shared assets/private RP remain unchanged.

Published four 2.2.16 jars: remote/local SHA256 matches, live HTTPS manifest matches
local JSON, and all four public download sizes verified. Website metadata backup
is /var/backups/vaperworks-site-2216. Resource-pack download remains 2.2.15 because
its contents did not change.

## 2.2.17 — outward-facing hose walls

User screenshot on 2.2.16 still showed missing wall fragments. Shared rings fixed
seam topology but retained the old inward face winding. Reversed quad vertex order
in both renderers so geometric front faces point outward, matching radial normals.
The regression fixture now also checks geometric face normals against outward ring
normals on a sharp bend and near-vertical run. The hose now uses a dedicated fully
opaque 16x16 texture (same dark RGB 26/31/38 as the original sampled corner), rather
than sampling a corner of an item atlas; this asset is available in standard and
Author jars without requiring a resource pack. Curve/collision/radius unchanged.

Validation: final sequential offline full builds passed for Fabric 1.21.11 and
26.3, including hose topology/winding tests, 64,875 catalog/HTTP checks and 696
phone game checks. An initial 1.21.11 HTTP fixture run failed with EOF; rerun passed.
Verified the opaque hose asset is present with alpha 255 throughout all four
standard/Author jars. No real-game visual check performed. Author 1.21.11 installed
in Vulkan and Vulkan2; old jars backed up under private-backups/replaced-2217.

Published four 2.2.17 jars to suppresor.ru; remote/local SHA256 and public HTTPS
Content-Length matched. Live update manifest matches local JSON. Previous website
metadata preserved under /var/backups/vaperworks-site-2217.

## 2.2.18 — Windows panel theme colors

Both supported PhoneScreen implementations now derive taskbar, Start menu,
search, power menu, window titlebar, labels and hover colors from theme.dark.
Monochrome system icons have matching light foreground variants in dark mode.
Light-theme colors, layout and behavior remain unchanged. No platform deviation.

Validation: sequential offline full builds passed for Fabric 1.21.11 and 26.3,
including 64,875 catalog/HTTP checks and 696 phone game checks in each target.
All four standard/Author jars contain the eight dark icon assets. Author 1.21.11
installed in Vulkan/Vulkan2; previous jars backed up under replaced-2218.
No real-game visual check performed.

Published four 2.2.18 jars; remote/local SHA256 and public HTTPS download sizes
matched. Live manifest matches local JSON. Website metadata backup:
/var/backups/vaperworks-site-2218. Private resource pack remains 2.2.15.

## 2.2.19 — movable Windows desktop shortcuts

Both supported targets now allow dragging an application from Start/pinned/search
results to the desktop, moving desktop shortcuts on a 55-cell grid, and removing
shortcuts via a drag-only removal target. A normal click still launches the app.
Occupied cells swap with an existing shortcut; new shortcuts move the occupant to
a free cell and reject the drop if no free cell exists. Drops outside the desktop
cancel. App installation is unaffected. A separate persisted desktopSlots map
preserves the initial arrangement and keeps Android launcher positions separate.
Uninstalled DOOM shortcuts are hidden until that app is installed again.

Validation: sequential offline full builds passed for Fabric 1.21.11 and 26.3;
64,875 catalog/HTTP and 696 phone game checks passed in each. No interactive
in-game drag/drop or restart persistence check was performed. Author 1.21.11
installed into Vulkan/Vulkan2; old jars retained under replaced-2219.
Published four 2.2.19 jars: remote SHA256 matches local artifacts, live HTTPS
manifest matches local JSON, all public download sizes match. Website metadata
backup: /var/backups/vaperworks-site-2219. Resource pack remains 2.2.15.

## 7 ноября 2026 — крупный дисплей и наклонная клавиатура ноутбука

Обе поддерживаемые цели используют одинаковую компоновку GUI ноутбука:
видимая глубина клавиатуры/тачпада составляет 16% прежней, общая расчётная
высота уменьшена с 990 до 590, смещение центра — с 255 до 45. Дисплей
занимает основную часть интерфейса. Обратное преобразование координат
применяется к кликам, перетаскиванию и прокрутке тачпада. Анимация крышки
согласована с новым ракурсом (камера 82°, раскрытие 62.4°); конечная
проекция дисплея сохранена. Изменены только GUI, модели предметов и ресурсы
не менялись. Различий между целями не добавлено.

Проверки: на Java 25 успешно выполнены последовательные `gradle --offline build`
и `gradle --offline -PminecraftTarget=26.3 build`. Отдельный численный прогон
проверил обратимость координат рядов клавиш/тачпада и конечные положения
крышки для обеих целей. Логи: `/tmp/vaporworks-laptop-12111.log` и
`/tmp/vaporworks-laptop-263.log`. Реальная визуальная проверка и интерактивная
проверка клавиатуры/тачпада в игре после этой правки не выполнялись.
Сборки не устанавливались в игровые профили и не публиковались.

Дополнение: получен и просмотрен настоящий OpenGL-кадр интерфейса 1.21.11
в отдельном тестовом клиенте без игрового мира: `docs/laptop-preview/laptop-large-screen.png`.
Временный сценарий выводил стандартный PhoneScreen без tick игрового мира;
исходник LaptopVerification после снимка восстановлен. Проверен только статичный
вид открытого ноутбука; ввод, анимация и 26.3 этим снимком не проверены.

## 7 ноября 2026 — кнопка двух положений ноутбука

В обеих целях кнопка справа внизу корпуса переключает «Развернуть» /
«Согнуть наполовину». Развёрнутое положение возвращает прежнюю глубину
клавиатуры 1.0, расчётную высоту 990 и смещение 255; полусогнутое использует
0.16, 590 и 45. Анимация открытия/закрытия выбирает соответствующий ракурс.
Открытое приложение не меняется, закрытие устройства не запускается.
Выбор сохраняется в laptop.json (общий для обычного и старого ноутбуков).
Телефоны, планшеты, общие ресурсы и модели предметов не менялись.

Финальные последовательные `gradle --offline build` и
`gradle --offline -PminecraftTarget=26.3 build` на Java 25 успешны.
Логи: `/tmp/vaporworks-fold-toggle-12111.log`, `/tmp/vaporworks-fold-toggle-263.log`.
В отдельном настоящем OpenGL-клиенте 1.21.11 без мира сценарий отправил
события мыши в кнопку корпуса: compact -> expanded -> compact; проверены
изменение флага, сохранение приложения и closingAt=0. Результат:
`docs/laptop-preview/fold-verification.txt`; оба кадра laptop-toggle-compact.png
и laptop-toggle-expanded.png просмотрены. Первый запуск завершился без
результата сценария; успешен повторный с явным VAPORWORKS_FOLD_PREVIEW=1
(опциональный сценарий сохранён только в client12111Test).
Старые helpers LaptopVerification обеих целей обновлены для двух глубин
клавиатуры и текущего смещения; полный серверный сценарий не запускался.
Интерактивный прогон 26.3, повторное открытие после перезапуска и ввод
на клавиатуре/тачпаде в двух положениях отдельно не проверялись.
В игровые профили не устанавливалось, публикация не выполнялась.

## 2.2.20 — release of laptop fold toggle

Packaged the current shared-workspace changes from the separate laptop-fold chat.
No additional gameplay changes. Final sequential offline full builds passed for
1.21.11 and 26.3 (/tmp/vaperworks-2220-12111.log and /tmp/vaperworks-2220-263.log).
The initial sandboxed Gradle invocation could not initialize native services;
the authorized rerun with access to the existing Gradle cache passed. Interactive
validation remains as documented in the preceding fold-toggle entry: actual
1.21.11 OpenGL preview and mouse toggle passed in the source chat; no additional
interactive verification or 26.3 gameplay run performed for this release.
Published four 2.2.20 standard/Author jars to suppresor.ru. All four remote SHA256
values and public HTTPS sizes match local files; live manifest equals local JSON.
Installed Author 1.21.11 in Vulkan/Vulkan2, prior jars in replaced-2220 private
backups. Website metadata backup: /var/backups/vaperworks-site-2220. RP unchanged.

## 8 ноября 2026 — переключатель справа вне ноутбука

В обеих целях переключатель удалён с корпуса и отрисовывается отдельно
справа в координатах GUI. Его размер не зависит от масштаба ноутбука;
между правым краем корпуса и кнопкой оставлен зазор 10 единиц GUI.
Масштаб ноутбука резервирует боковое место, чтобы кнопка помещалась в окне.
В развёрнутом режиме подпись «Согнуть наполовину» занимает две строки.
Попадание мыши проверяется до преобразования координат устройства.
Геометрия клавиатуры и существующее сохранение положения не менялись.

Проверки: последовательные полные offline build на Java 25 успешны для
1.21.11 и 26.3. Логи `/tmp/vaporworks-external-button-12111.log` и
`/tmp/vaporworks-external-button-263.log`. Численно проверены зазор и попадание
кнопки в окно для 48 комбинаций размеров и двух положений.
В OpenGL-клиенте 1.21.11 без мира выполнен сценарий VAPORWORKS_FOLD_PREVIEW=1:
события мыши по внешней кнопке переключили compact -> expanded -> compact,
приложение сохранилось, закрытие не запустилось. Результат и просмотренные кадры:
`docs/laptop-preview/external-button-verification.txt`,
`laptop-external-button-compact.png`, `laptop-external-button-expanded.png`.
Интерактивная проверка 26.3 и проверка в игровом мире не выполнялись.
Эта правка не устанавливалась в игровые профили и не публиковалась.

## 22 ноября 2026 — iPhone, жест разблокировки и камера в MAX

В Fabric 1.21.11 и 26.3 поправлена посадка экрана в рамке iPhone.
Плитка на главном экране открывает MAX и показывает его собственный значок.
Подсказка на экране блокировки сопровождает вертикальное перетаскивание
с зажатой левой кнопкой мыши. При установленном PIN жест открывает ввод
кода или запускает ранее настроенный Face ID.

Отпечаток выключен по умолчанию и доступен на поддерживаемых моделях,
включая iPhone Duo. Остальные iPhone показывают настройку Face ID.
Старый флаг отпечатка сбрасывается, поскольку он не отличал явное включение
от старого значения по умолчанию. PIN при этом сохраняется. Игровой Face ID
локально сравнивает сохранённый шаблон внешности без проверки живости.
Исходные кадры проверки лица не сохраняются и не отправляются.

Webcam 4.4.1 используется на клиенте для доступа к выбранной камере.
В чате MAX через «Вложения → Кружок» можно записать, просмотреть,
перезаписать и отправить двухсекундное видео без звука. Оно передаётся
через настроенный сервис MAX существующим подписанным транспортом.
На стороне получателя для просмотра достаточно обновлённого Vaporworks.
Сервер Minecraft может быть ванильным.

Новые модели доступны через переименование железного слитка в наковальне:
iPhone Duo (`handset_008`), Samsung Galaxy Z Flip (`handset_009`),
Samsung Galaxy Z Fold (`handset_010`), OPPO Find X (`handset_011`) и
HONOR Magic (`handset_012`). Складные корпуса используют статичные
компоновки. Модели, корпуса, цветовые варианты и каталог общие для обеих целей.

### Телефоны, контакты и игра «4 в ряд»

iPhone 13 (`handset_013`) доступен через наковальню. В перекраске добавлены
заводские палитры, включая Burgundy для iPhone 18 Pro. Локальные цвета
сохраняются по модели. Значок MAX в стандартном интерфейсе и встроенных
ресурс-паках взят из официального брендбука. Запросы контактов,
приглашения в игру и обновления показываются в диалоге внутри телефона.

В админ-панели реле можно создать направленный запрос контакта или сразу
добавить игроков друг другу. Онлайн-игра устанавливается из магазина
приложений в телефоне. Реле проверяет очередь, допустимость хода и итог
партии. Пакетная отправка фотографий и кружков использует обновлённое реле,
а клиент умеет передавать вложения по частям через старое реле.

Конец шланга использует точку соединения на модели трубки и следует за
позой руки в первом и третьем лице. Когда модель игрока ещё не была
отрисована в текущем ракурсе, используется оценка позиции руки.

Оба клиента проверены в OpenGL на отдельных ванильных серверах Minecraft
и локальном MAX. Проверки включали жест и PIN, распознавание заранее
записанного кадра через клиентский Webcam, предпросмотр и доставку
кружка, новые корпуса, перекраску iPhone 13, диалог контакта, начало
партии и ходы обоих игроков. Фото размером 530040 байт дошло с открытым
чатом за 973–1031 мс на 1.21.11 и за 617–1988 мс на 26.3. Сделаны кадры
шланга от первого и третьего лица. Физическая камера и задержка на
публичном MAX не проверялись.

Обе полные offline-сборки Gradle на Java 25 прошли, включая задачи
`check`. Прошли 15 тестов реле и проверка синтаксиса `relay/web/app.js`.

### Публикация 2.2.22

На новом хосте `169.40.37.218` сайт nefthelp.ru уже выдавал 2.2.21.
Для публикации эти изменения получили версию 2.2.22. Обе полные сборки
новой версии прошли. Опубликованы обычная и авторская редакции для
1.21.11 и 26.3, обновлённый ресурс-пак и запись в ленте обновлений.
Авторские ресурсы взяты из опубликованной 2.2.21 и дополнены новыми
записями каталога, переводами и официальными значками MAX.
У страницы, ленты обновлений и всех пяти файлов совпали локальные
и полученные по публичному HTTPS контрольные суммы SHA-256.

Развёрнуто обновление реле и админ-панели. Перед заменой сделаны копии
файлов и согласованная копия SQLite в
`/var/backups/vaperworks-2.2.22.TAJZzq`. Через публичный HTTPS прошли
подписанный обмен контактами, приглашение и ход в «4 в ряд» и пакетная
передача тестовых частей фото и кружка. Запрос админ-панели без сессии
отклонён с 401. Временные записи проверки удалены.

### Продолжение: складные телефоны и медиа

Для iPhone Duo, Galaxy Z Fold и Z Flip добавлены управление раскрытием в
интерфейсе и переход между состояниями; Flip раскрывается при открытии
экрана телефона. Корпус сложенного Duo сделан шире и короче, число задних
камер исправлено на две. Предпросмотр Face ID показывает веб-камеру без
распознавания лица: защитой остаётся PIN. Кружки записывают изображение с
камеры и звук с микрофона, голосовые сообщения возвращены. Ограничения
текущего формата: кружок — 2 секунды, голосовое — до 5 секунд.

Складывание реализовано для интерфейса телефона; анимация самой модели
предмета в руке пока не реализована. Физические камера и микрофон, внешний
вид новых состояний в игре и совместимость со старым публичным реле после
этих изменений не проверены. Новые изменения не опубликованы.

### Публикация 2.2.23

По просьбе пользователя текущие изменения опубликованы на nefthelp.ru для
Minecraft 1.21.11 и 26.3 в обычной и авторской редакциях. Обе полные
offline-сборки Gradle с проверками прошли. Файлы проверены на сервере по
SHA-256 перед переключением страницы и ленты обновлений. Сохранены копии
предыдущих страницы и ленты в `/var/backups/vaperworks-2.2.23`.
Анимация модели в руке, дефект модели Flip и внешний вид Duo в авторской
редакции отложены по просьбе пользователя.

### Запись MAX, складные экраны и Face ID

Linux сначала пробует захват через PulseAudio или PipeWire. OpenAL и Java
Sound дают запасные способы записи. В транспорте MAX формат не менялся.
Записаны 16 000 отсчётов синтетического сигнала через монитор виртуального
устройства PipeWire. Это проверяет захват сигнала, но не физический
микрофон, совмещение с веб-камерой или интерфейс в игровом клиенте.

При переходе между состояниями створки показывают обои. Flip раскрывается
над шарниром и успевает сложиться перед уходом интерфейса с экрана. На
внешнем дисплее Duo есть боковой вырез, на внутреннем показана область
пониженной плотности пикселей над камерой. Обновлены общие модели Duo,
Flip и iPhone 13. Face ID показывает анимацию регистрации поверх
предпросмотра. PIN остаётся средством разблокировки. Внешний вид этих
изменений в Minecraft не проверен.

### Единый дисплей в анимации складных телефонов

В обеих целях при складывании Duo, Z Fold и Z Flip текущий интерфейс
рисуется одним кадром. Размер дисплея меняется вокруг центра у Duo и
Fold. У Flip при раскрытии поднимается верхний край, а при закрытии
внутренний дисплей сменяется внешним. На Duo фронталка внешнего экрана
перенесена в верхний правый угол, подэкранная камера внутреннего
расположена над правой половиной ближе к середине. Исправлены
лицевые грани моделей Duo, Z Flip, Z Fold и iPhone 13. Модели
предметов в руке сохраняют сложенное состояние.

Полные offline-сборки 1.21.11 и 26.3 прошли. В отдельном клиенте 26.3
с финальным авторским JAR сняты и просмотрены закрытые, промежуточные,
открытые и складывающиеся состояния, а также вид четырёх моделей спереди
в руке. Снимки находятся в `build/client-26.3/run-fold-author/screenshots`.
В самой сборке Fabulously Optimized новый JAR установлен с резервной копией.

### Публикация 2.2.24

На nefthelp.ru опубликованы обычная и авторская редакции для Fabric
1.21.11 и 26.3. Полные offline-сборки обоих целевых вариантов прошли.
Публичная страница, лента обновлений и все четыре JAR скачаны по HTTPS
и сверены по SHA-256. Копии предыдущей страницы и ленты сохранены в
`/var/backups/vaperworks-2.2.24.AXSgww`.

### Публикация 2.2.25

У общих моделей OPPO Find X и HONOR Magic однотонная голубая текстура
экрана в обычном варианте и с чехлом. Проверены модели и текстуры внутри
четырёх JAR. Отдельной визуальной проверки в Minecraft не было.

Оба клиента передают версию VaperWorks в подписанном запросе реле.
Админ-панель показывает её в списке игроков. Для старого клиента и для
записи без версии отображается «Неизвестна». Полные сборки обоих вариантов
и 16 тестов реле прошли. На рабочем реле проверены запись переданной
версии, совместимость со старым запросом и авторизация списка игроков.

На nefthelp.ru опубликованы обе редакции для Fabric 1.21.11 и 26.3.
Публичная страница, лента обновлений и все четыре JAR сверены по SHA-256.
Копии файлов и SQLite сохранены в `/var/backups/vaperworks-2.2.25.Tph4PW`.

### Анимации Galaxy Z Flip

При раскрытии и складывании нижняя половина внутреннего дисплея
сохраняет размер, а верхняя вращается вокруг шарнира. При закрытии
после прохождения положения ребром виден внешний экран. По Esc
телефон сначала складывается, затем уходит вниз.

В 1.21.11 и 26.3 прошли сборки и прогоны в клиенте. Проверены
автоматическое раскрытие, складывание кнопкой, повторное раскрытие
и складывание через Esc. В шести кадрах движения каждой версии
пиксели видимой центральной области нижней половины совпали с
кадром полностью раскрытого телефона.

### Стык Galaxy Z Flip и шарнир iPhone Duo

У Galaxy Z Flip внутренняя панель рисуется непрерывно на стыке
половин. Кромка внешнего дисплея обрезается по линии шарнира
во время поворота.

У iPhone Duo левая створка поворачивается вокруг бокового шарнира.
На ней виден внешний дисплей, затем ребро и левая часть общего
внутреннего экрана. Правая часть внутреннего экрана остаётся на той
же стороне шарнира. При закрытии через Esc Duo сначала складывается
и затем уходит вниз.

Полные сборки Fabric 1.21.11 и 26.3 прошли. В реальных клиентах
проверены открытие и закрытие обоих устройств, возврат Duo к внешнему
экрану и складывание Duo перед выходом через Esc. Просмотрены
промежуточные кадры обеих версий. Для 26.3 прогон выполнен на
авторском JAR, установленном затем в локальную сборку
Fabulously Optimized.

### Исправление перекрытия дисплеев в 2.2.26

У Galaxy Z Flip и iPhone Duo во внешней фазе поворота виден
неподсвеченный корпус за внешним дисплеем. Внутренние обои, часы,
индикаторы и подсказки рисуются только во внутренней фазе. Граница
видимого корпуса следует за кромкой поворачиваемой створки.

Полные сборки обеих версий прошли. Проверены открытие и складывание
в авторских клиентах Fabric 1.21.11 и 26.3. Просмотрены кадры обеих
фаз и проверен цвет открытой части корпуса в четырёх промежуточных
кадрах каждого клиента.

На nefthelp.ru опубликованы обычная и авторская редакции для обеих
версий Minecraft. Страница, лента и четыре JAR скачаны по HTTPS
и сверены по SHA-256. Резервная копия страницы и ленты находится
в `/var/backups/vaperworks-2.2.26.o6M6Rj`.

### 2.2.28 — резерв MAX и устройства KSEPSP

Обе версии Fabric получили автоматическое переключение MAX на
резервный HTTPS-адрес. Резервный URL можно изменить в настройках
клиента. Оба адреса действующего сервиса используют одно реле.

Три стационарных телефона KSEPSP распознаются по английским и русским
названиям. Телефоны работают в рамках, у двух старых моделей дисковый
набор. Обычные и старые мониторы с клавиатурой и без неё открывают
рабочий стол из рамки. Старые мониторы используют квадратный экран.
Модели предметов предоставляет отдельно установленный ресурс-пак KSEPSP.

Полные сборки Gradle для Fabric 1.21.11 и 26.3 прошли. В обоих
собранных JAR проверены автоматическое переключение, повторное
использование резерва и отправка того же подписанного запроса при
переключении. Проверено содержимое стандартных и авторских JAR.
Новый игровой прогон для этого выпуска не проводился.

На nefthelp.ru опубликованы обычная и авторская редакции. Страница,
лента обновлений и четыре JAR скачаны по HTTPS и сверены по SHA-256.
Клиентский код проверки обновлений выбрал соответствующий JAR во всех
четырёх комбинациях версии Minecraft и редакции. Резервная копия
страницы и ленты находится в `/var/backups/vaperworks-2.2.28.gucncO`.

### 2.2.29 — чёрные дисплеи моделей и Cellphone KSEPSP

У всех 13 сенсорных телефонов дисплей модели предмета чёрный,
в том числе у моделей в чехлах. Интерфейс смартфона сохраняет обои.

Щит с именем `Cellphone` или `Мобильный телефон` открывает отдельный
экран звонков с цифровой клавиатурой и контактами MAX. Он работает
в руке и в рамке. При приседании использование щита остаётся обычным.
Модель предмета предоставляет отдельно установленный ресурс-пак KSEPSP.

В Fabric 1.21.11 и 26.3 проверены открытие из руки и рамки, модель
KSEPSP, ввод номера, реакция на неизвестный номер и закрытие экрана
после удаления рамки. Просмотрены кадры интерфейса из обоих клиентов.
В четырёх JAR проверены текстуры дисплеев всех 26 вариантов моделей.
Звонок между двумя клиентами в этом прогоне не проверялся.

На nefthelp.ru опубликованы обычная и авторская редакции 2.2.29
для обеих версий. Страница, лента и четыре JAR проверены по HTTPS.
Резервная копия страницы и ленты в `/var/backups/vaperworks-2.2.29.oRE4Kbzw`.

### 2.2.30 — встроенные модели телефонов и мониторов

Четыре телефона и четыре монитора получили собственные модели
предметов. Наименования предметов на английском и русском сохраняются.
При наличии соответствующей модели в KSEPSP используется ресурс-пак.
Мониторы по-прежнему открывают рабочий стол из рамки.

Обе версии Fabric загрузили все восемь встроенных моделей для
английских и русских имён без ресурс-пака. В обоих клиентах проверены
вид старого монитора в рамке и открытие его рабочего стола. На 26.3
с включённым KSEPSP подтверждено использование модели Cellphone
из ресурс-пака и открытие интерфейса звонков.

На nefthelp.ru опубликованы обычная и авторская редакции 2.2.30 для
обеих версий. Страница, лента и четыре JAR скачаны по HTTPS и сверены
по SHA-256. Резервная копия страницы и ленты
в `/var/backups/vaperworks-2.2.30.TlphMLj9`.

### 2.2.32 — терминалы KSEPSP

Handmade Terminal и Old Handmade Terminal, включая русские названия,
открывают квадратный рабочий стол старого монитора из рамки. В авторскую
сборку включены их оригинальные модели и текстуры KSEPSP. В обычной
сборке встроенная модель использует оформление старого монитора с
клавиатурой, оригинальная модель доступна через ресурс-пак KSEPSP.
Проверены обе версии Fabric без ресурс-пака: распознавание всех четырёх
названий, загрузка моделей из авторского JAR и открытие интерфейса
старого терминала из рамки.

## Terminal KSEPSP — 23 ноября 2026

Версия 2.2.34 распознаёт в рамке предметы Terminal и Терминал и открывает рабочий стол старого монитора. Модели и связанные текстуры телефонов, мониторов и терминалов импортированы из предоставленного архива KSEPSP в обе редакции JAR; файл с указанием авторства сохранён.

Выполнены сборки `gradle --offline build` и `gradle --offline -PminecraftTarget=26.3 build`. Для обеих версий запущена проверка реального клиента с локальным сервером без ресурс-пака: проверены оригинальные модели и открытие Терминала в рамке. Содержимое моделей и текстур в четырёх JAR побайтово сверено с архивом KSEPSP.

## 2.2.35 — повторная отправка фото MAX

Каждая новая отправка добавляет в PNG уникальное служебное поле, сохраняя
пиксели и совместимость с существующим протоколом вложений. Это позволяет
передавать одинаковые изображения повторно, не отключая защиту реле от
повторной доставки частей после сетевой ошибки.

Полные offline-сборки и проверки Gradle прошли для Fabric 1.21.11 и 26.3.
Автоматическая проверка с локальным подписанным HTTP-реле подтвердила две
отдельные доставки одного фото, неизменность пикселей и подавление повторов
сетевого запроса. Проверка в двух игровых клиентах не проводилась.

Версия 2.2.35 опубликована на nefthelp.ru в обычной и авторской редакциях
для обеих версий Minecraft. Страница, лента и четыре JAR скачаны по HTTPS
и сверены по SHA-256. Предыдущие страница и лента сохранены на сервере в
`/var/backups/vaperworks-2.2.35`.

## 26.3 — номера Vaporworks и ярлык Fox Mobile

MAX автоматически выдаёт игрокам восьмизначные номера. Панель позволяет
переопределять личные номера, назначать номера организаций и их глав.
В приложении «Телефон» можно набрать номер, а глава организации может
добавлять и удалять участников. Лично сохранённый номер виден владельцу
книги контактов, подтверждённый обмен добавляет контакт и номер обоим
игрокам. Для вызовов используется Simple Voice Chat. Ярлык Fox Mobile
скругляет оригинальный логотип по маске системных значков и открывает
экран установленного мода.

Прошли 24 теста реле и offline-сборка Fabric 26.3. На двух клиентах 26.3
с Fox Mobile 1.3.25 и Simple Voice Chat 2.6.24 проверены оригинальный логотип
со скруглением, открытие оригинального экрана Fox Mobile, автоматическая
выдача номеров, личное сохранение и взаимный обмен контактами, звонок на
номер организации, подключение обоих клиентов к одной голосовой группе
и завершение вызова. Передача звука с микрофона не проверялась. Клиент
1.21.11 для этой задачи не обновлялся и не пересобирался. Изменения
реле и клиента позднее развёрнуты на рабочем хосте в версии 2.2.36.

## 26.3 — встроенный Fox Mobile

В 2.2.38 Fox Mobile 1.3.25 включён в клиентский JAR с разрешения
правообладателя; лицензия и уведомление сохранены. Вложенный JAR изменён:
требование Simple Voice Chat заменено рекомендацией, а инициализация клиента
и mixin Fox Mobile отключаются при отсутствии голосового чата. Для работы
Fox Mobile и голосовых вызовов по-прежнему необходим Simple Voice Chat;
без него Vaporworks запускается и сообщает причину недоступности Fox.
В настройках телефона можно выбрать, какой интерфейс открывают предметы
телефона. Отдельная кнопка приложения Fox открывает его интерфейс.

Offline-сборка 26.3 прошла. На двух игровых клиентах с Simple Voice Chat
проверены встроенный Fox, выбор приоритета, значок, номера, контакты и
вызов организации. Отдельно проверены запуск без Simple Voice Chat и
запуск при одновременной установке отдельного Fox Mobile. Микрофон и
передача звука не проверялись. 1.21.11 для этой версии не пересобирался.

Версия 2.2.38 опубликована на хосте в обычной и авторской редакциях
для 26.3; ссылки на 1.21.11 на главной странице скрыты.

## 7 декабря 2026 — телефон в левой руке во время звонка

В Fabric 1.21.11 и 26.3 у звонка есть три представления: телефон в левой
руке при закрытом меню, прежний экран телефона и полноэкранный режим.
F7 открывает полноэкранный режим из игры, кнопка «На весь экран» делает
то же из прежнего экрана. «В руку» возвращает управление игрой. В
компактном режиме модель предмета в физической левой руке и модель
второго телефона скрываются в отрисовке первого лица. Инвентарь,
выбранный слот, обработка предметов и Simple Voice Chat сохраняют прежнюю
логику.

Кадр снимается виртуальной селфи-камерой перед собеседником. Клиент
рисует модели блоков, блок-сущностей и обычных сущностей в текстуру
256×192 с частотой до 10 кадров в секунду. Радиус ограничен 10 блоками,
кадр содержит до 600 блоков и до 40 сущностей. Для игрока используется
штатный рендер модели, поэтому в кадре видны анимации Emotecraft,
которые уже воспроизводит клиент. Emotecraft распространяет эмоции
через свою обычную синхронизацию.

Для видео используются уже полученные чанки и сущности. Камера не
запрашивает новые чанки и не передаёт кадры по сети. За пределами
прогрузки клиента остаётся голосовой звонок. Полноэкранный режим
позволяет выключить камеру на своём экране. Кадр отображает ближнюю
сцену. Облака, частицы и поверхность жидкостей в нём не рисуются.

В игровых OpenGL-клиентах обеих версий проверен тестовый звонок на
локальных серверах. В кадре видны текстуры блоков, мобы и анимация
хлопков Emotecraft на тестовом удалённом игроке. Проверены режим в
руке и полный экран. Обмен эмоциями между двумя живыми клиентами
и задержка в сети отдельно не измерялись.

## 2.2.39 — 7 декабря 2026 — камера телефона для Fabric 26.3

В видеозвонке сверху выводится только игровой ник, если клиент его
знает. Виртуальная камера отодвинута, угол увеличен до 78°, дальность
кадра — до 14 блоков. Лимиты на число моделей и частоту кадров
сохранены. Видео по-прежнему строится на клиенте из уже загруженного мира.

Приложение «Камера» на главном экране и во вложениях MAX снимает
игровой мир. Кадр сохраняется в `screenshots` без HUD и предметов в
руках. Из предпросмотра выбирается чат MAX, а при съёмке из чата сразу
предлагается подтвердить отправку туда. Используется существующий
протокол фотографий MAX.

Сборка 26.3 и тест передачи фотографий через локальный HTTP relay
прошли. В клиенте 26.3 проверены видеозвонок с Emotecraft, кадр с
блоками и мобами, сохранение снимка, предпросмотр с кнопкой отправки
в MAX и кодирование снятого PNG для передачи. Отправка снимка из
игрового клиента в рабочий MAX не выполнялась. Выпущены обычная и
авторская редакции только для 26.3.

## 2.2.42 — 8 декабря 2026 — видеозвонки и селфи для Fabric 26.3

В режиме от первого лица телефон рисуется в левой руке при звонке,
в том числе с открытым чатом Minecraft. F7 открывает интерфейс звонка
даже после переключения на другой предмет. Модель левого предмета и
повторная модель телефона скрываются при отрисовке руки. Содержимое
обеих рук сохраняется.

Если собеседник прогружен, камера использует клиентскую сцену.
Для дальнего звонка MAX пересылает ограниченные по размеру независимые
состояния 3D-сцены по запросу второго участника. Камера и модели
интерполируются между обновлениями. Блоки, мобы, экипировка, осадки
и частицы пара передаются как данные для отрисовки. Для дальних
звонков с новым форматом оба игрока обновляются до 2.2.42.

В приложении «Камера» телефон виден в левой руке. Селфи использует
ракурс видеозвонка, а сохранённое фото совпадает с пропорциями
видоискателя. Иконка MAX использует оформление текущего стиля телефона.

В OpenGL проверены звонок в руке и в чате, сохранение тотема в слоте,
интерфейс по F7 и отрисовка дальней 3D-сцены с тестовым ответом MAX.
Проверены переключение камеры и сохранение селфи 3:4. Задержка между
двумя игроками через интернет и воспроизведение Emotecraft в дальней
сцене отдельно не проверялись.

### 2.2.43 — 8 декабря 2026

Кадрирование на OpenGL применяется при выводе видоискателя и при
сохранении фото. Модель телефона из рук игрока убрана из селфи,
чтобы она не закрывала игрока. Формат дальней 3D-сцены совместим
с 2.2.42.

## 2.2.43 — 9 декабря 2026 — камера, хват телефона и затяжка

Камера копирует весь GPU-кадр. Видоискатель и снимок используют одинаковое
кадрирование по центру без изменения пропорций. Селфи использует позицию камеры
видеозвонка. Левая рука отображается вместе с корпусом телефона. Для устройств
восстановлена поза затяжки из 2.2.40.

Для 26.3 прошли Gradle build и живой клиентский сценарий на встроенном Vulkan
(NVIDIA). Проверены экран во время звонка и чата, сохранение тотема в слоте,
F7, обе стороны камеры, портретный PNG 3:4 и активация затяжки. Дальний кадр
воссоздавался из тестового ответа с блоками, сущностями и дождём. Реальный
звонок между двумя машинами и совместимость Emotecraft в этом сценарии
не проверялись.

Сборка из публичного репозитория не требует Fox Mobile. Для локальной
сборки с этим компонентом можно передать путь к разрешённому для использования
пакету через `-PfoxMobileJar=/path/to/bundle.jar`.

## 2.2.44 — 12 декабря 2026 — видеозвонки для Fabric 26.3

Кнопка «В руку», Esc и назначенная клавиша звонка сворачивают интерфейс
во время разговора. Та же клавиша открывает его снова. В звонках MAX
между двумя клиентами 2.2.44 каждый участник управляет своей камерой
отдельно, в том числе после начала аудиозвонка. Для предыдущих клиентов
сохранены общий режим видео и формат сцены v4.

Ближняя камера сглаживает положение и поворот по клиентским данным.
Дальняя сцена использует общий отсчёт координат и интерполирует камеру
и движение между обновлениями. Формат v5 сохраняет предметы в рамках
и дисплеях, компоненты модели и окраски предметов, ориентацию спящего
игрока и положение крыльев элитр. Телефон в левой руке виден на селфи,
в звонке и от третьего лица. Длинные ники масштабируются по ширине
экрана. Железный слиток с именем «Phone» открывает стационарный телефон.

Прошёл Gradle build для 26.3. В клиенте на Vulkan проверены оба формата
дальней сцены, модели и данные окраски в тестовых рамках и дисплеях,
состояния сна и элитр, движение и Emotecraft, сворачивание через Esc
и независимое состояние камер на тестовых сигналах. В собранной
Author Edition на Vulkan проверены основная камера, селфи 3:4 и
телефон в режиме F5. Задержка при звонке через интернет между двумя
клиентами и оформление конкретной подушки на сервере отдельно не
проверялись.

## 2.2.45 — 12 декабря 2026 — позы и действия в видеозвонках Fabric 26.3

Камера элитр смещается вперёд и в сторону от модели. Ближнее
сглаживание учитывает движение игрока. Формат дальней сцены v6
передаёт цвет подушек, позу сидения, используемый предмет и время его
использования, затяжку и последнее событие взмаха. Для клиентов с
предыдущими форматами сохранены v4 и v5. В кадре левая рука
освобождается от телефона для двуручного действия или действия левой рукой.

Прошли сборка 26.3 и проверка в тестовом клиенте на Vulkan с
восстановлением сцены из данных протокола. Проверены цвет подушки,
поза сидения, состояние натянутого лука, взмах, затяжка, положение
объектива при пяти углах наклона на элитрах и совместимость v4/v5.
Звонок через интернет и поведение в тесных местах при полёте
отдельно не проверялись.

## 2.2.46 — 12 декабря 2026 — телефон в руке и Mi 9T Pro для Fabric 26.3

F6 поднимает телефон в левой руке. Стрелки выбирают пункт, Enter
открывает его, Backspace возвращает назад или убирает телефон.
Инвентарь и выбранный слот сохраняются. Участники звонка MAX
передают выбранную модель и цвет телефона при соединении. При
отсутствии этих данных в ближнем кадре используется видимый предмет
собеседника, в остальных случаях используется обычный смартфон.

Mi 9T Pro появляется у железного слитка с именем «Mi 9T Pro» или
«Xiaomi Mi 9T Pro». В меню «Прошивка» можно сменить оформление
интерфейса и цвет корпуса. Модуль фронтальной камеры выдвигается
слева от экрана при селфи и включённой фронтальной камере в звонке.

В тестовом клиенте на Vulkan проверены бинды, сохранение слота,
пять вариантов оформления, модель в левой руке и в F5, а также
рендер ближней и дальней сцены на тестовых данных звонка.
В собранной Author Edition прошла проверка основной камеры,
селфи 3:4 и отображения телефона в F5. Звонок через интернет
между двумя клиентами отдельно не проверялся.

## 2.2.47 — 12 декабря 2026 — лаунчер в руке и поза для наблюдателей на Fabric 26.3

F6 поднимает телефон с обоями, значками и размещением приложений из
его лаунчера. Enter запускает выбранное приложение через обычный
интерфейс. Если настроен PIN, телефон запоминает разблокировку до
убирания. F8 складывает и раскрывает Duo, Flip и Fold. F7 открывает
обычный экран звонка. Модели получили скругления и детали корпуса,
хват опущен к нижней кромке, пропорции видеокадра сохраняются.

В пределах одного мира и комнаты реле клиенты Vaporworks показывают
в левой руке другого игрока его модель, цвет и состояние фронтальной
камеры или складного корпуса. Обновления идут через существующие
события комнаты. Инвентарь при этом не меняется.

Сборка 26.3 и тест реле прошли. В тестовом клиенте и на собранной
Author Edition с Vulkan проверены запуск MAX из лаунчера, F8, загрузка
трёх раскрытых моделей и применение состояния другого игрока к позе
и модели наблюдателя. Для проверки наблюдателя использован тестовый
игрок и событие реле. Сквозная проверка двумя клиентами на рабочем
сервере, LAN-хост и сборка 1.21.11 не проверялись.

## 2.2.48 — 12 декабря 2026 — приложения на модели телефона и видеозвонок

На Fabric 26.3 приложения из поднятого телефона рисуются на его 3D-экране.
F7 переносит открытое приложение в большой GUI и обратно. F8 меняет
состояние шарнира отдельно от перехода между режимами. Исправлена
ориентация текстур значков. Модель опущена до ладони, закреплена у левой
кромки и видна в меню паузы. У Pro-моделей скруглена геометрия корпуса.
У Mi 9T Pro выдвижной модуль показывается и в большом интерфейсе.

Видеозвонок получает кадр в пропорциях вертикального дисплея. На широком
раскрытом экране пропорции сохраняются с полями. Ближняя камера
удерживает смещение относительно игрока и сглаживает поворот, а переход
с дальней сцены ждёт устойчивой доступности ближнего игрока. При
обнаружении полёта камера и модель используют позу элитр.

Прошли сборка 26.3 и тестовые запуски на Vulkan, включая собранную Author
Edition. Проверены настройки на 3D-телефоне, перенос того же экземпляра
приложения через F7, шарнир F8, видимость при Escape с левой основной
рукой и восстановление тестовой дальней сцены. Просмотрен скриншот
сложенного Duo с опущенным корпусом. Плавность реального звонка между
двумя разными сборками и запуск 1.21.11 отдельно не проверялись.

## 2.2.50 — iPhone Duo и номера кастомных телефонов

В Fabric 26.3 у кастомных телефонов справа показываются контакты выбранного
телефонного сервиса. Слева набирается номер VaperWorks или Fox Mobile.
В Fabric 1.21.11 кастомные телефоны используют прежние добавочные номера.

Общие модели iPhone Duo получили новые пропорции корпуса и видимый шарнир.
В интерфейсе 26.3 ширина раскрытого устройства учитывается при размещении
телефона и кнопки складывания. В тестовом клиенте 26.3 на Vulkan проверены
набор номера VaperWorks, список контактов и раскрытие Duo в узком окне.
Сквозной звонок по номеру Fox Mobile и запуск 1.21.11 этой версии не проверялись.

## 2.2.51 — геометрия телефонов и аватары MAX

У корпусов, чехлов и раскрытых складных моделей скруглены углы сетки.
Углы экрана в руке согласованы с корпусом. Сложенный Galaxy Z Flip опущен
к ладони. Авторская упаковка 26.3 сохраняет геометрию и определения
телефонов из текущей сборки поверх старого комплекта ресурсов.

Интерфейс в руке использует шрифт телефона, а имя собеседника сохраняет
шрифт Minecraft. Оба слоя лица на аватаре MAX обрезаются по кругу.

Прошли сборка Fabric 26.3 и проверка публичного JAR. На Vulkan в тестовом
мире просмотрены все 14 смартфонов в руке, три раскрытых складных
устройства и аватар на экране тестового звонка MAX. Запуск 1.21.11 и
звонок между двумя клиентами в этой версии не проверялись.

## 2.2.52 — раскрытый Galaxy Z Flip и кнопки MAX

В режиме «В руку» Galaxy Z Flip сразу раскрыт. F8 сохраняет управление
шарниром у Duo и Z Fold. Кнопки входящего и активного звонка MAX берут
значки из ресурсов мода.

Сборка Fabric 26.3 и аудит публичного JAR прошли. На Vulkan в тестовом
мире проверены раскрытый Flip до и после F8, остальные складные модели
и значки на экранах входящего и активного аудиозвонка MAX.

## 2.2.53 — интерфейс в руке и новые приложения

В Fabric 26.3 экран телефона в руке показывает виджеты и приложения с
навигацией стрелками, выделением выбранного элемента и подтверждением Enter.
В магазине доступны Twitch, Kick, «Птичка», «Три в ряд» и «Шарики».
NeftGames использует встроенную иконку. Упаковка Author Edition дополняет
старый персональный каталог записями из текущего JAR, включая iPhone Duo.

Прошли сборка Fabric 26.3, аудит публичного JAR и автоматические проверки
правил игр. В тестовом клиенте на Vulkan проверены виджеты, фокус настроек,
открытие трёх игр и маршрутизация Twitch и Kick. Воспроизведение трансляций
и версия 1.21.11 не проверялись.

## 2.2.54 — корпус Duo и списки в руке

В сложенном iPhone Duo задняя панель убрана внутрь контура передней, а
шарнир встроен между половинами. Обе версии модели стали тоньше, а камера
внешнего экрана перенесена в центр. Геометрия моделей и чехла общая для
обеих целей сборки.

В Fabric 26.3 списки в приложениях ограничены размерами дисплея телефона.
Прошли сборка и проверки игр. В Author Edition на Vulkan без внешнего
ресурс-пака проверены сложенный и раскрытый по F8 Duo, каталог всех 14
смартфонов, навигация в руке и иконка NeftGames. Запуск 1.21.11 не проверялся.

## 2.2.55 — форма и шарнир iPhone Duo

По фотографиям и размерам Apple обновлены общие модели сложенного и
раскрытого Duo, включая чехол. На внешнем экране шарнир слева, фронтальная
камера справа. Модель ближе к пропорциям 84,1 × 117,8 мм в сложенном виде
и 164,6 × 117,8 мм в раскрытом. В Fabric 26.3 у цельного внутреннего
экрана виден тонкий центральный сгиб, а положение руки подогнано к корпусу.

Прошли сборка Fabric 26.3, проверки игр и аудит текстур JAR. В реальном
клиенте Author Edition на Vulkan без внешнего ресурспака проверены вид
в руке, раскрытие по F8 и оба состояния Duo. 1.21.11 не запускалась.

## Клавиатурная навигация телефона в руке

В Fabric 26.3 Tab и Shift+Tab обходят элементы текущего экрана. Стрелки
перемещают выделение между строками, а Enter открывает выбранный пункт.
Shift+F10 на главном экране открывает меню виджетов и обоев. В браузере
Ctrl+Tab возвращает фокус с веб-страницы на элементы телефона.

Автоматический прогон на клиенте
`gradle -PminecraftTarget=26.3 -Prenderer=phone-menu -PphoneMenuCheck verifyProduction`.
Прогон создаёт отдельный творческий тестовый мир.
Результат записывается в `build/client-26.3/run-phone-menu/verification.txt`.

## 2.2.59 — отдельная сборка CurseForge для Fabric 26.3

`gradle -PminecraftTarget=26.3 -PcurseforgeRelease build` использует отдельный
каталог `build/curseforge-26.3`. Из этого варианта исключены движки Chromium
и DOOM, их вложенные архивы и запускающий их код. Соответствующие приложения
скрыты в магазине и на главном экране. Это требуемое отличие дистрибутива;
обычная сборка сохраняет эти функции. Цель 1.21.11 не изменялась и не собиралась.

В варианте CurseForge MAX требует отдельного согласия в настройках телефона.
Старый relay.properties не даёт согласия; новый relay-curseforge.properties
хранит только enabled. Основной и резервный адреса встроены в код.
Автоматическая проверка обновлений выключена, доступна ссылка на CurseForge.
Описание передаваемых данных добавлено в оба README и интерфейс согласия.

Выполнены сборка и все задачи check: 65 892 проверки client-only, 702 проверки
игр, правила карточных игр и 500 партий ботов, проверки импорта IWAD и состояний
эффектов. Отдельный checkCurseForgeDistribution проверил маркер дистрибутива,
согласие по умолчанию, изоляцию старого конфига, фиксированные адреса и выключенную
проверку обновлений. Аудиты tools/audit_public_jar.py и
 tools/audit_curseforge_jar.py прошли. Проверка нового JAR в игровом клиенте,
звонок между клиентами и Vulkan в этой итерации не запускались.

## TurboMobile 2.2.60 для Fabric 26.3

В интерфейсе мода и веб-панели MAX отображается имя TurboMobile. Ключи
сохранений, идентификаторы предметов, модов и ресурсов сохраняют совместимость.
3D-редактор открывается отдельным экраном и использует геометрию выбранной модели.
ПКМ вращает, средняя кнопка сдвигает, колесо задаёт зум. У складных моделей есть
оба состояния корпуса. Дизайны сохраняются отдельно для каждой конфигурации.
На корпусе размещаются до семи аксессуаров. Положение можно выставить по сетке
или по центру грани. Наклейки бывают плоскими, смоляными и голографическими
с мерцающими блёстками. Брелок качается на шнурке и крепится к корпусу.
Попсокет раскрывается и складывается на задней крышке.

Настенный телефон показывает кадр с позиции крепления. Формат кадра следует
пропорциям дисплея. Прицел на стекле открывает кнопки съёмки, таймера и света.
Записи владельца сохраняются локально в AVI/MJPEG, 10 кадров/с, до 60 секунд,
без звука. Другие клиенты строят видоискатель из загруженного игрового мира.
Каждый клиент рисует один настенный видоискатель, отдавая приоритет собственной
съёмке. Для сетевых игр, идей и синхронизации нужен общий обновлённый MAX.

Для игрового прогона используется
`gradle -PminecraftTarget=26.3 -PpublicRelease -Prenderer=turbomobile -PphoneMenuCheck build verifyProduction`.
Журнал проверки и снимки интерфейса сохраняются в
`build/client-26.3/run-turbomobile`. Сетевой режим этого сценария запускается
с Java-свойствами `vaporworks.verify.phoneServer` и `vaporworks.verify.phoneRelay`.
Для него нужны два тестовых клиента `TurboOwner` и `TurboViewer` с отдельными
папками игры, локальное реле и тестовый сервер Fabric-совместимой версии 26.3.
Сценарий использует каменный блок в `0 72 0` и игроков на уровне `71` перед
его северной гранью. Блок в `0 72 -5` служит поверхностью для фонарика.
Стандартный тестовый адрес MAX — `http://127.0.0.1:18789/api`.

## TurboMobile 2.2.62 для Fabric 26.3

3D-редактор использует геометрию, текстуры и цвет корпуса и чехла из модели
телефона. ЛКМ на свободном месте и ПКМ вращают модель, СКМ сдвигает её.
Прокручиваемый каталог показывает название и объёмное превью аксессуара.
Кадр оставляет место для установленного шнурка. Раскладки сложенного и
раскрытого телефона сохраняются отдельно. Дисплей закрыт для всех креплений.
Загрузка старого дизайна исключает наклейки на стекле и сохраняет разрешённые
позиции из того же файла или сетевого события.

Шнурок реагирует на ускорение, поворот, шаги, прыжок и приземление.
В обоих хватах рука и телефон смещаются вместе, когда длинный шнурок
приближается к краю кадра. Запас рассчитывается с учётом точки крепления
и проекции от первого лица. В приложении камеры есть отдельные режимы «Фото» и
«Видео», широкая кнопка съёмки и клавиша «Пробел». Настенная камера сохраняет
живой видоискатель. При наведении владелец видит широкую кнопку съёмки и может
нажать переназначаемую клавишу R. Другие игроки видят кадр, таймер и состояние
записи. На обеих камерах надпись кнопки меняется на «Стоп» во время записи.

Публичный JAR запущен через `gradle -PminecraftTarget=26.3 -PpublicRelease
-Prenderer=turbomobile-262-final -PphoneMenuCheck build verifyProduction`.
Пройдены 87 состояний меню, обход 468 элементов управления в обе стороны
и 59 строк списков. В игре проверены размещение и выравнивание
аксессуаров, запрет крепления на дисплей, оба хвата телефона, съёмка с руки
и со стены, видоискатель, таймер, фонарик и снятие телефона при удалении блока.
Видео с обеих камер декодированы FFmpeg. В 71 кадре проверки движения кристалл
виден в обоих хватах, с запасом не менее 100 пикселей до нижней границы
при разрешении 949 × 1023. Снимки и `turbomobile-keychain.mp4` сохранены
в `build/client-26.3/run-turbomobile-262-final/verification-frames`.

На локальном сервере 26.3 два клиента подтвердили синхронизацию пяти
видов аксессуаров, настенного видоискателя, фонарика и настроек значков Tab.
Также пройдены 35 тестов реле и синтаксическая проверка `relay/web/app.js`.

Собраны и проверены публичный и CurseForge JAR для 26.3. В обоих вариантах
пройдены 65 892 проверки client-only, 2 123 проверки игр и лаунчера, 500
партий карточных ботов и проверки импорта IWAD и состояний эффектов.
Проверки архивов и аудиты `tools/audit_public_jar.py` и
`tools/audit_curseforge_jar.py` пройдены. В этой итерации использовался Fabric
26.3 со стандартным рендером. Цель 1.21.11 и дополнительные рендереры
в этом прогоне не запускались.

## TurboMobile 2.2.63 для Fabric 26.3

F9 подбрасывает телефон. На F10 телефон вращается между пальцами и выпадает
при срыве трюка. Второе нажатие в зелёной зоне позволяет поймать телефон или
остановить вращение. У трюков отдельные уровни, которые повышают скорость и
расширяют окно успеха. Прогресс сохраняется для профиля Minecraft на клиенте
и виден в настройках телефона. Анимация трюков локальная. При промахе в мире
появляется обычный предмет, который виден другим игрокам.

На Fabric 26.3 скруглённые детали всех 14 моделей и чехлов собираются в
непрерывные поверхности с общими текстурами и цветами предмета. В редакторе
увеличено разрешение просмотра модели. Прокручиваемый каталог содержит 18
наклеек, 6 брелков и 5 попсокетов. Для брелков и попсокетов доступны 11 цветов
и исходный цвет модели. При наведении видна форма выбранного аксессуара.
Красное превью показывает, что крепление пересечётся с уже установленным.
Проверка действует также при перетаскивании и выравнивании. Сохранённые дизайны
продолжают загружаться. Для показа новых форм и цветов другим игрокам нужны
актуальная сборка клиента и обновлённый MAX. Старые клиенты видят базовые формы.

Обычная сборка запущена через `gradle -PminecraftTarget=26.3 -PpublicRelease
-Prenderer=turbomobile-263-final -PphoneMenuCheck build verifyProduction`.
На Fabric 26.3 со стандартным рендером проверены 88 состояний меню, 469
элементов управления в обе стороны, 60 строк списков, геометрия всех 14 моделей
и 29 аксессуаров. В игре проверены обе анимации трюков, своевременная ловля,
падение предмета, отдельный прогресс навыков, окраска, размещение, блокировка
пересечений и креплений на стекле, вращение модели, зум, складывание и физика
брелка при ходьбе, беге, прыжке и приземлении. Проверены фото, видео, фонарик
и снятие телефона со стены при удалении блока. FFmpeg полностью декодировал обе
записи AVI. Снимки и `turbomobile-keychain.mp4` лежат в
`build/client-26.3/run-turbomobile-263-final/verification-frames`.

Два клиента на локальном сервере подтвердили передачу новых форм пяти типов
аксессуаров и цветов брелка и попсокета через подписанные события MAX. Также
проверены настенная камера, фонарик и независимые настройки значков Tab.
Пройдены 35 тестов реле и синтаксическая проверка `relay/web/app.js`.

Обычный и CurseForge JAR прошли 65 892 проверки client-only, 2 123 проверки
игр и лаунчера, 500 партий карточных ботов, проверки импорта IWAD и состояний
эффектов. Проверены целостность архивов, публичные ресурсы и ограничения
дистрибутива CurseForge. Цель 1.21.11 и дополнительные рендереры в этом
прогоне не запускались.

## TurboMobile 2.2.64 для Fabric 26.3

В метаданных клиента и авторской сборки указан FlashTurbo2021. Публичный
`downloads/TurboMobile-Author-26.3.zip` меняет корпус Тамагочи и две иконки.
Локальная авторская сборка включает это оформление и персональные ресурсы.
Проверены целостность архивов, авторство в обоих JAR, совпадение игровых
классов и включение текстур ресурспака в авторский JAR.

Неоновый курьер получил объёмную трассу и касания для старта, свайпы для
смены полосы, прыжка и подката. Матчи по одинаковому маршруту используют
новую генерацию трассы, поэтому для сравнения результатов нужна версия 2.2.64
у обоих участников. Полёт стрижа сразу открывается в одиночном режиме.
Лабиринт 3D загружается по сохранённому ID «Шариков». Перетаскивание наклоняет
поле или вращает камеру. Шарики катятся по инерции и сталкиваются с бортами,
препятствиями и друг с другом.
«Три в ряд» удалена с лаунчера и из магазина. У Тамагочи появился корпус с
тремя рабочими кнопками. Добавлены отдельные иконки игр, Twitch и Kick.

Публичный `build` прошёл 65 892 проверки client-only, 2 131 проверку игр и
лаунчера и 500 партий карточных ботов. Реальный клиент Fabric 26.3 со
стандартным рендером загрузил ZIP и применил его текстуру. В игровом прогоне
прошли 85 экранов, 457 элементов управления в обе стороны и 59 строк списков.
Проверены старт курьера, оба боковых свайпа, прыжок и подкат, вращение и наклон
лабиринта, взмах стрижа, кормление кнопкой корпуса, а также сценарии камеры,
оформления телефона, трюков и физики брелка. Этот же сценарий пройден с
установленным авторским JAR и встроенным оформлением, без внешнего ZIP.
Жесты проверялись через события указателя Minecraft. Физический сенсорный
экран, онлайн-заезд между двумя клиентами, 1.21.11 и дополнительные рендереры
в этом прогоне не проверялись.

## TurboMobile 2.2.65 для Fabric 26.3

F9 подбрасывает телефон вверх над той же рукой. Кисть опускается перед
броском, а при ловле движется вместе с телефоном. Повторное нажатие в зелёной
зоне позволяет поймать телефон. При промахе он падает как игровой предмет.
Подброс и вращение между пальцами используют отдельные навыки.

В каталоге 35 аксессуаров. В арбузной серии появились виниловый ломтик,
эскимо, объёмный стикер из смолы, голографическая наклейка с блёстками и два
перекрашиваемых брелка на шнурке в виде арбузного блока и дольки. Наклейки
имеют предпросмотр своей формы и крепятся на свободном месте корпуса.

Публичный `build` прошёл 65 892 проверки client-only, 2 131 проверку игр и
лаунчера и 500 партий карточных ботов. Публичный и авторский JAR прошли
игровой прогон со стандартным рендером Fabric 26.3. Проверены 85 экранов,
размещение и перемещение аксессуаров, свободное вращение модели, запрет
наклеивания на стекло и поверх других креплений, движение подвесов при беге
и прыжке, ловля с первого лица и падение при промахе с третьего лица.
Проверены целостность JAR, авторство FlashTurbo2021, совпадение игровых
классов и встроенное оформление авторской версии.

На локальном сервере Minecraft 26.3 второй клиент получил через MAX все
шесть арбузных дизайнов, длину шнурков, окраску и положение аксессуаров.
Также прошли проверка видоискателя на стене, фонарика и значков в Tab,
а также 35 тестов реле.

## TurboMobile 2.2.66 для Fabric 26.3

ПКМ поднимает телефон из выбранного слота или второй руки. Повторный ПКМ
открывает выбранное приложение в руке, Shift+ПКМ открывает полный интерфейс.
При смене предмета поднятый телефон и его приложение закрываются.

Брелки арбузного блока и ломтика используют модели и текстуры предметов
Minecraft в мире, каталоге и предпросмотре размещения. У них перекрашивается
шнурок. Удары, взмахи и складывание добавляют импульс раскачивания. В руке
и в редакторе корпус переключается между готовыми сложенной и раскрытой
моделями, а инерция шнурка рассчитывается на всём движении. Брелки переносятся
в другую форму телефона, если у неё ещё нет сохранённого дизайна.

В «Неоновом курьере» доступны одиночный заезд и сравнение результатов с другом.
В «Тамагочи» уход выполняется кнопками корпуса, отдельно доступен совместный
уход. Старые сохранения питомца читаются с сохранением прогресса.

Публичный `build` прошёл 65 892 проверки client-only, 2 131 проверку игр и
лаунчера и 500 партий карточных ботов. Игровой прогон стандартного Fabric 26.3
прошёл 85 состояний меню. Проверены обе руки, смена слота, открытие «Часов»
из лаунчера, сложенный и раскрытый Duo с обоими брелками и реакция подвесов
на взмах. Просмотрены снимки предпросмотра в редакторе и модели в руке.
Проверки 1.21.11 для этого изменения не запускались.

## TurboMobile 2.2.67 для Fabric 26.3

Одиночная 3D-аркада «Шаровой залп» открывается из прежней ячейки игры с
шарами. Перетаскивание двигает прицел, отпускание запускает шар. Линия
прицела показывает рикошеты от боковых бортов. Золотые цели взрывают
соседние шары. На каждую волну выдаётся ограниченный запас. Режим вращения
и перетаскивание правой кнопкой поворачивают арену. Игра работает офлайн.

Публичный `build` прошёл 65 892 проверки client-only, 2 143 проверки игр и
лаунчера и 500 партий карточных ботов. Проверены рикошет, промах, исчерпание
запаса, пауза и переход на новую волну. На стандартном Fabric 26.3 прошли
85 состояний меню, включая поворот поля, прицеливание, запуск по отпусканию
кнопки и цепной взрыв. Просмотрены снимки поворота поля и взрыва.

Авторский JAR прошёл те же 85 состояний меню в изолированной сети с одним
loopback-интерфейсом. Подтверждены запуск и взрывы без интернета, авторство
FlashTurbo2021, встроенное оформление и совпадение игровых классов с
публичным JAR. Два клиента на локальном сервере подтвердили передачу
шести арбузных дизайнов, окрашенного попсокета, камеры на стене, фонарика
и независимых настроек значков в Tab. Прошли 35 тестов реле. Сборка и тесты
1.21.11 для этого изменения не запускались.

30 декабря 2026 года на [nefthelp.ru](https://nefthelp.ru/#downloads)
опубликованы обычный и авторский JAR для Fabric 26.3, авторский ресурспак
FlashTurbo2021 и [заметки о выпуске](https://nefthelp.ru/vaperworks.html#release-2-2-67)
со скриншотом игры. Все четыре файла скачаны по HTTPS. Их SHA-256 совпали
с локальными файлами. Обновлены название в каталоге и лента обновлений,
в которой сохранены предыдущие выпуски.

Код `UpdateFeed` из опубликованного JAR получил 2.2.67 по HTTPS и при
разборе ленты выбрал ссылку для каждой редакции 26.3. Для 1.21.11 лента
по-прежнему возвращает предыдущий выпуск. На сайте проверены загрузка
каталога в Chrome и ссылки на оба JAR и ZIP с главной и страницы мода.
Резервная копия страниц и каталога хранится на сервере в
`/var/backups/turbomobile-2.2.67.sy1PNs`.

## TurboMobile 2.2.68 для Fabric 26.3

Арбузные наклейки используют модели `minecraft:melon` и
`minecraft:melon_slice` из игры. Ломтик доступен в виниле, смоле и с
голографическими блёстками. Плоский блок занимает прежний ID арбузного
эскимо, поэтому сохранённые позиции и повороты загружаются с новой моделью.
Та же геометрия используется в каталоге, предпросмотре и на телефоне.

Публичный `build` и оба игровых прогона `verifyProduction -PphoneMenuCheck`
успешны на Fabric 26.3. В каждой редакции пройдено 85 состояний меню,
включая постановку арбузных наклеек и отказ при наложении. Просмотрены
снимки каталога, предпросмотра, корпуса в редакторе и телефона в руке.
Реле, сторонние рендереры и 1.21.11 для этого выпуска не тестировались.

На сайте опубликованы обычная и авторская сборки. Обе скачаны и сверены
с игровыми артефактами. Реальный запрос `UpdateFeed` по HTTPS выбрал
2.2.68 для Fabric 26.3. Для 1.21.11 лента сохранила выпуск 2.2.35.
Резервная копия страниц и ленты хранится в
`/var/backups/turbomobile-2.2.68.rQAMy6`.

## TurboMobile 2.2.69 для Fabric 26.3

Корпус, внутреннее стекло и хват раскрытого Galaxy Z Flip используют
одинаковое положение шарнира при удержании и вращении. При поднятом
телефоне F8 переключает внутренний и внешний дисплеи.

Фонарик проверяет видимость освещённых граней блоков. Яркость плавно
затухает от центра луча, включая углы съёмки, где раньше появлялись
полосы из пропущенных рядов блоков.

Приложения раскрываются из иконки в сетке или доке и сворачиваются
обратно в неё. F9 подбрасывает телефон с кувырком и даёт короткое окно
для поимки. Удержание F10 продолжает вращение между пальцами. При
отпускании телефон возвращается в руку. Подбрасывание и короткое
вращение ведут отдельный опыт.

В «Неоновом курьере» можно приземляться на крыши фургонов и прыгать с
них. «Морской бой» позволяет расставить и повернуть корабли. В сетевой
игре оба клиента подтверждают свой флот, после чего сервер разрешает
выстрелы. Для приглашений с прежних клиентов доступна автоматическая
расстановка. Шахматы используют новые фигуры, обозначения клеток и
подсветку хода. «Косынка» показывает конфетти после победы.

В обе сборки с сайта входит согласованный с автором пакет Fox Mobile
1.3.25. В обычной сборке проверено открытие интерфейса с Simple Voice
Chat. В авторской без Simple Voice Chat проверено сообщение о зависимости.
В поставке Fox Mobile отсутствует архив среды выполнения локального
оператора Linux. Для его запуска нужен отдельно настроенный Python с
`cryptography`. Сквозной звонок Fox и передача звука не проверялись.
Предложения из приложения «Идеи» видны в одноимённой вкладке панели
управления после входа администратора.

Сборка прошла 65 892 проверки client-only, 2 146 проверок игр и 500
карточных партий. Обычная редакция прошла 85 состояний меню на OpenGL,
авторская прошла те же состояния на Vulkan. Просмотрены снимки Flip в
обычном хвате, при вращении и после переключения дисплея. Яркость
фонарика измерена на стене и на полу под пологим углом. Оба клиента
на локальном сервере подтвердили передачу камеры, фонарика, шести
арбузных дизайнов, попсокета и настроек Tab. В «Морском бое» оба
расставили свой флот и получили результат первого выстрела. Оба клиента
завершили этот сценарий успешно, тестовый процесс сервера вышел за
отведённые 15 секунд при сохранении мира после выхода игроков.

Прошли 37 тестов реле на локальном и серверном стендах. После
развёртывания проверены вкладка «Идеи» и требование авторизации для её
API. Резервная копия кода и базы реле сохранена в
`/var/backups/turbomobile-relay-2.2.69.ClQ4vE`. Сборка и игровые
проверки 1.21.11 для этого выпуска не запускались.

30 декабря 2026 года обе сборки и снимки Flip и фонарика опубликованы
на [nefthelp.ru](https://nefthelp.ru/vaperworks.html#release). SHA-256
скачанных файлов совпали с файлами публикации. Проверены ссылки на
обе редакции с главной и страницы мода. Клиентский `UpdateFeed` по
HTTPS получил 2.2.69 для 26.3 и выбрал отдельную ссылку для каждой
редакции. Для 1.21.11 лента возвращает выпуск 2.2.35. Резервная копия
страниц и ленты хранится в `/var/backups/turbomobile-2.2.69.WG0txi`.

## TurboMobile 2.2.70 — Fabric 26.3

Mi 9T Pro задаёт масштаб предмета в хвате от третьего лица. Для
раскрытых корпусов ширина учитывается отдельно. Геометрия и материалы
обновлены у остальных телефонов, вэйпов, портативных компьютеров,
бумбоксов, аккумуляторов и других моделей устройств. Габариты и
расположение камер сверены с данными производителей. Для Duo использованы
пропорции раскрытого корпуса Surface Duo 2 и сохранена пара круглых
камер из дизайна TurboMobile.

- [iPhone 18 Pro и Pro Max](https://www.apple.com/iphone-18-pro/specs/), [чертёж Pro Max](https://developer-mdn.apple.com/download/files/accessories/dimensional-drawings/iphone-18-pro-max.pdf#page=2), [iPhone 13](https://support.apple.com/en-us/111872)
- [Galaxy Z Fold7](https://news.samsung.com/global/samsung-galaxy-z-fold7-raising-the-bar-for-smartphones), [Galaxy Z Flip6](https://images.samsung.com/is/content/samsung/assets/us/business/mobile/phones/galaxy-z-flip6/specs-pdf/B2B_Galaxy_Z_Flip6_Spec_Sheet.pdf#page=2), [Surface Duo 2](https://www.microsoft.com/content/dam/microsoft/final/en-ca/microsoft-product-and-services/surface/surface-duo/Ecoprofile_SurfaceDuo2.pdf#page=2)
- [Pixel 10](https://store.google.com/us/product/pixel_10_specs?hl=en-US), [OnePlus 15](https://www.oneplus.com/us/oneplus-15/specs), [Xiaomi 17 Ultra](https://www.mi.com/global/product/xiaomi-17-ultra/specs/), [Find X8 Ultra](https://www.oppo.com/cn/smartphones/series-find-x/find-x8-ultra/specs/), [Honor Magic7 Pro](https://www.honor.com/cn/phones/honor-magic7-pro/spec/), [Mi 9T Pro](https://www.mi.com/es/mi-9-t-pro/specs/)

Редактор использует графитовые панели и единый размер текста на кнопках.
Каталог включает 56 дизайнов, фильтры по типу и 16 образцов цвета.
Предпросмотр использует форму выбранного аксессуара. Координаты
сохранённых креплений пересчитываются по размерам нового корпуса.
F9 и F10 используют общие анимации и навыки у телефонов и вэйпов.
Удержание F10 продолжает вращение до отпускания клавиши.

Сборка прошла 65 892 проверки client-only, 2 146 проверок игр и 500
карточных партий. На OpenGL с Simple Voice Chat проверены 85 состояний
меню и 443 элемента управления. В игре проверены обе руки от третьего
лица для всех 14 телефонов и 207 моделей вэйпов. Проверены габариты
ноутбуков и планшетов, подписи и расположение кнопок при ширине GUI
320 пикселей, выбор и окраска аксессуаров, камеры и крепления Duo в
обоих положениях, движение брелков, подброс с промахом и непрерывное
вращение. Снимки редактора и F5 просмотрены. Выпуск собран для 26.3.

Авторский JAR прошёл тот же набор из 85 состояний меню на Vulkan.
Обычный JAR с отдельно включённым авторским ZIP прошёл 85 состояний
на OpenGL. Проверка подтвердила, что корпус Тамагочи загрузился из ZIP.
В локальной сессии из двух клиентов отдельно проверена передача пяти
арбузных дизайнов, окрашенных холо-стикера и попсокета, изображения со
стены, фонарика и значка Tab. Оба клиента также расставили корабли и
получили результат первого выстрела. Серверный процесс после выхода
клиентов остановлен тестовым скриптом после тайм-аута сохранения мира.

30 декабря 2026 года обе сборки, отдельный авторский ресурспак и
снимки из игры опубликованы на [nefthelp.ru](https://nefthelp.ru/vaperworks.html#release).
SHA-256 скачанных файлов совпали с файлами публикации. Клиентский
`UpdateFeed` получил версию 2.2.70 по HTTPS с отдельными ссылками для
обычной и авторской редакций. Резервная копия страниц и ленты хранится
в `/var/backups/turbomobile-2.2.70.Mqa5Gw`.

## TurboMobile 2.2.71 — Fabric 26.3

Корпуса, стекло, камеры и чехлы телефонов пересобраны из общих моделей.
В 3D-редакторе скруглённые панели рисуются цельными гранями. iPhone 18
Pro и Pro Max используют модели разных размеров. Сохранённые цвета
корпуса и чехла применяются независимо. Положение старых креплений
пересчитывается под новые корпуса. Масштаб в F5 откалиброван по Mi 9T
Pro с учётом ширины раскрытых моделей.

Duo приведён к собственным размерам. В раскрытых Duo, Flip и Fold
видны внешний экран и отдельные половины корпуса. В 3D-редакторе
они складываются на шарнире, увлекая прикреплённые брелки. Стекло
внутреннего и внешнего дисплеев блокирует размещение аксессуаров.
В руке F8 переключает модель и даёт импульс шнуркам брелков.

- [Чертёж iPhone 18 Pro](https://developer-rno.apple.com/download/files/accessories/dimensional-drawings/iphone-18-pro.pdf#page=2), [чертёж iPhone 18 Pro Max](https://developer-mdn.apple.com/download/files/accessories/dimensional-drawings/iphone-18-pro-max.pdf#page=2), [характеристики iPhone Duo](https://support.apple.com/en-us/148588)
- [Характеристики Galaxy Z Flip6](https://www.samsung.com/us/support/answer/ANS10003463/), [характеристики Galaxy Z Fold7](https://www.samsung.com/uk/business/smartphones/galaxy-z/galaxy-z-fold7-blue-shadow-512gb-sm-f966bdbceub/), [характеристики Mi 9T Pro](https://www.mi.com/uk/mi-9-t-pro/specs/)

На Fabric 26.3 прошли 65 892 проверки client-only, 2 146 проверок игр
и 500 карточных партий. Обычная сборка с Simple Voice Chat прошла 85
состояний меню на OpenGL, авторская сборка прошла 85 состояний на
Vulkan. Проверены модели в обеих руках, совпадение стекла с экраном,
раскрытие корпуса в 3D-редакторе, крепления и движение брелков. Снимки
каталога и сравнение F5 с Mi 9T Pro сделаны в игре. Проверка 1.21.11
в этом выпуске не запускалась.

Обычная сборка с отдельным авторским ZIP прошла 85 состояний меню на
OpenGL. Игра загрузила корпус Тамагочи из ZIP. На локальном сервере
оба клиента подтвердили передачу арбузных аксессуаров, окрашенных
холо-стикера и попсокета, изображения со стены, фонарика и значка Tab.
Оба клиента завершили первый ход в «Морском бое» после ручной
расстановки. После выхода клиентов тестовый сервер был остановлен по
тайм-ауту сохранения мира. Сквозной звонок и ввод с микрофона не
проверялись.

30 декабря 2026 года обычная и авторская сборки, ресурс-пак и снимки
опубликованы на [nefthelp.ru](https://nefthelp.ru/vaperworks.html#release).
SHA-256 скачанных файлов совпали с файлами публикации. Клиентский
`UpdateFeed` выбрал 2.2.71 для обеих редакций 26.3. Для 1.21.11 лента
возвращает 2.2.35. Резервная копия страниц и ленты хранится в
`/var/backups/turbomobile-2.2.71.x5pPsR`.

## TurboMobile 2.2.72 — Fabric 26.3

Добавлен квадратный арбузный телефон с текстурами арбузного блока Minecraft,
отдельным стеклом и чехлом-бампером. Экран подогнан под корпус в интерфейсе,
в руке и на стене. На реле расширен формат передачи его аксессуаров.

На Fabric 26.3 прошли 66 036 проверок client-only, 2 146 проверок игр и
500 карточных партий. По 85 состояний меню прошли обычная сборка на OpenGL,
авторская на Vulkan и обычная с отдельным авторским ZIP на OpenGL. Проверены
размеры модели в обеих руках, стекло и чехол, редактор, вид от третьего лица,
видоискатель на стене и фонарик. В локальном мире два клиента передали
вид арбузного телефона, семь аксессуаров, кадр камеры, фонарик и значок Tab.
Оба клиента завершили первый ход в «Морском бое». Тестовый сервер был остановлен
по тайм-ауту сохранения мира после проверок. Микрофон и 1.21.11 не проверялись.

30 декабря 2026 года обе сборки, ресурс-пак и снимки опубликованы на
[nefthelp.ru](https://nefthelp.ru/vaperworks.html#release). Скачанные файлы
совпали с файлами публикации. Клиентский `UpdateFeed` выбрал 2.2.72 для обеих
редакций 26.3 и 2.2.35 для 1.21.11. Резервная копия страниц и ленты хранится в
`/var/backups/turbomobile-2.2.72.oL5DpW`.

## TurboMobile 2.2.73 — Fabric 26.3

У арбузного телефона узкие боковины используют соответствующие участки
текстуры блока. Pixel 10 получил широкую панель камер с общим стеклом.
У OnePlus 15 скруглённый блок камер на песочном корпусе.
[Pixel 10](https://store.google.com/us/product/pixel_10?hl=en-US) ·
[OnePlus 15](https://www.oneplus.com/kz/15)

Nothing Phone (2) получил две выступающие камеры, детали под задним
стеклом и 11 отдельных белых полос Glyph, видимых в темноте. Корпус
собран под пропорции игры по снимкам устройства и превью 3D-модели.
Графитовый цвет можно перекрасить, чехол оставляет Glyph открытым.
[Nothing Phone (2)](https://checkout-eu.nothing.tech/pages/phone-2) ·
[3D-модель LagzDesign](https://sketchfab.com/3d-models/nothing-phone-2-99342aa3155143f5aed93dba6ed64d83)

Из веб-панели MAX убраны IP, идентификаторы игроков, просмотр переписок
с вложениями и студия дыма. SQLite и обмен сообщениями в игре сохранены.
36 тестов реле прошли на отдельных базах, включая проверки прав доступа
к панели и игровых личных сообщений.

На Fabric 26.3 прошли 66 180 проверок client-only, 2 146 проверок игр
и 500 карточных партий. По 85 состояний меню прошли обычная сборка на
OpenGL, авторская на Vulkan и обычная с отдельным авторским ZIP на OpenGL.
В игре проверены размеры моделей от третьего лица,
чехлы и окраска, поверхность для размещения аксессуаров и ночная
подсветка Nothing. Два локальных клиента передали модель Nothing,
аксессуары, кадр камеры, фонарик и значок Tab. Оба клиента завершили первый
ход в «Морском бое». Тестовый сервер остановлен по тайм-ауту сохранения
мира после выхода клиентов. Ввод с микрофона и сборка для 1.21.11 не
проверялись.

30 декабря 2026 года обычный и авторский JAR, ресурс-пак и снимки
опубликованы на [nefthelp.ru](https://nefthelp.ru/vaperworks.html#release).
SHA-256 скачанных файлов совпали с файлами публикации. Клиентский
`UpdateFeed` выбрал 2.2.73 для обеих редакций 26.3. Для 1.21.11 лента
возвращает 2.2.35. Резервная копия страниц и ленты хранится в
`/var/backups/turbomobile-2.2.73.bRDZQK`.

## TurboMobile 2.2.74 — Fabric 26.3

В 3D-редакторе появился каталог с обеими сторонами 16 телефонов и
предпросмотр с рукой и скином игрока. При вращении модели уменьшается
разрешение предпросмотра, после остановки оно восстанавливается. «По
центру» выравнивает выбранную сторону, сдвиг и масштаб. Складной арбузный
попсокет крепится на крышку, цвет мякоти настраивается.

Обновлены материалы корпусов, заднее стекло и свет Glyph у Nothing Phone
(2), рамка арбузного телефона, фронтальная камера Duo, вырез iPhone 13
и стыки складных моделей. F8 складывает телефон в руке. Фонарик меняет
позу в F5 и светит от светодиода. В творческом режиме телефон можно
взять из наковальни. В авторских ресурсах исправлен атлас моделей сосудов.

В приложениях на 3D-экране убрано ограничение частоты обновления, Escape
возвращает управление камерой. Селфи-камеры в видеозвонках сглаживают
повороты. MAX принимает фото, голосовые, двухсекундные кружки из игры и
видео из галереи до 60 секунд. Реле хранит обычные видеовложения 30
дней и проверяет доступ по получателю чата. В панели собраны идеи со всех
серверов. Автор идеи видит ответы в телефоне и может продолжить обсуждение.
«Тамагочи» теперь одиночный. Добавлена оригинальная иконка Floppy Bird,
обновлены названия Bubble Pop и City Runner.

На 26.3 прошли 66 180 проверок client-only, 2 146 проверок игр,
500 карточных партий и 37 тестов реле. В игре прошли по 85 состояний
меню в обычном JAR на OpenGL, авторском JAR на Vulkan и обычном JAR
с авторским ZIP, Sodium 0.9.2 и Iris 1.11.7 без шейдеров. Проверены
попсокет, освещение, раскладушки, каталог, камера и выдача из наковальни.
Два клиента завершили проверки звонка и обмена всеми четырьмя видами
вложений. Для записи и воспроизведения звука использован тестовый PCM.
После выхода клиентов тестовый сервер был остановлен по тайм-ауту
сохранения мира. Сборка для 1.21.11 не запускалась.

31 декабря 2026 года опубликованы обычный и авторский JAR, ресурс-пак
и снимки. SHA-256 всех скачанных файлов совпали с файлами публикации.
Запрос из клиентского `UpdateFeed` выбрал 2.2.74 для обеих редакций 26.3
и 2.2.35 для 1.21.11. Резервные копии сайта и реле хранятся в
`/var/backups/turbomobile-2.2.74.jo1k6B` и
`/var/backups/turbomobile-video.oZ5gNo`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

На публичном прокси лимит для видеозапросов поднят до 900 000 байт.
Тест на выпущенном клиентском транспорте передал подписанный запрос
852 501 байт через оба действующих HTTPS-адреса MAX. Старый резервный
адрес, встроенный в 2.2.74, возвращает другой TLS-сертификат.
Для прокси создана копия `/var/backups/turbomobile-caddy.d55Kq7`.

## TurboMobile 2.2.75 — Fabric 26.3

На раскрытых Galaxy Fold и Duo одновременно видны две страницы рабочего
стола, по четыре колонки на каждой половине. Значки и виджеты сохраняют
расположение при складывании. Телефон возвращается к последней выбранной
странице. На квадратном экране арбузофона шесть колонок. Обе раскладки
доступны в меню и на 3D-экране телефона в руке.

В Play Маркете появились вкладки «Все», «Игры», «Медиа» и «Сервисы».
Позиция прокрутки запоминается для каждой вкладки. Открытие, установка и
удаление приложений доступны из отфильтрованного списка.

Сборка 26.3 прошла 66 180 проверок client-only, 2 146 проверок игр и
раскладки, а также 500 карточных партий с ботами. Игровая проверка
открывает приложения с обеих половин Fold, проверяет сохранённые места
после складывания, шесть колонок арбузофона и установку игры из категории.
Пройдено по 85 состояний меню в обычном JAR на OpenGL, авторском JAR
на Vulkan и обычном JAR с авторским ZIP, Sodium 0.9.2 и Iris 1.11.7
без шейдеров.

31 декабря 2026 года опубликованы оба JAR, ресурс-пак и снимки интерфейса.
SHA-256 проверены через HTTPS на сервере публикации. Из внешней сети
проверены ссылки загрузки, страницы и снимки. Клиентский `UpdateFeed`
получил 2.2.75, а разбор списка обновлений подтвердил выбор нужного JAR
для обеих редакций 26.3. Резервная копия сайта находится в
`/var/backups/turbomobile-2.2.75.goRhEO`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.76 — Fabric 26.3

На раскрытых Fold и Duo, а также на арбузофоне в нижней панели четыре
закреплённых ярлыка слева и четыре места для недавних справа. Порядок
использования сохраняется в настройках телефона. Свободные позиции
занимают случайные ярлыки установленных приложений. Подборка сохраняет
порядок между открытиями, закреплённые приложения исключены из правой
части панели.

Недавние приложения открываются нажатием в меню или стрелками и Enter
на экране в руке. Анимация начинается от выбранного ярлыка и при нажатии
«Домой» возвращается к его новой позиции. Закрытые Fold и Duo показывают
обычную четырёхместную панель.

Сборка 26.3 прошла 66 180 проверок client-only, 2 146 проверок игр и
раскладки, а также 500 карточных партий с ботами.

В Minecraft проверены случайные ярлыки при пустой истории, порядок после
повторного открытия приложений, навигация в руке и начало анимации с
нужного значка. Пройдено по 85 состояний меню в обычном JAR на OpenGL,
авторском JAR на Vulkan и обычном JAR с авторским ZIP, Sodium 0.9.2
и Iris 1.11.7 без выбранного шейдерпака.

31 декабря 2026 года опубликованы оба JAR, ресурс-пак и два снимка
панели. SHA-256 всех файлов совпали при загрузке по HTTPS на сервере.
Из внешней сети проверены ссылки на загрузки, обе страницы и снимки.
Клиентский `UpdateFeed` получил 2.2.76, а разбор списка обновлений
подтвердил выбор сборки для обеих редакций 26.3. Резервная копия сайта
хранится в `/var/backups/turbomobile-2.2.76.jeMybX`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.77 — Fabric 26.3

Для 21 приложения обновлены цветные и одноцветные иконки. Лаунчер,
недавние приложения и Play Маркет используют один набор. City Runner
и Тамагочи в авторской редакции и ресурс-паке получили отдельные цвета.
Текстуры для 26.3 генерирует `tools/draw_phone_launcher_icons.py`.

3D-редактор стикеров, брелков и попсокетов перенесён из настроек на
домашний экран. На телефоне в руке его можно выбрать стрелками и
открыть через Enter. Кнопка «Готово» возвращает на домашний экран
или к телефону в руке и восстанавливает захват курсора в игре.

Сборка 26.3 прошла 66 180 проверок client-only, 2 146 проверок игр и
раскладки, а также 500 карточных партий с ботами.

В Minecraft проверены открытие 3D-редактора с домашнего экрана,
навигация до него в руке, возврат к игре и позиция редактора среди
недавних приложений. Пройдено по 85 состояний меню в обычном JAR на
OpenGL, авторском JAR на Vulkan и обычном JAR с авторским ZIP, Sodium
0.9.2 и Iris 1.11.7 без выбранного шейдерпака.

31 декабря 2026 года опубликованы оба JAR, ресурс-пак, обзор новых
иконок и снимок лаунчера. SHA-256 всех опубликованных файлов совпали
при загрузке по HTTPS на сервере. Из внешней сети проверены ссылки на
загрузки, страницы и изображения. Клиентский `UpdateFeed` получил 2.2.77,
а разбор списка обновлений подтвердил выбор обоих выпусков 26.3.
Резервная копия сайта хранится в `/var/backups/turbomobile-2.2.77.VMofIu`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.78 — Fabric 26.3

В режиме телефона в руке курсор остаётся захваченным. Стрелки выбирают
пункты, Enter активирует их, Esc возвращает к лаунчеру. Tab переключает
фокус между полем и кнопками. В 3D-редакторе стрелки двигают прицел,
Shift со стрелками вращает модель, Ctrl со стрелками сдвигает её.
Обои, музыка, рингтоны и IWAD загружаются по пути с экрана телефона.
Ссылка на скачивание обновления копируется в буфер обмена.

Fold, Flip и Duo используют общие крепления. Раскладка хранит положение
каждого аксессуара для двух положений корпуса. Изменения цвета, длины
шнурка и удаление применяются к обеим раскладкам. Для старых сохранений
общая раскладка собирается из записей сложенного, раскрытого корпуса
и чехла в пределах семи креплений на телефон.

У фонарика более широкое пятно с плавным спадом света к краю и по
дальности. На тестовой стене в 11 блоках прибавка зелёного канала в
центре снизилась со 113 до 20 уровней из 255. Перерисованы 21 цветная
и 21 одноцветная иконка. У City Runner и Тамагочи есть отдельные
цветовые варианты для авторской версии и ресурс-пака.

Сборка для Fabric 26.3 прошла `build` и проверки `checkClientOnly`
(66 180), `checkOriginalPhoneGames` (2 146) и `checkOriginalPhoneCards`
(500 партий с ботами). В Minecraft пройдены 85 состояний меню и 61
строка списка в трёх конфигурациях с Fox Mobile. Обычная сборка на
OpenGL прошла 460 проверок элементов управления, авторская на Vulkan
прошла 457, а обычная с авторским ресурс-паком, Sodium 0.9.2 и Iris
1.11.7 прошла 459. Для Iris использовался режим без шейдерпака.
Проверка приложения в руке сверяет захват мыши в Minecraft и в SDL.
Стрелками проверены часы и игры, Tab и Enter позволили выбрать
локальный файл, а переходы в Fox Mobile и экраны 3D-редактора сохранили
захват. `checkCurseForgeDistribution` прошла отдельно. Во встроенном
Chrome проверены закрытие диалога, отмена выбора файла и дальнейшая
навигация стрелками на локальной странице.
Проверку дополнительного режима CEF блокирует ошибка запуска дочернего
процесса Chromium в тестовом окружении. Ошибка воспроизводится в 2.2.77.
Резервная копия сайта хранится в `/var/backups/turbomobile-2.2.78.LH04qU`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.79 — Fabric 26.3

Приложения на телефоне в руке передают Minecraft настроенные клавиши
ходьбы, прыжка, приседания и бега. Мышь остаётся захваченной и поворачивает
взгляд. Для навигации по телефону используются стрелки, Enter и Tab.
Лаунчер плавно перелистывает страницу при переходе за край ряда ярлыков.
Модель в руке сохраняет размер при поднятии телефона. С игровых полей
убрана общая рамка фокуса. Клетки и кнопки по-прежнему подсвечиваются.

У фонарика плавнее спад на близком полу и увеличен радиус пятна.
Позиции вершин вычисляются относительно камеры, чтобы сохранять зазор
над блоками на больших координатах. Подсветка попадает в кадры основной
камеры и селфи. Светодиод виден на корпусе от третьего лица.

На отдельном плоском сервере Minecraft 26.3 проверены ночные кадры
со светом и без него у спавна и при X 164 000. В выбранной области кадра
доля пикселей с прибавкой зелёного канала более 8 из 255 выросла с
29,7% до 53,9% в обеих точках. Сборка прошла `build`, включая
66 180 проверок client-only, 2 146 проверок игр и лаунчера и
500 карточных партий с ботами.

Игровые проверки охватили ходьбу и поворот взгляда в камере и Floppy
Bird, приоритет переназначенной клавиши движения, захват мыши, анимацию
страниц в обе стороны, луч в кадрах камеры и светодиод от F5. Пройдено
по 85 состояний меню. Обычный JAR на OpenGL прошёл 464 проверки элементов
управления, авторский JAR на Vulkan прошёл 466, обычный JAR с авторским
ресурс-паком, Sodium 0.9.2 и Iris 1.11.7 прошёл 457. Iris проверялся без
активного шейдерпака. Отдельно прошла `checkCurseForgeDistribution`.

1 января 2027 года опубликованы обычный и авторский JAR, ресурс-пак
и два тестовых кадра. SHA-256 файлов совпали при загрузке по HTTPS
на сервере. Из внешней сети проверены ссылки, а клиентский `UpdateFeed`
получил 2.2.79 для 26.3. Резервная копия страниц и списка обновлений
хранится в `/var/backups/turbomobile-2.2.79.zOYtGG`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.80 — Fabric 26.3

Масштаб телефона от первого лица увеличен примерно на 19%.
Корпус и экран используют один масштаб в поднятом и опущенном положении.
На игровых кадрах проверены правая и левая руки, раскрытые Duo и Flip
и размер телефона от третьего лица. Нижний ряд ярлыков виден при хвате.

Прошли сборка `build` и проверка `checkCurseForgeDistribution`.
В Minecraft проверено по 85 состояний меню на обычной сборке с OpenGL,
авторской сборке с Vulkan и обычной сборке с авторским ресурс-паком,
Sodium и Iris без активного шейдерпака.

Обычная и авторская сборки, ресурс-пак и игровой кадр опубликованы на
сайте. Проверены контрольные суммы файлов по HTTPS и получение 2.2.80
через `UpdateFeed` для 26.3. Резервная копия страниц и списка обновлений
хранится в `/var/backups/turbomobile-2.2.80.MyStn9`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.81 — Fabric 26.4 и 26.4.1

Один JAR 2.2.81 поддерживает обе версии Minecraft. Gradle принимает
`-PminecraftTarget=26.4` и `-PminecraftTarget=26.4.1` и подбирает
Fabric API для каждой версии. Для сборки и запуска нужен Java 25.
Мод использует Fabric Loader 0.20.1 или новее. Для звонков MAX
используется Simple Voice Chat 2.6.28 под соответствующую версию игры.
Встроенный Fox Mobile доступен в выпуске для 26.3. Для 26.4 и 26.4.1
требуется совместимая сборка этого дополнения.

Адаптеры отрисовки и ввода переключаются при сборке. Экран в руке,
камера, 3D-редактор и экран видеозвонка используют новый API Minecraft.
Модели, текстуры и логика телефона используют общие исходники.

Обычный JAR проверен в Minecraft 26.4 и 26.4.1 на Vulkan. Авторский
JAR проверен на 26.4 с Vulkan, а обычный JAR с авторским ресурс-паком
проверен на 26.4.1 с OpenGL. В каждой конфигурации пройдено по 85
состояний меню. Проверки включали ходьбу и управление телефоном в руке,
съёмку фото и видео в руке и со стены, фонарик в кадре камеры, подсветку
Glyph у выброшенного телефона, аксессуары, мини-игры и наковальню.
Сборки Fabric 26.3, 26.4 и 26.4.1 прошли `build` с 66 180 проверками
клиента, 2 146 проверками игр и лаунчера и 500 карточными партиями.
Аудит обычного JAR учитывает псевдонимы текстур в атласе. В игре
пиксели арбузного корпуса совпали с текстурами ванильного блока.

На выделенном сервере 26.4.1 два клиента проверили подключение в одну
группу Simple Voice Chat, видеозвонок рядом и на расстоянии и завершение
вызова кнопкой на телефоне в руке. Фотография, голосовое и кружок были
доставлены через локальный MAX. Для записи звука тест использовал
синтетический вход PCM. В отдельном прогоне записанный в игре AVI
отправлен через MAX и воспроизведён на втором клиенте.

1 января 2027 года обычная и авторская сборки и ресурс-пак опубликованы
на сайте. Контрольные суммы файлов совпали при загрузке по HTTPS на
сервере, ссылки доступны из внешней сети. `UpdateFeed` выбирает 2.2.81
для обеих новых версий Minecraft и сохраняет список выпусков для 26.3.
Резервная копия страниц и списка обновлений хранится в
`/var/backups/turbomobile-2.2.81.XbSI1n`.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.82 — Fox Mobile в сборках для 26.x

Обычная и авторская сборки включают Fox Mobile 1.7.9 YukiiNoTenshi.
Сборка для 26.3 использует исходные вызовы Minecraft, а сборка для 26.4
и 26.4.1 адаптирует отрисовку, ввод, аватары и конструкторы звука под
новый API. Для открытия Fox Mobile требуется Simple Voice Chat 2.6.28
под версию Minecraft. При его отсутствии телефон загружается и ярлык
показывает подсказку. В меню «Система звонков» указана версия Fox Mobile.

Исходники 26.x используют пакет `flashturbo.turbomobile`. Старый идентификатор
мода и ресурсных паков `vaporworks` по-прежнему используется сохранениями.
Для 1.21.11 Gradle подготавливает общие исходники в прежнем пакете. На этой
версии проверены подготовка исходников и тесты VisualState и импорта WAD.

Обычные JAR запущены на Minecraft 26.3 с OpenGL и на 26.4 и 26.4.1 с Vulkan.
На каждой версии пройдено 85 состояний меню. Проверки в игре открыли
номеронабиратель и контакты Fox Mobile с клавиатуры и проверили захват мыши
при открытии из телефона в руке. На 26.3 отдельно проверено поведение без
Simple Voice Chat. Аудит всех JAR подтвердил наличие вложенного Fox Mobile
1.7.9, его лицензию и диапазон версий Minecraft. Тестовые миры проверяют
локальное открытие приложения. Внешние службы и звонок Fox Mobile между
двумя игроками остаются за пределами этих прогонов.
[Страница выпуска](https://nefthelp.ru/vaperworks.html#release)

## TurboMobile 2.2.83 — руки от первого лица

TurboMobile отрисовывает руку с телефоном и корпус одним проходом. В проходе
First-person Model скрываются дублирующие руки и телефон локального игрока.
Модель тела продолжает отрисовываться. Пока TurboMobile управляет руками,
Punchy! временно уступает ему анимацию, а Hold My Items может отрисовать
предмет в свободной руке. Обычный вид от третьего лица использует мировой
рендер телефона. F8 и F9 передаются TurboMobile, когда доступны раскладывание
и подброс. Назначения клавиш в настройках модов сохраняются.

First-person Model 2.8.0, Punchy! 3.3a, Hold My Items 6.0.2 и зависимость
Not Enough Animations 1.12.8 запущены вместе на 26.3 с OpenGL и на 26.4 и
26.4.1 с Vulkan. Проверены опущенный и поднятый телефон, основная и вторая
рука, взгляд вниз, карта в свободной руке, переключение слота, раскладывание
через F8, подброс через F9 и удержание трюка через F10. На каждой версии
пройдено 85 состояний меню. На 26.3 тот же сценарий пройден на обычной
сборке без модов на руки и на авторской сборке с этими модами, Sodium 0.9.2
и Iris 1.11.7 без активного шейдерпака. Проверены целостность JAR и
ресурс-паков и наличие Fox Mobile 1.7.9 в обеих редакциях мода.
