# Rede Orbit — rede de servidores

## Objetivo

Velocity será a única porta pública. Lobby, SMP, Creative e partidas rodam em backends separados. Parar o `smp` não derruba o lobby nem os outros modos.

## Estrutura criada

- `velocity/`: proxy público na porta `25565`.
- `network/servers/lobby/`: lobby independente na porta `25566`.
- `network/servers/smp/`: SMP independente na porta `25567`.
- `network/iniciar-rede.bat`: inicia os três processos em janelas separadas.

## Operação

1. Inicie os backends e o proxy com `network\\iniciar-rede.bat`.
2. Libere publicamente somente a porta `25565` do Velocity.
3. Para pausar o SMP, use `stop` apenas no console do backend `network\\servers\\smp`.
4. O lobby continua disponível enquanto o SMP estiver parado.

O forwarding moderno do Velocity está configurado nos dois backends. O `OrbitAdmin` usa o canal `BungeeCord` para levar o jogador do lobby ao modo escolhido.

Cada backend usa uma porta UDP própria para Simple Voice Chat: lobby `24454`, SMP `24455`, Creative `24456` e Random Kits `24457`.

## Próxima expansão

Creative, Random Kits e cada minigame devem receber seu próprio backend e uma entrada correspondente em `velocity.toml`. Éters, ranks e estatísticas precisam continuar em armazenamento compartilhado entre os backends.

Não altere o segredo de forwarding em apenas um lado: `velocity/forwarding.secret` e `config/paper-global.yml` dos backends precisam usar o mesmo valor.
