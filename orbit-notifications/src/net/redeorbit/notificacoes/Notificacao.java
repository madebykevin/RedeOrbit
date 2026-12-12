package net.redeorbit.notificacoes;

import java.sql.Timestamp;

/** Uma notificação de jogador. {@code acao1}/{@code acao2} são ids de ação da config; {@code alvo} é o nick usado nelas. */
public record Notificacao(long id, String tipo, String titulo, String texto, String origem, Timestamp criada, boolean lida,
                          String acao1, String acao2, String alvo) { }
