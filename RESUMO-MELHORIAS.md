# Society 7v7 — versão 1.4

## Visual
- Câmera de TV mais próxima, jogadores maiores e gol proporcional.
- Arena society: alambrado sobre mureta, arquibancadas de concreto com torcida sentada, bancos de
  reservas, sede, árvores, postes e placas de patrocinadores **fictícios** (`tools/gerar_placas.py`).
- Goleiro de uniforme inteiro e luvas; poses de carrinho, queda e defesa; retrato do jogador em 3D no HUD.
- Interface refeita: placar inclinado, cartão do jogador, radar, botões de vidro, menus e fim de jogo.

## Jogabilidade
- **PASSE**: toque curto passa no pé; segurar lança a bola pelo alto.
- **DRIBLE** muda com o direcional: pedalada (frente), elástico (lado), giro (trás), chapéu (parado, com marcador perto).
- Sem a bola, DRIBLE vira **CARRINHO**.
- **ESPECIAL**: a barra enche com boas jogadas; com a bola solta um superchute, sem ela dá turbo de 5 s.
- Rivais marcam, desviam, dão carrinho e chutam; goleiros refeitos (reagem, saltam, espalmam).
  Antes desta versão, o rival não fazia nenhum gol em simulação.

## Modos
- **Liga**: 8 clubes, 7 rodadas, tabela salva. **Pênaltis**: bater e defender. **Relógio**: 60 s, gol soma 15 s.
- Sair de um jogo oficial (copa ou liga) vale derrota por 3 a 0.

## Som
- Mixer novo: os sons tocam juntos, sem fila. Torcida com vozes, grito de gol, apito, efeitos e samba original no menu.

## Verificação
- Partidas simuladas em todos os modos e dificuldades, testes de liga e pênaltis, telas renderizadas no build.
- Não testado em aparelho: desempenho, sensação dos controles e o som ouvido por uma pessoa.

Fontes Barlow Condensed e Outfit: licença SIL Open Font License 1.1.

---

# Society 7v7 — versão 1.3 (gráficos novos)

## O que mudou no visual
- **Jogador novo**: o modelo `.glb` enviado agora é usado pelos 14 jogadores, com esqueleto de
  10 ossos (corre, dobra joelho e cotovelo, chuta, mergulha e comemora). Uniforme, pele, cabelo e
  chuteira mudam de cor por jogador; goleiro usa luvas; número nas costas.
- **Luz**: cena em HDR, sombras reais, brilho dos refletores (bloom), tom de cinema e
  suavização de serrilhado (MSAA 4x).
- **Estádio**: arquibancada cheia com as cores dos dois times, painéis de LED animados
  ("GOOOOOL!" no gol), palmeiras, prédios iluminados e torres de refletor.
- **Gramado**: textura de grama com corte xadrez, desgaste perto do gol e grama em 3D no close.
- **Qualidade automática**: se o quadro passar de 22 ms por alguns segundos, o jogo desce de Alta
  para Média e depois Baixa. Não existe opção manual desse ajuste no menu.

## Consertos de compilação
- DataStore ligado em `app/build.gradle.kts`.
- Removidos arquivos da v1.2 que não combinavam com a carreira nova: `MenuScreens.kt`,
  `engine/PlayerProfile.kt`, `ProfileStore.kt`, `PlayerProfileTest.kt` e `GlbModel.kt`.
- Teste novo: `CareerProfileTest.kt`.

## Para trocar o modelo do jogador
`python3 tools/preparar_jogador.py modelo.glb` gera os três arquivos em `app/src/main/assets/models`.
As medidas do esqueleto valem para este personagem; outro corpo pede ajuste no script e em `PlayerModel.kt`.

## Verificação
Motor, shaders e renderizador rodaram fora do celular, em OpenGL ES por software. O APK não foi
compilado e o desempenho em aparelho real não foi medido.

---
*Abaixo, o histórico da versão 1.2. Parte dele não vale mais.*

