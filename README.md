# GS Launcher (Android TV / Google TV)

Launcher leve para Android TV: lista os apps instalados de verdade, mostra o logo de cada um,
hora, data e Wi-Fi no topo, e tem a tela **Personalizar**.

## Como gerar o APK (sem instalar nada no PC)
1. Crie um repositório no GitHub e envie **todo o conteúdo** desta pasta (incluindo `.github` e `app`).
2. Abra a aba **Actions** > **Gerar APK**. Ele roda sozinho a cada envio (ou clique em *Run workflow*).
3. Quando terminar (uns 3-5 min), abra a execução e baixe **launcher-apk** em *Artifacts*.
4. Para ter um link direto de download (bom para o app Downloader da TV): crie uma *tag* `v1.0`;
   o APK aparece em **Releases**.

## Instalar na TV
- Pelo app **Downloader** (cole o link do APK da Release), ou
- Por ADB: `adb connect IP_DA_TV` e depois `adb install app-release.apk`.

## Usar
- Setas: navegar. **OK**: abrir o app. **Segurar OK** (ou botão Menu): abrir **Personalizar**.
- **Personalizar**: trocar a imagem do app (arquivo ou URL), remover a imagem, mover o app na lista,
  ligar/desligar a luz ambiente e definir como launcher padrão.

## Launcher padrão
- **Android TV comum (Sony, TCL, Philips, Shield...)**: use "Definir como launcher padrão" ou aperte Home
  e escolha "Sempre".
- **Chromecast com Google TV**: o Google não deixa trocar pelo menu. Opções:
  1. (mais segura) app **Button Mapper**: remapeie o botão Home para abrir "GS Launcher".
  2. (avançada, risco de travar o boot em alguns aparelhos) via ADB:
     `adb shell pm disable-user --user 0 com.google.android.apps.tv.launcherx`
     `adb shell pm disable-user --user 0 com.google.android.tungsten.setupwraith`
     Para desfazer, use `pm enable` nos mesmos dois pacotes.

## Novidades da versão 1.1
- **Fundo por app**: foto (com zoom lento) ou **vídeo em loop, sem limite de tamanho**, tocando atrás quando você passa pelo app.
  Personalizar > Fundo (foto ou vídeo) > arquivo ou link.
- **Descrição por app**: Personalizar > Descrição do app (aparece abaixo do nome).
- **Ocultar app da tela**: Personalizar > Ocultar este app. Para voltar: Personalizar > Apps ocultos.
- **Ícone pulsando** no app selecionado e lista em formato de cápsula, como na foto de referência.
- O APK agora usa chave fixa (`launcher.jks`): atualizações instalam por cima. Se você tinha instalado a versão 1.0,
  desinstale ela uma única vez antes de instalar a 1.1.

## Versão 2.0: novo visual (tudo em português do Brasil)
- Fundo claro em degradê que muda de cor conforme o app selecionado, com marca **GS LAUNCHER**.
- Menu no topo: **Início**, **Configurações** e **Personalizar**; Wi-Fi, data e hora no canto direito.
- Destaque grande: nome do app, descrição, botões **Abrir** e **Adicionar aos favoritos**, e banner enorme (foto ou vídeo).
- Lista de apps com ícones quadrados; o selecionado pulsa. Favoritos ficam na frente.
- **Personalizar**: imagem do ícone, banner (foto ou vídeo, arquivo ou link), descrição, texto pequeno acima do nome,
  ocultar/mostrar apps, mover app, fundo animado ligado/desligado e launcher padrão.

## Versão 2.1
- Banner (foto ou vídeo) **mesclado** com o fundo: esmaece nas bordas, sem moldura quadrada.
- Personalizar > **Renomear app** (vazio volta ao nome original).
- Borda do ícone selecionado **pulsa na cor do ícone**, sem cortes; nome do app em fonte forte (Roboto Black).
- Mais leve com vídeo: o fundo animado congela enquanto o vídeo toca e o vídeo não usa zoom.
  Dica: use vídeos 1080p em H.264, até 30 quadros por segundo.

## Versão 2.2
- Removido o botão "Adicionar aos favoritos" do destaque (fica só **Abrir**).
- **Botão Home no Google TV / Chromecast**: Personalizar > Definir como launcher padrão abre a tela de Acessibilidade.
  Ligue **GS Launcher (botão Home)** uma vez; depois disso o botão Home do controle sempre abre o GS Launcher.
  Se a opção estiver bloqueada: Configurações > Apps > GS Launcher > menu > Permitir configurações restritas.
- Em Android TV comum continua o pedido normal de launcher padrão do sistema.

## Versão 2.3
- Serviço do botão Home reforçado (configuração também feita pelo código, sem travar se algo falhar).
- O aviso de launcher padrão ganhou o botão **Info do app** (para "Permitir configurações restritas") e uma linha de diagnóstico.

## Versão 2.4
- Removido o botão **Abrir** (use OK no app selecionado). Favoritos saíram da tela.
- **Permissões do app**: aparece na primeira abertura e em Personalizar > Permissões do app (exibir sobre outros apps, acessibilidade, bateria, launcher padrão, info do app e diagnóstico).
- **Mover app**: Personalizar > Mover este app. O painel fecha, o ícone ganha setas e anda de verdade com ← →; OK salva.
- Diagnóstico do serviço mostra o último erro do app (sem precisar de ADB).

## Versão 2.5
- Ícone do app e banner da TV com a logo **GS Launcher** (sem marca d'água).
- Personalizar: **ícone em cada função**, **Desinstalar este app** e **Iniciar com a TV** (ligado/desligado).
- **Ao ligar a TV** (boot, voltar do modo de espera ou do protetor de tela) o GS Launcher assume a tela no lugar do Google TV.
  O serviço cria uma janelinha invisível para o Android permitir abrir o app em segundo plano.
- **Botão Home sempre ligado**: depois de liberar UMA vez por ADB
  `adb shell pm grant br.com.tvlauncher android.permission.WRITE_SECURE_SETTINGS`
  o app liga o serviço do Home sozinho e religa se o sistema desligar (ao abrir o app, ao ligar a TV e depois de atualizar).
  Em Permissões, "Acessibilidade (botão Home)" agora só ativa: se já está ligado, não abre a tela onde um toque desligaria.

## Versão 2.6
- **Segurar o Home** abre o painel de acesso rápido do Google TV (Wi-Fi, Bluetooth, som...). O toque curto continua abrindo o GS Launcher.
- **Ativar o botão Home sem ADB**: quando o serviço está desligado aparece "Ativar Home" no menu do topo do launcher
  (OK abre a página do serviço na Acessibilidade). O ADB continua opcional, só para ligar sozinho.
- **Lista de apps**: ao voltar para o launcher (ou apertar Home) ele confere se algum app foi instalado ou desinstalado e atualiza a lista.
- Diagnóstico mostra a hora da última desconexão do serviço e quais serviços de acessibilidade estão ligados.
