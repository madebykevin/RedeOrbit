# Jogadores suspeitos (OrbitAdmin)

A aba **Jogadores suspeitos** do `/admin` (luneta, slot 13) junta denúncias de jogadores e alertas automáticos do anticheat (NetworkGuard). Os dados ficam no PostgreSQL configurado em `network/orbit-stats.yml`, então a lista é a mesma em todos os servidores.

## Comandos

| Comando | Aliases | Quem usa | O que faz |
| --- | --- | --- | --- |
| `/denunciar <jogador> [motivo]` | `/report`, `/denuncia`, `/reportar` | todos (`orbitadmin.denunciar`) | Registra uma denúncia. Cada jogador denuncia o mesmo alvo uma vez só. Há um intervalo entre denúncias. |
| `/admin suspeitos` | `/admin suspects` | equipe (`orbitadmin.suspeitos`) | Abre a lista direto. |

## Quando o jogador entra na lista

- Ao atingir `suspeitos.denuncias-para-lista` denúncias de jogadores diferentes (padrão 2).
- Ou quando o NetworkGuard passa do `alerts.action-threshold` em um intervalo de alertas; o motivo mostra os checks mais frequentes.

## Menu

- Cabeça do jogador, com paginação (45 por página).
- A descrição mostra se está online e em qual servidor, número de denúncias, último motivo e alertas do anticheat.
- Clique: leva o membro da equipe até o jogador, mesmo em outro servidor (troca pelo Velocity e teleporta ao chegar).
- Shift + botão direito: arquiva (apaga denúncias e alertas). Exige `orbitadmin.suspeitos.arquivar`.

## Configuração (`plugins/OrbitAdmin/config.yml`)

```yaml
suspeitos:
  servidor: ''                        # vazio: nome da pasta do servidor
  denuncias-para-lista: 2
  intervalo-entre-denuncias-segundos: 60
```

As permissões da equipe são dadas uma vez pela flag `setup-suspeitos-permissions`: `orbitadmin.suspeitos` para dono, gerente, admin, mod e suporte; `orbitadmin.suspeitos.arquivar` para dono, gerente, admin e mod.
