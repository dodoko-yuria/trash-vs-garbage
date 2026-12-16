# Blue Archive RU
Независимая ветка локализации Trash Vs Garbage. Global Android, клиент 1.96.484093.
Текущий этап: инструментарий 0.1.0-dev; не установочный русификатор.

## Запуск (Node.js 22+)
```sh
node --test
node tools/fetch-inputs.mjs .work
node tools/cli.mjs sync .work/english .work/russian .work/catalog.json
node tools/cli.mjs review .work/english .work/catalog.json LocalizeError .work/review.json
# После редакторской проверки конкретной строки:
node tools/cli.mjs approve .work/english .work/catalog.json LocalizeError ID .work/translation.txt
node tools/cli.mjs build .work/english .work/catalog.json .work/output
python3 tools/package.py .work/output .work/blue-archive-ru-0.1.0-dev.zip
```
Заменить ID на фактический ключ. translation.txt содержит утверждённый русский текст UTF-8. Каталог можно хранить отдельно от .work при необходимости редакторской работы. Загрузчик не перезаписывает существующие файлы; для нового получения использовать новый каталог.

Поддерживаются только проверенные стабильные схемы: LocalizeError (key/en) и CharacterDialogBattlePass (составной ID/localize_en). Донорские строки — кандидаты, не подтверждённые переводы. При изменении исходника статус stale, старый перевод сохранён; удалённые записи остаются в retired. Сюжетные порядковые ключи не импортируются до отдельной проверки. Валидатор контролирует распространённые теги и плейсхолдеры, не является полным парсером синтаксиса игры.

sources.json фиксирует точные коммиты. Внешний экспорт заявляет ревизию 1811, но совпадение с локальной ревизией ресурсов не доказано. Пакет preview содержит только утверждённые строки с SHA-256 исходника и манифестом, не является готовым форматом Morphe/ExcelDB. Никаких APK, баз данных или экспортов оригинальных строк в Git. Автоматическая публикация отключена; workflow только ручной и только для тестов. До установочного релиза требуется проверка прав на перевод и совместимости Android.

## Источники
- https://github.com/arisu-archive/bluearchive-data — внешний экспорт игровых таблиц.
- https://github.com/Cermuxanon/MSBATranslator — словари-кандидаты и референс составных идентификаторов. В репозитории есть MIT LICENSE для ПО; это не подтверждает права на распространение оригинальных игровых текстов или всех производных материалов.
Права на игру принадлежат правообладателям Blue Archive.
