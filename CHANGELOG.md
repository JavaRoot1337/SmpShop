SmpShop 2.1.0 - Server Shop, HikariCP & Economy Hooks (Paper & Folia)

[+] Added server shop GUI (/shop, /shop <category>) with categories.yml, custom items, pagination, quantity picker, and sell-all actions.
[+] Added SafeMenu anti-dupe GUI engine (blocks shift-click, number keys, swap offhand, drag, click spam, and clears cursor on quit/kick/death).
[+] Migrated Db to HikariCP with SQLite WAL pooling and optional MySQL support plus schema migration v13 (srv_shop_logs, srv_shop_limits, srv_shop_prices).
[+] Added isolated economy hooks for Vault, PlayerPoints, and ore balance fallback with graceful handling when no economy plugin is installed.
[+] Added dynamic demand/supply pricing with min/max bounds, arbitrage guard, periodic base-price recovery, and DB persistence.
[+] Added thread-safe daily and global item limits with automatic day rollover, lore counters, smpshop.bypass.limits, and /shop resetlimits.
[+] Added PlaceholderAPI expansion (%smpshop_spent%, %smpshop_earned%, %smpshop_top_item%), trade ActionBar alerts, sounds, and NumFmt formatting.
[+] ver - 1.21 - 26.3 (Paper / Folia, Java 21+)
