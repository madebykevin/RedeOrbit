# Orbit Dragon Intelligence (ODI)

## Estado desta entrega

ODI foi integrada ao módulo de raids existente. A raid continua usando a instância temporária isolada, o dragão nativo, a fila e a custódia/restauração de inventários já existentes. ODI não substitui esse fluxo.

Esta é a primeira fatia jogável do ODI. O voo e a navegação continuam sob controle do Ender Dragon vanilla. ODI escolhe alvo, leva em conta dano recente, agrupamento e personalidade elemental, anuncia e desenha uma área de perigo, aplica uma de 30 habilidades elementais e restaura o piso temporário.

## Comportamento incluído

- Fases Despertar, Fúria e Desespero, calculadas pela vida do dragão.
- Priorização de alvo por dano recente, proximidade de outros participantes, perfil elemental e penalidade por repetir alvo.
- Seis habilidades telegráficas por elemento (30 no total), com variações de área, empurrão/puxão e efeitos secundários. Exemplos: Erupção, Contágio, Zero Absoluto, Colapso e Tempestade.
- Efeito sonoro/visual, dano e efeito secundário coerentes com o elemento.
- Escala leve por quantidade de participantes e perigo configurado.
- Alteração temporária apenas de blocos sólidos comuns no piso marcado. Baús, blocos com inventário, líquidos e blocos fora da borda são preservados; restauração só ocorre se bloco ainda for o colocado pela habilidade.
- Limpeza de tarefas e blocos temporários ao encerrar raid ou desligar plugin.
- Estado e depuração acessíveis pelo comando administrativo e painel de raids.

## Comandos

Todos exigem permissão administrativa da raid; a configuração atual também exige Admin Mode para staff.

```text
/raid ia status
/raid ia debug on|off
/raid ia comportamento
/raid ia alvo
/raid ia habilidade
/raid ia cooldowns
/raid ia resetar
```

`habilidade` força a decisão do próximo ataque quando raid está em combate; ela mantém aviso e telegraph. `resetar` cancela telegraphs, limpa recargas e restaura blocos temporários.

## Configuração

Configuração fica em `plugins/OrbitSMP/config.yml`, seção `dragon-raids.intelligence`. Intervalo de decisões, limiares das fases, recargas, telegraph, raio, dano, escala por participantes e depuração são ajustáveis. As configurações-fonte estão em `orbit-smp/config.yml`.

Os cinco pacotes visuais continuam entregues pelo sistema existente de resource packs por tipo de raid. ODI não troca texturas.

## Ainda pendente no roadmap

- Refinar as 30 habilidades, acrescentar passivas próprias e padrões de movimento por elemento.
- Integrar telemetria de uso/resultados e uma tela completa no CustomMenus.
- Conectar NetworkGuard e validar restrições de habilidades contra jogadores em testes reais.
- Playtest de raid para balancear cooldown, dano, leitura visual, desempenho e recuperação em morte, desconexão e reinício.

## Validação e ativação

Compilação do OrbitSMP passou. O `test.ps1` passou probes de identidade, boosts, cooldowns dos kits e bounty; parou no probe de economia existente com falha `vice pode convidar`. ODI ainda precisa de validação dentro de uma raid real.

O JAR foi gerado em `orbit-smp/build/OrbitSMP-0.3.0.jar`. Não foi copiado para o diretório ativo porque há instâncias Paper em execução; instalar ou reiniciar durante uma raid poderia interromper jogadores e custódia. Depois de parar o servidor com segurança, copie o JAR de build para `plugins/OrbitSMP-0.3.0.jar` e inicie Paper.
