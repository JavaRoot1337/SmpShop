SmpShop 2.0.2 - Escrow & Folia Hardening (Paper & Folia)

[+] Added SQLite migration v12 (transactions.escrowed) so rollbacks refund buyer balances only after payment escrow.
[+] Captured BalGui inventory contents before shutdown entity-scheduler fallback on Folia.
[+] Fixed shop removal lock release ordering in InteractList, TradeSess field visibility across region threads, and HookHub volatile TgBot visibility.
[+] Switched HttpCli.close() to shutdownNow(), silenced stale-generation Telegram poll warnings, and added ListGui icon fallback.
[/] Replaced long dashes with standard hyphens across messages.yml and all markdown documentation.
[+] Added JUnit tests for SQLite migrations, balance idempotency, transaction escrow rollback, shop reservations, Discord webhook validation, and color formatting.
[+] ver - 1.21 - 26.3 (Paper / Folia, Java 21+)
