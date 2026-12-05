# Orbit Dragon Glacial

Resource pack visual exclusivo da raid Glacial. Altera somente assets/minecraft/textures/entity/enderdragon/dragon.png; formato 256x256 e transparência UV mantida da textura vanilla 1.21.10.

## Gerar novamente

Execute .\build-dragon-glacial.ps1 nesta pasta. O script reduz a arte Orbit para 256x256, reutiliza a máscara transparente UV vanilla e cria o ZIP com caminhos canônicos usando /. O Minecraft ignora recursos empacotados com \ no caminho ZIP.

O plugin calcula o SHA-1 do ZIP ao iniciar. Depois de gerar/atualizar o pacote, reinicie o servidor antes de iniciar outra raid Glacial.
