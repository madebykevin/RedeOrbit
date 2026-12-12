# OrbitNotificacoes

Central de notificações da Rede Orbit. Qualquer plugin cria uma notificação para um jogador, online em qualquer servidor ou offline, e ela fica guardada no PostgreSQL compartilhado (tabela `orbit_notifications`, banco `orbit`). O jogador lê em `/notificacoes`.

## Para o jogador

| Comando | Aliases | O que faz |
|---|---|---|
| `/notificacoes` | `/notifs`, `/notifications`, `/notification`, `/notificacao`, `/caixa` | Abre a lista (diálogo no 1.21.6 ou mais novo, chat em cliente antigo) |
| `/notificacoes lidas` | `read` | Marca todas como lidas |
| `/notificacoes limpar` | `clear` | Apaga todas |

Notificações somem sozinhas em **10 dias**, lidas ou não (`dias-ate-sumir` no `config.yml`). Quando chega uma nova com o jogador online, ele vê uma action bar e ouve um som curto, em qualquer servidor (a verificação roda a cada `segundos-entre-verificacoes`).

## Boas-vindas

Ao autenticar (evento de login do AuthMe):

- **Primeira vez:** título "Bem-vindo à Rede Orbit", dicas no chat (`/ajuda`, `/modos`, botão direito no controle, `/textura` e F3+T) e, só para conta que não é original, o aviso de que o dono original do nick pode tomar o nome.
- **Quem volta:** "Bem-vindo de volta" e quantas notificações não lidas tem.

A primeira vez vale para quem nunca jogou (`hasPlayedBefore` do servidor onde entrou, o lobby). O aviso de conta pirata depende do placeholder do FastLogin (`boas-vindas.premium-placeholder`); se ele não resolver, o aviso não aparece. Confirme o nome do placeholder depois de instalar o FastLogin.

## Para outros plugins

Plugin Paper no mesmo servidor:

```java
OrbitNotificacoes n = (OrbitNotificacoes) Bukkit.getPluginManager().getPlugin("OrbitNotificacoes");
if (n != null) n.enviar(uuid, "tipo", "Título", "Texto curto", "origem", "amigo_aceitar", "amigo_negar", "NickDoAlvo");
```

Sem dependência de código (como o OrbitStats faz), insira direto na tabela. Colunas: `uuid`, `tipo`, `titulo` (80), `texto` (300), `origem`, `acao1`, `acao2`, `alvo` (nick, 16). Se a tabela não existir, ignore o erro: o plugin cria a tabela ao iniciar.

Botões: `acao1` e `acao2` são ids de `acoes` no `config.yml`. O comando e o rótulo ficam no config, nunca no banco; só o nick do `alvo` é validado (`[A-Za-z0-9_]{1,16}`) e entra no lugar de `{alvo}`. Para uma ação nova, acrescente em `acoes`.

## Já integrado

- **Amigos (OrbitStats):** pedido de amizade e pedido aceito viram notificação, com botões Aceitar e Recusar.
- Pendentes: SMP (clã, troca, teletransporte), Party.

## Instalação

1. `.\orbit-notifications\build.ps1` e copiar o JAR para `network/dist/` (já listado em `network/plugins.json`).
2. `.\network\deploy.ps1` e depois `-Apply`; reiniciar os backends.
3. Usa o `network/orbit-stats.yml` para o banco (o mesmo usuário `orbit`).
4. Teste do SQL: `.\tools\testar-postgres.ps1` (schema descartável, não toca nas tabelas reais).

## Limitações

- Falta a versão em CustomMenus (inventário); clientes antigos usam o chat com botões clicáveis.
- Diálogo e boas-vindas ainda não foram vistos num cliente real.
