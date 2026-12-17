# Ponto

App Android que sorteia os quatro horários de ponto do dia (entrada, saída almoço, retorno, saída). As regras para o usuário estão no [README.md](README.md); mantenha o README em dia quando uma regra ou padrão mudar.

## Onde mexer

- **`kotlin/` é o app vivo** (Jetpack Compose). Toda novidade vai aqui.
- `src/` é a versão antiga em Python/Flet, congelada na 2.1.0 como referência: só leitura.
- A lógica fica toda em `Regras.kt` (sem Android, testável na JVM); as telas só leem e gravam `Config`.

## Idioma

Tudo em português do Brasil: nomes de classes, funções e variáveis, comentários, textos da tela, testes e mensagens de commit. Siga o vocabulário que já existe (`escala`, `jornada`, `folga`, `saidaMin`, `deJson`).

## Regras que não podem quebrar

- **Mínimos do RH:** o ponto nunca é batido antes de 06:55, 11:55, 12:55 e da saída mínima da escala. A faixa da saída vence a jornada.
- **Configuração salva no celular:** `Config.deJson` precisa continuar lendo todo formato que já foi salvo, inclusive o da versão em Python (que o `ConfigStore` importa das preferências do Flet) e o de antes das escalas (`escalasDoFormatoAntigo`). Campo novo entra com padrão; JSON inválido volta para `Config.PADRAO`. Cada mudança no formato ganha um teste em `RegrasTest.kt`.
- **Assinatura:** o release é assinado com a chave de debug de propósito, para instalar por cima da versão em Flet.

## Testar e rodar

Use as tarefas de `.vscode/android.ps1` (elas acham o JDK em `~/java` quando o `JAVA_HOME` não está definido):

```powershell
.vscode\android.ps1 testar   # testes das regras (JVM, sem emulador)
.vscode\android.ps1 rodar    # compila, abre o emulador ponto_teste, instala e abre o app
.vscode\android.ps1 apk      # APK de release
```

Mudança de tela só está pronta depois de vista no emulador (`adb exec-out screencap -p`); o adb fica em `~/Android/sdk/platform-tools`.

## Versão

Cada entrega sobe `versionCode` e `versionName` em `kotlin/app/build.gradle.kts`.
