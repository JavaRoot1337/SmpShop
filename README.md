# SmpShop

Chest-based player shops and server shop for Paper and Folia `1.21 - 26.3`.

## Compatibility

| Parameter | Value |
| --- | --- |
| Core | Paper, Folia (`folia-supported: true` in `paper-plugin.yml`) |
| Minecraft | `1.21 - 26.3` |
| Java | `21+` |

## Build

```powershell
gradle clean check build
```

Output JAR: `build/libs/SmpShop-2.1.0.jar`.

## Currencies

- **Chest shops:** `DIAMOND_ORE` and `DEEPSLATE_DIAMOND_ORE` (combined as `АР`).
- **Server shop (`/shop`):** `Vault`, `PlayerPoints`, or `ore` balance (`server-shop.economy`).

## Commands

| Command | Action | Permission |
| --- | --- | --- |
| `/shop` | Open server shop categories | `smpshop.use` |
| `/shop <category>` | Open specific category directly | `smpshop.use`, `smpshop.category.<id>` |
| `/shop resetlimits <player>` | Reset player's daily limits | `smpshop.use`, `smpshop.admin.resetlimits` |
| `/smpshop` or `/smpshop help` | Show help | `smpshop.use` |
| `/smpshop set <price>` | Create chest shop on right-click | `smpshop.use` |
| `/smpshop balance` | Open ore balance menu | `smpshop.use`, `smpshop.balance` |
| `/smpshop list [player]` | Open shop list | `smpshop.use`, `smpshop.admin.list` |
| `/smpshop delete` | Remove your chest shop | `smpshop.use` |
| `/smpshop remove` | Remove any chest shop | `smpshop.use`, `smpshop.admin.remove` |
| `/smpshop link tg` | Link Telegram | `smpshop.use`, `smpshop.link` |
| `/smpshop link ds webhook <url>` | Save Discord webhook | `smpshop.use`, `smpshop.link` |
| `/smpshop reload` or `/shop reload` | Reload configs | `smpshop.use`, `smpshop.admin.reload` |

## Permissions

| Permission | Purpose | Default |
| --- | --- | --- |
| `smpshop.use` | Base `/shop` and `/smpshop` access | all |
| `smpshop.balance` | Open ore balance menu | all |
| `smpshop.link` | Link Telegram and Discord | all |
| `smpshop.category.<id>` | Access to server shop category | all |
| `smpshop.bypass.limits` | Bypass daily and global limits | op |
| `smpshop.plus` | Increased chest shop limit | op |
| `smpshop.admin.list` | View other players' chest shops | op |
| `smpshop.admin.remove` | Remove any chest shop | op |
| `smpshop.admin.resetlimits` | Reset player limits | op |
| `smpshop.admin.reload` | Reload configuration | op |

## Placeholders

Requires `PlaceholderAPI`:
- `%smpshop_spent%` / `%smpshop_spent_short%` - total spent in server shop
- `%smpshop_earned%` / `%smpshop_earned_short%` - total earned in server shop
- `%smpshop_top_item%` - most traded server shop item

## Configuration & storage

Files in `plugins/SmpShop/`:
- `config.yml` - chest shop bounds, `storage` (SQLite WAL / MySQL via HikariCP), `server-shop` (economy, dynamic prices, limits, decor), sounds, notifications, Telegram/Discord
- `categories.yml` - server shop categories, custom items, base/min/max prices, daily/global limits
- `messages.yml` - in-game messages, GUI labels, Telegram/Discord templates, item names (`&` and `&#FFFFFF`, `%var%`)
- `shops.db` / MySQL - chest shops (`shops`, `balances`, `transactions`, `item_recovery`, `notifications`, `social_links`, `link_codes`, `discord_webhooks`) and server shop (`srv_shop_logs`, `srv_shop_limits`, `srv_shop_prices`)

## Documentation

- [Usage guide](guide.md) - chest shops, server shop, dynamic prices, limits, storage
- [API guide](api.md) - Java API, events, threading contract
- [Changelog](CHANGELOG.md)

[Русская документация](READMERU.md)
