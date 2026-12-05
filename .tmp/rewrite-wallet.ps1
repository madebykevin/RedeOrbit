$ErrorActionPreference = 'Stop'
$file = 'E:\RedeOrbit\orbit-smp\src\net\redeorbit\smp\economy\WalletModule.java'
$text = [IO.File]::ReadAllText($file, [Text.Encoding]::UTF8)
$start = $text.IndexOf('    private void openTargets(')
$end = $text.IndexOf('    private void confirmTransfer(', $start)
if ($start -lt 0 -or $end -lt 0) { throw 'Could not locate transfer page methods.' }
$transfer = @'
    private void openTargets(Player player) {
        UUID id = plugin.accountId(player);
        if (id == null) return;
        selectedTargets.remove(player.getUniqueId());
        String page = transferPage(id);
        StringBuilder targets = new StringBuilder();
        int count = 0;
        for (Player candidate : Bukkit.getOnlinePlayers()) {
            if (candidate.equals(player) || !plugin.isSmpWorld(candidate.getWorld().getName())) continue;
            UUID targetId = plugin.accountId(candidate);
            if (targetId == null || targetId.equals(id)) continue;
            targets.append("<button class=\"mc-well target\" data-event=\"wallet_target\" data-target=\"").append(targetId).append("\"><span class=\"mc-slot\">").append(escape(candidate.getName().substring(0, 1).toUpperCase(Locale.ROOT))).append("</span><span>").append(escape(candidate.getName())).append("<small>Selecionar</small></span></button>");
            count++;
        }
        if (count == 0) targets.append("<div class=\"empty\">Nenhum outro jogador autenticado esta online no SMP.</div>");
        String body = "<div class=\"label\">Escolha quem vai receber.</div><div class=\"targets\">" + targets + "</div><button class=\"mc-btn secondary back\" data-event=\"wallet_back\">Voltar a carteira</button>";
        writeAndOpen(player, page, transferShell(body));
    }

    private void chooseTarget(Player player, String rawId) {
        UUID targetId;
        try { targetId = UUID.fromString(rawId); } catch (Exception ex) { plugin.tell(player, "<red>Destinatario invalido."); return; }
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !plugin.isSmpWorld(target.getWorld().getName()) || plugin.accountId(target) == null) {
            plugin.tell(player, "<red>Esse jogador saiu do SMP. Abra a transferencia novamente."); openTargets(player); return;
        }
        selectedTargets.put(player.getUniqueId(), targetId);
        String body = "<div class=\"label\">Transferir para <b>" + escape(target.getName()) + "</b></div>" +
                "<div class=\"label\">Lumens aceitam centavos; Eter e Essencias usam numeros inteiros.</div>" +
                "<form class=\"transfer-form\"><label>Moeda<select name=\"currency\"><option value=\"LUMENS\">Lumens</option><option value=\"ETHER\">Eter</option><option value=\"ESSENCE\">Essencias</option></select></label>" +
                "<label>Quantidade<input name=\"amount\" type=\"number\" value=\"1\" min=\"0.01\" max=\"1000000000\" step=\"0.01\"></label>" +
                "<div class=\"actions\"><button type=\"submit\" class=\"mc-btn primary\" data-event=\"wallet_confirm\">Confirmar</button><button type=\"button\" class=\"mc-btn secondary\" data-event=\"wallet_cancel\">Cancelar</button></div></form>";
        writeAndOpen(player, transferPage(plugin.accountId(player)), transferShell(body));
    }