# Society 7v7 — resumo das melhorias (versão 1.2)

Pedido do Johnny: melhorar a qualidade do jogo, colocar menus, escolher a aparência
do jogador com base na imagem de referência e fazer o jogador evoluir com o tempo.

## Novo modelo do jogador (P1) — versão 1.2

O Johnny enviou um modelo 3D novo do jogador chibi (camisa lavanda/mangas
pretas, escudo CAM com estrela, calção preto com barra vermelha, meião preto
e chuteira preta/branca) e pediu: **"Troque o modelo para esse"** e **"não
quero que diminua a qualidade"**.

- O arquivo original tinha **63,26 MB e 996.942 triângulos** com texturas
  4096² — não dá para colocar cru no celular (APK e FPS). A redução foi
  feita para **zero perda visual perceptível**: simplificação com
  meshoptimizer mantendo vértices/UV/normais originais, **149.998
  triângulos** e textura base **2048² JPEG** preservada. Na comparação lado
  a lado (corpo inteiro e close de rosto/peito, nas prévias entregues), o
  otimizado é praticamente indistinguível do original; no close extremo há
  um leve facetamento na testa/bochecha.
- O modelo final (`app/src/main/assets/models/jogador_p1.glb`, **6,6 MB**,
  altura 1,90 alinhada aos jogadores do jogo, frente +Z, origem no chão) é
  carregado por um **loader GLB próprio em Kotlin**, sem dependência nova.
  Se o arquivo falhar, o jogo volta ao jogador procedural sem crashar.
- **Quem usa o modelo novo:** só o **P1**, nas qualidades **Média e Alta**
  (Média é o padrão). Os 13 jogadores de IA seguem procedurais leves (trocam
  cor de time/goleiro), então o custo é de **uma** cópia de ~150 mil
  triângulos por quadro, não de 14. Na qualidade **Baixa**, o P1 também usa
  o jogador procedural, para segurar o FPS em aparelho fraco.
- **Animação:** o modelo é malha única, sem esqueleto — braços e pernas
  **não** se mexem separados. O corpo inteiro anima: quique e balanço ao
  correr, inclinação na direção do movimento, squash leve, giro no drible,
  impulso no chute, comemoração e respiração parado.
- **Personalização:** o visual do modelo novo é fixo (pele, cabelo e uniforme
  vêm da textura). As escolhas de **Meu Jogador** continuam salvas e valem
  para a prévia do menu, o cartão do HUD e o jogador procedural da qualidade
  Baixa; a carreira/XP não muda.

## Menus (o jogo não abre mais direto na partida)

- **Tela inicial** no espírito da referência (arena society noturna, azul broadcast,
  cartões arredondados): **Jogar Partida**, **Meu Jogador**, **Carreira** e **Ajustes**,
  com cartão do seu jogador (prévia, nível, geral e barra de XP).
- **Meu Jogador**: personalização com prévia desenhada do jogador chibi.
- **Carreira**: nível, XP, atributos, estatísticas e próximos desbloqueios.
- **Configurações**: dificuldade, câmera, qualidade gráfica, som, medidor de FPS,
  dicas em campo e apagar progresso (com confirmação).
- **Pausa** ganhou **Voltar ao Menu**; o **fim de partida** mostra a recompensa de
  carreira e tem **Menu** e **Jogar Novamente**. Botão Voltar do Android funciona
  nos menus e na pausa.

## Aparência do jogador (baseada na imagem de referência)

Em **Meu Jogador** dá para escolher, com prévia na hora:

- **Tom de pele**: 6 opções.
- **Estilo do cabelo**: espetado, clássico, cacheado, moicano (Nv 3) e longo (Nv 5) —
  cada um com silhueta própria também no jogador 3D em campo, não só cor.
- **Cor do cabelo**: preto, castanhos, loiro, ruivo, platinado (Nv 4) e azul neon (Nv 6).
- **Uniforme**: Azul Society (o da referência), Listrado, Vermelho Arena,
  Verde Goleiro (Nv 2), Dourado Craque (Nv 7) e Neon Noturno (Nv 10),
  com padrão de camisa próprio (gola/faixas/listras).
