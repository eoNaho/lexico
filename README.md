# Léxico — v0.4 local

Aprenda francês e inglês a partir do português, com foco em compreensão oral e produção rápida de frases. Android nativo (Kotlin/Jetpack Compose), API Python/SQLite e dashboard local separado. Nome e identidade provisórios.

**Status:** versão de desenvolvimento, preparada para o primeiro ciclo de CI e testes de instalação. Não é um curso completo A1–C2, nem um APK validado em aparelho.

## Rodar no Termux (sem APK)

Clone o repositório e inicie o servidor:

```sh
pkg install git python
git clone https://github.com/eoNaho/lexico.git
cd lexico
bash start-termux.sh
```

Se você preferir usar o pacote ZIP original, baixe-o em Downloads, extraia numa pasta nova e execute:

```sh
termux-setup-storage
pkg install python unzip
mkdir -p ~/lexico-v04
unzip ~/storage/downloads/Lexico_v0.4_Offline.zip -d ~/lexico-v04
cd ~/lexico-v04/lexico
bash start-termux.sh
```

- **http://127.0.0.1:8765/mobile/** — cliente de estudo temporário, funcional sem instalar APK.
- **http://127.0.0.1:8765/** — administração e dashboard; não é o ambiente de estudo.

Mantenha o Termux executando. Ctrl+C encerra. Depois, volte à pasta do projeto e rode `bash start-termux.sh`. O servidor usa somente Python 3.10+ e SQLite embutido. Não precisa de Debian/proot, Docker, Node.js ou API externa para uso. Node.js é opcional para verificação de JavaScript durante desenvolvimento.

## Conteúdo e funções

| Função | Estado |
|---|---|
| 36 lições iniciais em dois idiomas, níveis A1–C2 | Implementada |
| 24 tópicos de gramática com explicação, exemplos e exercício | Implementada |
| Diagnóstico indicativo de 12 questões por idioma | Implementada |
| Plano diário recalculado por nível, vocabulário pendente e erros | Implementada |
| Leitura, escuta, construção, escrita, ditado, shadowing, diálogo | Implementada |
| 12 situações de conversa guiada, 3 turnos por situação | Implementada |
| Vocabulário pessoal e revisão espaçada local | Implementada |
| Caderno de erros com retomada e indicadores por habilidade | Implementada |
| 600 cartões locais de vocabulário, frases, lacunas, gramática, compreensão, escuta e diálogo | Implementada |
| Sessão diária persistente por idioma, com progresso por eventos | Implementada |
| Biblioteca de imersão, textos/SRT, áudio próprio, tradução opcional, notas, marcações | Implementada no servidor e interfaces |
| Laboratório de voz, gravação temporária e replay Android | Código existente; exige teste no aparelho |
| Bridge opcional whisper.cpp no Termux | Implementado; instalação/modelo/inferência reais não validados |
| Edição e importação/exportação JSON de lições no dashboard | Implementada |
| TTS local e transcrição offline no Android | Código existente: exige validação em dispositivo/disponibilidade de voz |
| Conversa livre com IA, fonética e curso abrangente | Não implementados |

A triagem identifica um ponto de partida, não certifica CEFR nem avalia fala ou audição. As 36 lições e 24 tópicos são uma amostra progressiva. Correção por modelos/variantes cadastradas pode não reconhecer uma resposta igualmente válida. A velocidade indica tempo até enviar, inclusive leitura/transcrição. As conversas são roteiros, não IA.

## Android e build pelo GitHub

O código nativo está em `android/`. Não usa WebView. Usa a mesma API local. Abra a pasta Android no Android Studio com JDK 17, SDK 35, AGP 8.7.3 e Gradle 8.9. O ambiente de preparação não tinha SDK/Gradle; não existe APK validado nesta entrega e os workflows ainda não foram executados.

Consulte [docs/GITHUB.md](docs/GITHUB.md) para builds e atualizações. Há três workflows:
- `ci.yml`: testes da API, persistência, conteúdo e sintaxe JS (Python 3.10 e 3.12).
- `build-android.yml`: compile, testes, lint e artefato APK debug.
- `android-release.yml`: build manual com assinatura própria e verificação do APK, sem publicação automática.

