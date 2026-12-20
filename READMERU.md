# SmpShop

Магазины игроков на сундуках и серверный магазин для Paper и Folia `1.21 - 26.3`.

## Совместимость

| Параметр | Значение |
| --- | --- |
| Ядро | Paper, Folia (`folia-supported: true` в `paper-plugin.yml`) |
| Minecraft | `1.21 - 26.3` |
| Java | `21+` |

## Сборка

```powershell
gradle clean check build
```

Итоговый JAR: `build/libs/SmpShop-2.1.0.jar`.

## Валюты

- **Сундучные магазины:** `DIAMOND_ORE` и `DEEPSLATE_DIAMOND_ORE` (единая валюта `АР`).
- **Серверный магазин (`/shop`):** `Vault`, `PlayerPoints` или баланс руды `ore` (`server-shop.economy`).

## Команды

| Команда | Действие | Право |
| --- | --- | --- |
| `/shop` | Открыть меню категорий | `smpshop.use` |
| `/shop <категория>` | Открыть категорию напрямую | `smpshop.use`, `smpshop.category.<id>` |
| `/shop resetlimits <игрок>` | Сбросить дневные лимиты игрока | `smpshop.use`, `smpshop.admin.resetlimits` |
| `/smpshop` или `/smpshop help` | Показать справку | `smpshop.use` |
| `/smpshop set <цена>` | Начать создание магазина по ПКМ | `smpshop.use` |
| `/smpshop balance` | Открыть меню баланса руды | `smpshop.use`, `smpshop.balance` |
| `/smpshop list [игрок]` | Открыть список магазинов | `smpshop.use`, `smpshop.admin.list` |
| `/smpshop delete` | Начать удаление своего магазина | `smpshop.use` |
| `/smpshop remove` | Начать удаление любого магазина | `smpshop.use`, `smpshop.admin.remove` |
| `/smpshop link tg` | Привязать Telegram | `smpshop.use`, `smpshop.link` |
| `/smpshop link ds webhook <url>` | Сохранить Discord webhook | `smpshop.use`, `smpshop.link` |
| `/smpshop reload` или `/shop reload` | Перезагрузить конфиги | `smpshop.use`, `smpshop.admin.reload` |

## Права

| Право | Назначение | По умолчанию |
| --- | --- | --- |
| `smpshop.use` | Доступ к `/shop` и `/smpshop` | всем |
| `smpshop.balance` | Открытие меню баланса руды | всем |
| `smpshop.link` | Привязка Telegram и Discord | всем |
| `smpshop.category.<id>` | Доступ к категории серверного магазина | всем |
| `smpshop.bypass.limits` | Обход дневных и глобальных лимитов | op |
| `smpshop.plus` | Повышенный лимит сундучных магазинов | op |
| `smpshop.admin.list` | Просмотр чужих магазинов | op |
| `smpshop.admin.remove` | Удаление любого магазина | op |
| `smpshop.admin.resetlimits` | Сброс лимитов игрока | op |
| `smpshop.admin.reload` | Перезагрузка конфигурации | op |

## Плейсхолдеры

При установленном `PlaceholderAPI`:
- `%smpshop_spent%` / `%smpshop_spent_short%` - потрачено в серверном магазине
- `%smpshop_earned%` / `%smpshop_earned_short%` - заработано в серверном магазине
- `%smpshop_top_item%` - самый частый товар игрока

## Конфигурация и хранение

Файлы в `plugins/SmpShop/`:
- `config.yml` - настройки сундуков, `storage` (SQLite WAL / MySQL через HikariCP), `server-shop` (экономика, динамические цены, лимиты, декор), звуки, уведомления, Telegram/Discord
- `categories.yml` - категории серверного магазина, кастомные предметы, мин/макс цены, дневные и глобальные лимиты
- `messages.yml` - сообщения, заголовки меню, шаблоны Telegram/Discord, названия предметов (цвета `&` и `&#FFFFFF`, плейсхолдеры `%var%`)
- `shops.db` / MySQL - сундуки (`shops`, `balances`, `transactions`, `item_recovery`, `notifications`, `social_links`, `link_codes`, `discord_webhooks`) и серверный магазин (`srv_shop_logs`, `srv_shop_limits`, `srv_shop_prices`)

## Документация

- [Подробное руководство](guideru.md) - сундучные магазины, серверный магазин, цены, лимиты, БД
- [Документация API](apiru.md) - Java API, события, контракт потоков
- [История изменений](CHANGELOG.md)

[English documentation](README.md)
