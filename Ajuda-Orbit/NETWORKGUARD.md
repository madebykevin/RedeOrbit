# NetworkGuard 0.1.0 — Rede Orbit

Projeto isolado para Paper 26.3 / Java 25. Não substitui o OrbitAdmin nem altera a instalação ativa.

## Situação

- Integração oficial GrimAPI 1.3.2.1 por `FlagEvent` e `CommandExecuteEvent`, opcional e carregada só quando GrimAC está ativo. ALLOW/MONITOR cancelam o tratamento da flag Grim; BLOCK preserva o setback/detecção Grim e registra VL/evidência. Comandos de punição do Grim são cancelados nesta fase para impedir kick/ban automáticos. O callback pode rodar em Netty; o plugin limita a leitura a uma política em cache e agenda persistência/alerta na thread do servidor.
- A camada inicia com `enabled: false` e políticas de mundo em `ALLOW`; `/ng enable` apenas habilita o gerenciador. Para analisar um modo, selecione perfil ou regra por mundo. Enquanto desativada, o bridge suprime flags e comandos punitivos do Grim.
- Política por mundo, perfis e comandos. Mundo novo ganha perfil Survival; nomes existentes foram carregados do registro Orbit e do log atual do servidor.
- VL separado por jogador e checagem, decaimento após 30 s e depois 1 ponto a cada 5 s, limite de 200 eventos, retenção de 30 dias e nenhuma punição automática.
- Mining monitor conta minério quebrado por jogador/mundo em modo observação; não declara cheat nem aplica VL.
- Comandos Paper Anti-Xray gravam configuração **desejada** no `paper-world.yml`, fazem backup único e indicam reinício obrigatório. Não alteram a configuração ao instalar o plugin.
- Player ESP/Chest ESP permanecem indisponíveis/desligados; `on` responde sem fingir aplicação. Não foi instalada filtragem experimental.
- RandomKits: nenhum bypass amplo. Eventos próprios para sinalizar poderes legítimos ainda não foram conectados; portanto, movimento legítimo de poder pode continuar gerando flags de Grim até existir integração específica validada.
- Sem integração Velocity, storage centralizado, detecção por heurística de ESP, punições automáticas ou AdminMode-bypass. Admin e histórico ficam locais neste Paper.

## Compilar e testar

Execute `./build.ps1` em PowerShell. O script usa a API Paper já presente em `libraries`, baixa GrimAPI como dependência apenas de compilação e não a empacota, compila o plugin e executa testes puros de persistência/políticas/VL. O artefato final fica em `build/NetworkGuard-0.1.0.jar`.

## Comandos

- `/ng help`, `/ng status`, `/ng enable`, `/ng disable`, `/ng worlds`, `/ng integrations`, `/ng diagnostics`, `/ng reload`
- `/ng world <mundo> info|checks`
- `/ng world <mundo> profile <lobby|survival|randomkits|pvp-strategic>`
- `/ng world <mundo> rule <combat|movement|invalid-packets|reach|speed|fly> <allow|monitor|block>`
- `/ng world <mundo> esp status|players on|off|chests on|off` (diagnóstico; mutação indisponível)
- `/ng world <mundo> xray status|on|off|engine <1|2|3>` (reinício obrigatório)
- `/ng alerts`, `/ng inspect|violations|history|evidence <jogador>`

`networkguard.admin` controla mudanças e consultas de evidência; `networkguard.alerts` controla alertas. Ambas são OP por padrão. Mudanças de perfil/regra/X-Ray entram em `admin-audit.log`. O candidato GrimAC está em `staging/` e não foi posto na pasta ativa `plugins`; validar primeiro em uma instância de teste.
