# Analisa Corrida

App Android que lê a oferta de corrida do Uber Driver e mostra por cima da tela se ela vale a pena:
R$/km, R$/hora, lucro líquido (desconta o combustível) e distância até o passageiro.
Verde = passa em tudo · Amarelo = falha em 1 critério · Vermelho = falha em 2 ou mais.

## Gerar o APK
Cada envio para a branch `main` roda o GitHub Actions (aba **Actions**) e publica o
`AnalisaCorrida.apk` na aba **Releases**.

## Instalar
1. No celular, abra a Release mais recente e baixe `AnalisaCorrida.apk`.
2. Permita instalar de fonte desconhecida quando o Android pedir.
3. Abra o app, preencha consumo, combustível e critérios, e toque em **Salvar**.
4. Toque em **Ativar / desativar o leitor** e ative "Analisa Corrida".
   - Se a opção estiver cinza (Android 13+): Configurações > Apps > Analisa Corrida > ⋮ > **Permitir configurações restritas**, e tente de novo.
5. Fique online na Uber. Quando chegar uma oferta, o quadro aparece no topo da tela.

## Se não reconhecer a oferta
A tela da Uber muda de versão para versão. Abra o app > **Diagnóstico** > **Copiar diagnóstico**
e use o texto para ajustar `Analisador.kt`.

Nada é enviado para a internet: tudo roda no celular.
