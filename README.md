# DMZ Pad (Forge 1.20.1 / 47.x)

Mod só de cliente com suporte a controle (estilo Dragon Ball Sparking Zero) feito sob medida para o seu modpack DMZ.
Lê o controle direto pela API de gamepad do GLFW (Xbox/XInput, 8BitDo Ultimate 2, DualSense) e "aperta" as teclas do Minecraft e do Dragon Mine Z
do mesmo jeito que o teclado faria (estado apertado + clique + `InputEvent.Key` do Forge). É assim que o "carregar Ki" (tecla segurada) deve passar a funcionar.

## 1. Compilar (escolha um)

**A) Sem instalar nada (GitHub Actions)**
1. Crie um repositório no GitHub e suba todo o conteúdo desta pasta.
2. Aba **Actions** > workflow **Build mod** > aguarde terminar.
3. Baixe o artefato **dmzpad-jar** (dentro está `dmzpad-0.1.0.jar`).

**B) No seu PC**
1. Instale o **JDK 17** (Temurin).
2. Na pasta do projeto: `gradlew build` (Windows: `.\gradlew.bat build`).
3. O jar sai em `build/libs/dmzpad-0.1.0.jar`.

## 2. Instalar
1. **Remova da pasta `mods`**: Control Flex e Controller Support (e qualquer outro mod de controle), senão os dois brigam pelo controle.
2. Coloque `dmzpad-0.1.0.jar` na pasta `mods`.
3. Se usa Steam, desligue o Steam Input para o Minecraft/Java (ou deixe o controle como "Xbox").
4. Abra o jogo. Na primeira vez ele cria `config/dmzpad.json` e `config/dmzpad-keys.txt` (lista de todas as teclas do jogo).

## 3. Layout padrão

### No jogo
| Botão | Ação |
|---|---|
| Analógico esq. | Andar (analógico) |
| Analógico dir. | Câmera |
| **X** (segurar) | Atacar / quebrar bloco |
| **Y** (segurar) | Usar / colocar bloco |
| **A** | Pular; **toque duplo** = voar (`fly_key`) |
| **B** | Dash (`dash_key`) |
| **RT** (segurar) | **Carregar Ki** (`ki_charge`) |
| **LT** (segurar) | Guarda (`block_key`) |
| LS (clicar) | Correr |
| RS (clicar) | Travar mira (`lock_on`) |
| LB / RB (toque) | Slot anterior / próximo da hotbar |
| LB + RB | `action_key` |
| **LB + X / Y / B / A** | Técnicas 1 / 2 / 3 / 4 |
| **RB + X / Y / B / A** | Técnicas 5 / 6 / 7 / 8 |
| D-pad cima | Transformação instantânea |
| D-pad baixo (segurar) | Agachar / descer |
| D-pad esq. (toque) / (segurar) | Inventário / Menu utilitário do DMZ |
| D-pad dir. (toque) / (segurar) | Trocar câmera / Ki Sense |
| LB + D-pad baixo / dir. / esq. | `lower_release` / Teletransporte instantâneo / Menu da nave |
| BACK (toque) | Menu de status do DMZ |
| START | Pausa |
| RB + D-pad baixo / cima / dir. / esq. | Largar item / trocar mão / pegar bloco / chat |

### Com tela aberta (inventário, menus)
Analógico esq. = cursor (LT lento, RT rápido) · **A** clique · **X** clique direito · **Y** shift+clique · **B/START** ESC · D-pad = setas · analógico dir. e LB/RB = rolagem.

## 4. Personalizar
Edite `config/dmzpad.json` (ou apague para voltar ao padrão). Cada ação é `"nome da tecla": ["BOTÕES:MODO"]`.
Botões: A B X Y LB RB LT RT BACK START LS RS DUP DDOWN DLEFT DRIGHT (aliases: L1 R1 L2 R2 CROSS CIRCLE SQUARE TRIANGLE...).
Modos: `HOLD`, `PRESS`, `TAP`, `LONG`, `DOUBLE`. Combos com `+` (ex.: `LB+X:HOLD`).
Os nomes das teclas estão em `config/dmzpad-keys.txt`. Com `"debugLog": true` cada tecla injetada aparece no `latest.log`.
Teclas do DMZ que estiverem **sem atalho** recebem automaticamente F13–F25 (teclas virtuais); desligue com `"autoBindUnboundKeys": false`.

## 5. Limitações conhecidas (v0.1)
- Não foi testado dentro do jogo (feito sem acesso ao seu modpack/jar do DMZ). Se algo falhar, mande o `logs/latest.log` e o `config/dmzpad-keys.txt`.
- Se o DMZ lê alguma tecla por *polling* direto do GLFW (o Control Flex citava isso para o Menu Utilitário), essa ação pode não responder; com o jar do DMZ dá para resolver.
- Atalhos do teclado com modificador (Shift/Ctrl/Alt) não são simulados.
- Sem teclado virtual: chat, renomear e buscas ainda pedem teclado.