- **Número da camisa**: 1 a 99, desenhado nas costas do jogador 3D e no cartão do HUD.
- **Chuteira**: 6 cores, dourada no Nv 8.

A escolha **reflete no jogador 3D em campo** (pele, cabelo, uniforme, meias, chuteira
e número), no retrato do cartão “Seu Jogador” do HUD e fica **salva no aparelho**
(SharedPreferences, sem dependência nova).

## Evolução com o tempo (carreira)

- **XP por partida**: base + resultado (vitória/empate/derrota) + **gol seu** +
  **assistência sua** (passe seu que vira gol do companheiro em até 9 s) + passes e dribles.
- **Nível 1 a 30**, com curva de XP crescente. Ao fim da partida aparece o cartão
  **+XP de carreira**, gols/assistências, **subiu de nível** e itens desbloqueados.
- **Atributos que valem em campo**: Velocidade, Chute, Passe, Drible e Fôlego sobem
  com o nível e afetam de verdade a velocidade/aceleração do P1, força do chute,
  velocidade e antecipação do passe, arranque e custo do drible e gasto/recuperação
  do fôlego na corrida. No nível 1 o geral é 57; no nível 10, 68.
- **Desbloqueios por nível**: uniformes, cabelos e chuteira listados acima, mostrados
  com cadeado nos menus e na tela de Carreira (“próximos desbloqueios”).
- **Progresso salvo entre sessões**: XP, nível, partidas, vitórias, empates, gols,
  assistências, aparência e configurações.

## Qualidade e desempenho

Pensado para celular real, sem prometer o que não foi medido no aparelho:

- **Qualidade gráfica Baixa/Média/Alta** nas configurações, afetando de verdade a
  **resolução interna** do OpenGL (0,65× / 0,85× / 1,0×), a densidade das malhas dos
  jogadores e efeitos (halos de refletor e alambrado somem no Baixa).
- **Resolução adaptativa**: se o tempo de quadro ficar pesado, o jogo reduz a
  resolução interna sozinho (até 0,55×) e volta quando aliviar, até o teto da
  qualidade escolhida.
- **Medidor de FPS** (FPS + ms por quadro) no topo da tela durante a partida,
  **ligado por padrão** nesta versão e desligável nos Ajustes — é ele que confirma
  a fluidez no seu celular.
- **Simulação em passos fixos de 60 Hz**: o jogo não acelera nem desacelera conforme
  o FPS do aparelho.
- Menos alocações por quadro no renderizador (matrizes e projeção reaproveitadas,
  listas de halos/alambrado pré-alocadas) e câmera com suavização independente do FPS.
- **Feedback em campo**: avisos de PASSE, DRIBLE, CHUTE, DESARME, GOL DO SEU JOGADOR
  e ASSISTÊNCIA SUA, além do placar, radar e cartão do jogador já existentes.

## Como importar e compilar

1. Descompacte o zip e abra a pasta do projeto no **Android Studio** (ou reimporte
   no AI Studio, de onde o projeto veio).
2. A estrutura, `applicationId`, plugins e `signingConfigs` originais foram
   preservados; a versão subiu para **1.2 (versionCode 3)**.
3. Compile com **Run** / `assembleDebug`. O projeto pede `compileSdk 37` e
   AGP 9.1.1, como no original — use um Android Studio/SDK compatível.
4. Para testar a evolução rápido: jogue uma partida até o fim e confira o cartão
   de XP; depois abra **Carreira** e **Meu Jogador** para ver nível e desbloqueios.

## Verificação feita — e o que NÃO foi verificado

