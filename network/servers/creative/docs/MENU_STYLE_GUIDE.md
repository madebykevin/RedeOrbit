# Rede Orbit menu guide

Use this guide for future menus built with Dialog Engine and CustomMenus.

## Choose the right system

- Use Dialog Engine Drawn for visual overview screens that do not need arbitrary text entry. Example: the SMP wallet balance screen at `plugins/DialogEngine/drawn/orbit/wallet/dialog.yml`.
- Use Dialog Engine's regular YAML dialogs when players must type values, receive validation, or confirm a transaction. Example: transfer and transfer confirmation in `plugins/DialogEngine/dialogs/orbit/wallet.yml`.
- Keep text-entry flows in native Dialog Engine YAML when Drawn controls cannot collect the required values. Avoid adding an extra overview screen before a short form unless requested.
- Use CustomMenus for inventory-style menus whose slots, items, rows, and actions need in-game editing.
- Do not force text-entry flows into Drawn if its controls cannot capture the required values. Keep the working input and confirmation behavior.

## Orbit visual language

- Main accent: purple `#B273FF`.
- Background/surface: Minecraft inventory gray `#C6C6C6` where the menu system supports it.
- Currency accents: Lumens `#FFD166`, Éter `#B273FF`, Essências `#38D9A9`.
- Use short Portuguese titles, bold uppercase section headings, concise helper text, and consistent spacing.
- Preserve each existing menu title and its configured colors. For new menus, choose a distinct MiniMessage gradient that fits that menu's theme; do not apply one network-wide gradient to every title.
- Keep actions clear: one primary action and one return/cancel action. Avoid duplicate close or cancel buttons.
- For transfers or purchases, validate inputs and show a separate confirmation with recipient, currency, and amount before executing.

## Dialog Engine details

- Keep text returned by PlaceholderAPI plain. Drawn currently shows MiniMessage markup returned inside placeholders literally; use static YAML labels/styles for formatting.
- Wallet Drawn pack is sent on join through `plugins/DialogEngine/config.yml` (`pack.send: true`). Preserve required-pack behavior unless owner changes that policy.
- Reload dialog files with `/de reload`; then open the actual command and check the rendered screen and server log.
- Dialog Engine Drawn files are under `plugins/DialogEngine/drawn/<namespace>/<menu>/dialog.yml`; regular dialogs are under `plugins/DialogEngine/dialogs/<namespace>/`.
- Preserve command names, aliases, permissions, placeholders, and existing actions when restyling a menu.

## Before calling a menu done

1. Check the existing menu, its sample/schema, commands, permissions, and actions.
2. Make the smallest visual change that keeps the workflow intact.
3. Reload and open the menu in Minecraft; verify layout, text, buttons, input validation, and confirmation flow.
4. Record any feature the menu engine cannot render rather than silently changing the workflow.
