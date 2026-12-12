package net.redeorbit.admin;

import java.util.UUID;

/**
 * Serviço público (ServicesManager) da lista de jogadores suspeitos. O NetworkGuard chama flagAutomatic por reflexão
 * quando o anticheat passa do limite de alertas: não mude o nome da interface nem a assinatura sem ajustar o NetworkGuard.
 */
public interface SuspectsService {
    /** Coloca (ou mantém) o jogador na lista de suspeitos com um motivo automático, como "Reach x12, KillAura x4". */
    void flagAutomatic(UUID player, String name, String reason);
}
