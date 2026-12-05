# OrbitSMP + CustomMenus

OrbitSMP connects to CustomMenus through its public `CustomMenusAPI`, loaded from Bukkit's services manager. OrbitSMP owns validation and persistence; registered callbacks invoke the owning module, which repeats permission, world, cooldown, balance, and state checks before changing data.

## Menus currently provisioned

- `orbit_smp_home`: SMP home menu. Created only when absent; existing layout is preserved.
- `smp_clans`: clan action panel. Created only when absent; backend checks still govern create, invites, base, bank, and leaving.
- `smp_homes`: personal homes. Listing items are rendered from the authenticated player's stored homes. Left-click teleports through the normal safe-home checks. Right-click starts a typed delete confirmation. `Criar Home` uses CustomMenus chat input and the same checks as `/sethome`.
- `smp_kits`: kit selector. Left-click claims through the persistent kit-order flow; right-click opens the kit preview.
- `smp_k_<id>`: per-kit read-only preview; real kit contents are rendered dynamically. Existing menus are not overwritten.

The current market CustomMenus screens are generated for a player's active flow and are not yet editable as shared templates. `/ah` still uses its previous fixed-price interface; a distinct bid-based auction menu is not implemented in this integration phase. Clan member/role management, home rename/icon controls, and full dynamic kit cooldown states also remain outstanding.

## Registered CustomMenus API identifiers

- Actions: `orbit.smp.open`, `orbit.smp.clan`, `orbit.smp.clan.input`, `orbit.smp.home`, `orbit.smp.home.create`, `orbit.smp.home.delete`, `orbit.smp.home.input`, `orbit.smp.kit`, `orbit.smp.kit.preview`, `orbit.smp.kit.preview-item`, `orbit.smp.kit.back`, plus the existing `orbit.market` and `orbit.market.input` actions.
- Placeholders: `{smp_balance}`, `{smp_currency}`, `{smp_souls}`, `{smp_kills}`, `{smp_deaths}`, `{smp_streak}`, `{smp_clan_name}`, `{smp_clan_tag}`, `{smp_clan_role}`, `{smp_clan_members}`, `{smp_clan_bank}`, `{smp_homes_used}`, and `{smp_homes_limit}`. Values refresh asynchronously; a value can briefly display `-` before its first refresh.
- Dynamic item renderer: registered through `registerDynamicItem`; renderer identity follows the item's `CUSTOM` action when its slot is moved in the editor.

## Customizing

Use `/menus edit <id>` to edit a provisioned menu. Move an item with the editor; keep its `CUSTOM` action when changing the slot so its operation remains attached. Names, lore, title, and material are editable. Avoid replacing a dynamic entry's `CUSTOM` action: its stable identifier connects it to live SMP data.

Home item payloads are numeric indices (`orbit.smp.home|0` through `orbit.smp.home|44`); preview payloads are kit IDs and item indices. These payloads are data bindings, not slot numbers.

## Commands and manual checks

- `/smpmenu`: open SMP home menu.
- `/market` or `/mercado`: market; `/market vender` begins an ad; `/market anuncios`, `/market meus`, `/market historico`, `/market resgatar` manage market data.
- `/ah`, `/leilao`, `/auctionhouse`: existing auction-house behavior.
- `/clan` or `/cla`: clan panel; existing subcommands remain available.
- `/homes` or `/casas`: homes manager; `/sethome <nome>`, `/home <nome>`, `/delhome <nome>` remain available.
- `/kits`: kit selector; `/kit <nome>`, `/kit preview <nome>`, and `/kit claim` remain available.

Manual checks: edit a title and move a button, restart and confirm edits persist; open homes with zero and multiple entries; create, teleport to, and confirm deletion of a home; create/join a clan and verify bank/base permission failures; open kit preview, claim once, retry during cooldown, and attempt claim without permission; attempt market purchase with low balance and two simultaneous buyers; test all commands in a configured SMP world and outside it.
