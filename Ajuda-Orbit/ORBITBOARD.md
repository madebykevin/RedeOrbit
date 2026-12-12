# Orbit Board (placares dos modos)

Plugin `orbit-board`. Cada modo monta o seu placar; o plugin só desenha.

- **TopBar** (`net.redeorbit.board.TopBar`): placar de topo com dois lados (nome, pontos e cabeças dos jogadores de cada lado). Usa a barra de chefe do cliente. O Bridge já usa (`BridgeBoard`), e cai para a barra antiga se o OrbitBoard não estiver ativo.
- **SideBoard** (`SideBoard`): lista lateral com cabeça + texto por linha (ex.: `Jogador 1 - vivo`, `cama destruída`, `eliminado`), pensada para BedWars. Cada jogador recebe um scoreboard próprio; o do TAB é pausado enquanto o placar do modo estiver ativo e volta depois.
- **Heads**: cabeça do jogador dentro de texto (componente de objeto, Minecraft 1.21.9+), com a skin atual (inclusive SkinsRestorer). Clientes mais antigos não veem a cabeça.

Teste: `/placar topo`, `/placar lista`, `/placar limpar` (aliases `/board`, `/scoreboard`, `/orbitboard`; permissão `orbitboard.admin`).

Limite conhecido: o fundo escuro translúcido/blur do placar de topo depende do resource pack do servidor (fundo da barra de chefe transparente + glifo de fundo). Sem isso vale o visual padrão da barra.