'@
$text = $text.Substring(0, $start) + $transfer + $text.Substring($end)
$start = $text.IndexOf('    private String walletHtml(')
$end = $text.IndexOf('    private String walletPage(', $start)
if ($start -lt 0 -or $end -lt 0) { throw 'Could not locate wallet render methods.' }
$render = @'
    private String walletHtml(String player, long lumens, long ether, long essence, List<HistoryRow> history) {
        StringBuilder rows = new StringBuilder();
        for (HistoryRow row : history.stream().limit(8).toList()) {
            boolean incoming = row.amount() >= 0;
            String amount = row.currency().equals("LUMENS") ? plugin.formatMoneyExact(Math.abs(row.amount())) : integer(Math.abs(row.amount()));
            rows.append("<div class=\"history-row\"><span class=\"").append(incoming ? "in" : "out").append("\">").append(incoming ? "&#8593;" : "&#8595;").append("</span><span><b>").append(currencyLabel(row.currency())).append("</b><small>").append(escape(row.type())).append(" &middot; ").append(escape(row.other())).append(" &middot; ").append(timeFormat.format(Instant.ofEpochMilli(row.at()))).append("</small></span><strong class=\"").append(incoming ? "in" : "out").append("\">").append(incoming ? "+" : "-").append(escape(amount)).append("</strong></div>");
        }
        if (rows.isEmpty()) rows.append("<div class=\"empty\">Ainda nao ha movimentacoes na carteira.</div>");
        String balances = "<div class=\"balances\">" +
                balanceCard("lumens", "&#10022;", "LUMENS", plugin.formatMoneyExact(lumens)) +
                balanceCard("ether", "&#9672;", "&Eacute;TER", integer(ether)) +
                balanceCard("essence", "&#10023;", "ESS&Ecirc;NCIAS", integer(essence)) + "</div>";
        return shell("<main class=\"mc-screen\"><div class=\"mc-title\">CARTEIRA DO SMP</div><section class=\"mc-panel\"><div class=\"label\">Ola, <b>" + escape(player) + "</b>! Estes sao seus saldos.</div>" + balances +
                "<section class=\"history\"><div class=\"history-title\">MOVIMENTACOES RECENTES</div>" + rows + "</section><div class=\"actions\"><button class=\"mc-btn primary\" data-event=\"wallet_transfer\">Transferir</button></div></section><div class=\"mc-hint\">Clique em Transferir para enviar Lumens, Eter ou Essencias.</div></main>");
    }

    private String balanceCard(String style, String icon, String title, String amount) {
        return "<article class=\"mc-well balance " + style + "\"><div class=\"mc-slot\"><span class=\"currency-icon\">" + icon + "</span></div><div><div class=\"currency-label\">" + title + "</div><div class=\"amount\">" + escape(amount) + "</div></div></article>";
    }

    private String transferShell(String body) {
        return shell("<main class=\"mc-screen\"><div class=\"mc-title\">TRANSFER&Ecirc;NCIA</div><section class=\"mc-panel\">" + body + "</section><div class=\"mc-hint\">Escolha um jogador online no SMP.</div></main>");
    }

    private String shell(String content) {
        return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"UTF-8\"><meta name=\"ui:size\" content=\"16x9\"><meta name=\"ui:height\" content=\"576\"><meta name=\"ui:overlay\" content=\"rgba(0,0,0,.25) blur\"><meta name=\"ui:click-sound\" content=\"ui.button.click 0.35 1\"><title>Carteira Orbit SMP</title><link rel=\"stylesheet\" href=\"orbit-wallet.css\"></head><body>" + content + "</body></html>";
    }

'@
$text = $text.Substring(0, $start) + $render + $text.Substring($end)
$text = $text.Replace('    private String currencyLabel(String currency) { return switch (currency) { case "LUMENS" -> "Lumens"; case "ETHER" -> "Éter"; case "ESSENCE" -> "Essências"; default -> currency; }; }', '    private String currencyLabel(String currency) { return switch (currency) { case "LUMENS" -> "Lumens"; case "ETHER" -> "&Eacute;ter"; case "ESSENCE" -> "Ess&ecirc;ncias"; default -> currency; }; }')
$text = $text.Replace('Files.writeString(new File(pagesFolder, page + ".html").toPath(), html, StandardCharsets.UTF_8);', ('publishStylesheet();' + [Environment]::NewLine + '            Files.writeString(new File(pagesFolder, page + ".html").toPath(), html, StandardCharsets.UTF_8);'))
$styleInit = @'
    private void publishStylesheet() {
        File source = new File(plugin.getDataFolder(), "wallet/orbit-wallet.css");
        File parent = source.getParentFile();
        if (!parent.exists() && !parent.mkdirs()) throw new IllegalStateException("Nao foi possivel criar a pasta de estilos da carteira.");
        if (!source.exists()) {
            try (InputStream in = plugin.getResource("wallet/orbit-wallet.css")) {
                if (in == null) throw new IllegalStateException("Estilo da carteira ausente no plugin.");
                Files.copy(in, source.toPath());
            } catch (Exception ex) { throw new IllegalStateException("Nao foi possivel preparar o estilo da carteira.", ex); }
        }
        try { Files.copy(source.toPath(), new File(pagesFolder, "orbit-wallet.css").toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        catch (Exception ex) { throw new IllegalStateException("Nao foi possivel publicar o estilo da carteira no MCGUI.", ex); }
    }

'@
$anchor = '    private String walletPage(UUID id)'
$idx = $text.IndexOf($anchor)
if ($idx -lt 0) { throw 'Could not locate wallet page helper.' }
$text = $text.Insert($idx, $styleInit)
$text = $text.Replace('import java.io.File;', ('import java.io.File;' + [Environment]::NewLine + 'import java.io.InputStream;'))
[IO.File]::WriteAllText($file, $text, [Text.UTF8Encoding]::new($false))