- A máquina de trabalho **não tinha Java/Android SDK**; foram instalados JDK 21 e
  pacotes do SDK para tentar compilar. A plataforma **android-37 não estava
  disponível** no repositório público acessível (a mais nova era a 36) e o daemon
  do Gradle morreu repetidas vezes nesta máquina com pouca memória livre.
  **Portanto o APK final NÃO foi compilado aqui e o jogo NÃO rodou em aparelho.**
- O que foi verificado de verdade:
  - **Lógica pura compilada e executada** com o compilador Kotlin 2.4.21
    (curva de nível/XP, recompensa de partida, atributos, desbloqueios e
    mapeamento da aparência): passou, incluindo o exemplo vitória com 1 gol,
    1 assistência, 10 passes e 4 dribles = **202 XP** e subida ao nível 2.
  - **Testes unitários** dessa lógica incluídos em
    `app/src/test/java/com/example/game/engine/PlayerProfileTest.kt`
    (rodam com `testDebugUnitTest` no seu ambiente). Na 1.2 eles foram
    executados aqui com JUnit: **5 testes, todos passaram**. Os arquivos de
    motor/GL/dados (incluindo o loader GLB novo) compilaram limpos contra o
    `android.jar` 36, e o GLB final foi validado relendo o arquivo
    (índices, dimensões, textura 2048 decodificável).
  - **Revisão estática** de imports, símbolos, fluxo de navegação, chaves de
    SharedPreferences e APIs do Compose usadas; os arquivos de motor/GL/dados
    compilaram limpos contra o `android.jar` da plataforma 36, e a checagem de
    sintaxe de todos os arquivos Kotlin não apontou erro de sintaxe (os erros
    restantes eram só referências ao Compose, ausente fora do Gradle).
  - Zip final conferido: mesma estrutura do original, sem `build/`, sem `.gradle`,
    sem keystore novo e sem segredos (só o `.env.example` original).
- **Só o seu celular confirma**: fluidez/FPS real (olhe o medidor), sensação dos
  controles, som, visual dos menus em tela cheia e se a aparência escolhida ficou
  do seu gosto em campo. Se travar, baixe a qualidade gráfica para **Baixa** nos
  Ajustes e me diga o número do medidor de FPS.

## Atualização 20/12/2026 — GitHub atualizado e APK gerado

- Por decisão do Johnny ("Substitui tudo pela v1.2 local"), a `main` de
  https://github.com/amorim220-design/Futebol-society- foi substituída pela
  v1.2 local. Backup da linha anterior: branch
  `backup/main-antes-v1.2-20261220` (commit
  `c4618246116f97d68cfd3d5a51727b25ff7d117b`). Commit da v1.2:
  `1f7e9e2c87f3b341956cf8c58dc417822329011c`; os 3 arquivos órfãos da linha
  antiga foram removidos em seguida (head final
  `1d8cdf3a455a54d90a02443ef403fc04227b5e10`).
- **Falta só o binário do modelo no GitHub**: o conector só sobe arquivos de
  texto, então `app/src/main/assets/models/jogador_p1.glb` (6.870.728 bytes)
  precisa ser enviado pela página do repositório (Add file → Upload files,
  na pasta `app/src/main/assets/models/`; criar a pasta `models` se preciso).
  Sem ele, o jogo usa o jogador procedural (fallback), sem crashar. O APK
  abaixo já contém o modelo.
- **APK debug gerado**: `society-7v7-v1.2-debug.apk` (24.241.363 bytes,
  SHA-256 `ff4bfebf7b41bad9514e5ccfba42b452769401a34ec7f7868361c70255fe8098`),
  `BUILD SUCCESSFUL` com JDK 21 + SDK 36 (compileSdk/targetSdk 36 só no build
  local; no repositório seguem 37). Verificado: `applicationId
  com.aistudio.society7v7.krmqvx`, versionCode 3 / versionName 1.2, minSdk 24,
  `assets/models/jogador_p1.glb` dentro do APK, assinatura debug v2 válida
  (apksigner). É APK de teste (debug), não de loja.
- Só o celular confirma: instalação, modelo em campo, FPS e controles.
