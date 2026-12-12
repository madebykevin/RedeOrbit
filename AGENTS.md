# Orbit project agent instructions

## NETWORK SERVER BASELINE

- Every newly created backend server must include the shared baseline plugins: `OrbitAdmin`, `WorldEdit`, `WorldGuard`, `SkinsRestorer`, `TAB`, voice chat, and `UnlimitedNameTags`.
- Keep the baseline synchronized through `network/separar-plugins.ps1`; mode-specific plugins remain restricted to their owning server.
- New minigames must use the shared waiting-room flow: players wait in the configured waiting world while the queue fills, then move into a free arena instance.

## TEXT ENCODING AND PLAYER-FACING MESSAGE QUALITY — MANDATORY

- Store source code, configuration, menus, documentation, and other authored text in valid UTF-8. Java compilation must explicitly use UTF-8.
- When creating or changing a plugin, review every new or modified player-facing message in source, configuration, menus, item names/lore, chat, action bar, boss bars, titles, holograms, and Adventure components.
- Use clear Brazilian Portuguese for player-facing text unless the product intentionally uses another language or a proper name. Preserve Orbit terminology and existing voice.
- Never leave mojibake or replacement characters such as U+FFFD in authored text. Do not perform blind global replacements: inspect context and repair only confirmed text corruption.
- Preserve technical identifiers, permissions, commands, URLs, namespaces, persisted keys, placeholders, and file references. Text cleanup must not change gameplay behavior or compatibility.
- Preserve MiniMessage/Adventure syntax, color codes, gradients, placeholders, click/hover events, and intentional line breaks. Validate the serializer used by the module; do not assume every string uses MiniMessage.
- After changing authored text, run .\tools\validate-text-integrity.ps1. Resolve every confirmed finding before considering the change complete.
- Build entry points must run the text validator before compiling. When practical, run the affected module's existing tests and syntax/resource validation. Report clearly when builds or in-server rendering were not exercised.
- For a new plugin, include it in the repository-wide validator automatically through the default repository scan; do not maintain a narrow list of plugin folders.
- Avoid altering binary assets, JARs, worlds, inventories, or player data during text audits unless explicitly requested.

### Standard workflow for plugin changes

1. Implement the requested feature.
2. Identify messages and resources added or modified.
3. Check UTF-8, Brazilian Portuguese, formatting tags, placeholders, and user-visible line breaks.
4. Run the repository text-integrity validator.
5. Run relevant existing tests and the affected build when requested and safe.
6. Report what passed and what remains unverified.

## ORBIT PARTY (GLOBAL NETWORK SYSTEM) — MANDATORY

- O Orbit Party é um sistema global por rede, e nunca deve ser dividido automaticamente por modo ou servidor.
- One Party per player (UUID) across the whole network, up to 4 members including the leader. Velocity (`orbit-party/velocity`) is the single source of truth; Paper modules (`orbit-party/paper`) only do local work (dialogs, HUD placeholders, teleport validation, queue entry) and must not duplicate global Party logic.
- Shared contracts live in `orbit-party/common` (`Protocol`). Do not copy them into other plugins.
- Parties must survive server transfers, reconnects and restarts, and must never be duplicated during a transfer. Never remove members because they changed mode.
- Game modes join the Party through the existing matchmaking only (`OrbitMatchmaking.joinGroup`, `OrbitTheBridge.joinGroupQueue`). Do not create a second queue system. A Party that fills a whole match plays a private casual match (no rewards or ranking); smaller groups stay on the same team.
- Never auto-teleport a player: every teleport, follow, gather or queue entry needs the player's consent or an explicit action, and must be validated (combat, region, safe location, never into running matches).
- New global behavior goes in the Velocity config (`plugins/orbitparty/config.properties`); there is no per-mode Party configuration.
- Every Party message, menu and command follows the text-quality rules above (Portuguese, UTF-8, Orbit purple identity) and keeps Portuguese plus English command names.