O Android acessa 127.0.0.1:8765. Inicie o Termux antes de abrir o app. Voz e reconhecimento usam recursos locais do Android; reconhecimento offline requer Android 12+ e pacote de idioma disponível. O navegador temporário usa vozes locais de síntese e, opcionalmente, envia WAV próprio ao Whisper local; não grava por microfone.

## Estudo offline com baralhos
O acervo inicial contém 600 cartões (300 por idioma, 50 por nível) derivados do conteúdo já embarcado. São variações de recuperação ativa, não 600 lições distintas. Os baralhos limitam a introdução a 10 novos cartões por idioma/dia e usam intervalos locais simples (10 minutos ao esquecer; 1–120 dias conforme avaliação). Não é FSRS/Anki nem certifica domínio. Revisões do vocabulário pessoal continuam separadas.

Na tela Treinamento, Iniciar sessão de hoje salva a seleção de tarefas. Novas atividades registradas atualizam o progresso mesmo após reiniciar o processo. A sessão é por idioma e dia, não muda automaticamente quando se muda o nível; registra prática, não precisão. Se uma tarefa for arquivada, deixa de contar no total.

## Imersão
No dashboard, abra Imersão. Cole texto (um trecho por linha) ou importe um TXT/SRT. Tradução opcional deve ter uma linha por trecho. Anexe áudio próprio ou autorizado até 24 MiB (MP3, WAV, OGG, FLAC ou M4A compatível). SRT determina os intervalos, mas não é gerado automaticamente. O formato é verificado por assinatura de container; a decodificação depende do dispositivo. Sem áudio, ainda pode usar a voz local do Android. A biblioteca inclui quatro textos iniciais autorais. Leitura permite retomar, marcar, anotar e consultar o glossário local limitado ao vocabulário de lições e expressões salvas. Os arquivos fazem parte do SQLite, então backups podem ficar maiores; não exponha a API à rede.

## Whisper opcional (Termux)
O reconhecimento Android já disponível continua como primeira escolha. O laboratório de voz oferece também gravação temporária e envio explícito de WAV para o Whisper local. Para experimentar, primeiro execute o servidor normal e valide o estudo textual. Depois, pare o servidor e rode:
```sh
bash scripts/setup-whisper-termux.sh tiny
bash start-with-whisper.sh
```
O script baixa e compila o whisper.cpp oficial e um modelo multilíngue, requer internet na preparação. Depois é local. Pode usar `base` no lugar de `tiny` se quiser testar qualidade/desempenho. Não há pesos incluídos no ZIP. A compilação e velocidade no Edge 30 Ultra ainda precisam ser verificadas. Consulte docs/VOICE.md. Whisper transcreve, não responde por si só nem sintetiza voz; conversas roteirizadas e TTS local fazem a parte de diálogo falado.

## Dados e atualização de v0.2/v0.3

O servidor mantém o banco em `data/lexico.sqlite3` e escuta somente no loopback. É pessoal e sem autenticação multiusuário; não exponha à rede. Nunca comite dados ou gravações reais.

Para migrar sem perder progresso, baixe o backup no dashboard anterior ou pare o servidor v0.2/v0.3 e copie o seu diretório de dados (com SQLite encerrado). Preserve o original. Na nova pasta, antes de iniciar:
```sh
mkdir -p data
cp ~/storage/downloads/lexico.sqlite3 data/lexico.sqlite3
bash start-termux.sh
```
A atualização para schema v4 cria tabelas adicionais e não reescreve conteúdos existentes. O servidor recusa bancos de versões posteriores. Para restaurar, pare o processo, renomeie `data` para guardar a cópia anterior, crie `data` e copie um backup compatível.

## Desenvolvimento

```sh
bash scripts/check.sh
```

Estrutura: `server` API e lógica pedagógica; `server/content` dados autorais; `android` app; `web/dist/admin` painel e `web/dist/mobile` cliente de teste; `tests` testes HTTP; `docs` documentação; `.github` automação. Consulte [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) e [docs/ROADMAP.md](docs/ROADMAP.md).

Mantido por [eoNaho](https://github.com/eoNaho). Nenhum token, banco pessoal ou credencial está incluído. O repositório é público, mas ainda não possui licença de código escolhida pelo autor. As fontes fornecidas têm suas licenças próprias nos arquivos FONT_LICENSE.txt.
