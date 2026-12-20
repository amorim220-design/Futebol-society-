# Society 7v7 no Android

## Personalização

1. Abra **Aparência & Nome** e toque em **Escolher foto**.
2. Escolha uma foto nítida, de preferência com luz natural.
3. Selecione **Pele** e toque no rosto. Selecione **Cabelo** e toque em uma mecha. Cada toque aplica a cor mais próxima entre as opções do jogo.
4. Arraste o modelo para os lados para ver o uniforme e o número nas costas. Use os controles de aparência para ajustar as cores e o penteado.

O jogo mantém apenas uma prévia reduzida em uma pasta privada do aplicativo, excluída do backup Android. **Remover** apaga essa cópia e mantém as cores escolhidas e o original na galeria. O modelo tem geometria estilizada. A foto serve de referência para cores e ajustes manuais.

## Teste da partida

- No treino, passe para um colega em movimento. A contagem de passes e o XP só aumentam quando um companheiro recebe a bola.
- Chute após uma mudança de direção. A trajetória parte da bola e o goleiro reage conforme a dificuldade.
- Conduza a bola pela linha do gol e confira o placar. No fundo oposto do treino, confira o rebote.
- Corra até perder o fôlego e solte o botão para recuperar. Pause durante um chute carregado e confirme que a volta não dispara o chute.
- Alterne as câmeras e observe a abertura do enquadramento nos lançamentos longos.

## Compilação

O projeto utiliza o SDK Android 37.0 e o arquivo de assinatura de depuração configurado em app/build.gradle.kts. Use uma chave de teste local em debug.keystore com o alias androiddebugkey conforme a configuração do projeto. Mantenha a chave fora do Git.

Para instalar em paralelo com o aplicativo principal, use o comando abaixo.

```sh
./gradlew :app:assembleDebug -PsocietyPreview
```

A variante de teste se chama **Society 7v7 Teste** e acrescenta .preview ao identificador do aplicativo. O perfil começa separado. Para executar os testes do motor, use o comando abaixo.

```sh
./gradlew :app:testDebugUnitTest --tests com.example.MatchTest
```
