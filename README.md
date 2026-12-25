# léxico. · v0.5
Francês e inglês, do A1 ao C2. Android nativo, servidor local e painel de administração. Estudo por imersão, recuperação ativa, gramática, formação rápida de frases e conversação. Sem assinatura de IA ou serviço de fala pago.

## Comece no Android (Termux)

Use uma versão atual do Termux de uma fonte oficial. Mantenha o repositório dentro de **$HOME**, não em armazenamento compartilhado: os executáveis nativos precisam de permissões de execução.

```sh
pkg update
pkg install git python
cd ~
git clone https://github.com/eoNaho/lexico.git
cd lexico
bash lexico setup guided
bash lexico start
```

- Instale o APK debug do [GitHub Actions](https://github.com/eoNaho/lexico/actions/workflows/build-android.yml) correspondente a esta versão.
- A API usa `127.0.0.1:8765`. Mantenha o Termux aberto enquanto estuda.
- Painel de administração: http://127.0.0.1:8765/admin/
- Cliente de estudo web opcional: http://127.0.0.1:8765/mobile/
- Tutor de voz web: http://127.0.0.1:8765/mobile/tutor.html

### Ative voz e conversa com IA local

```sh
bash lexico setup mobile
bash lexico doctor
bash lexico start
```

O instalador compila whisper.cpp e llama.cpp em versões fixadas, baixa os pesos multilíngues e verifica checksums. Também tenta instalar a voz neural multilíngue Supertonic via um Debian PRoot dedicado (sem root Android). O aplicativo reproduz a voz pela API local; se esse perfil falhar, usa o motor offline do Android. O APK opcional de voz do sistema pode ser instalado separadamente e exige confirmação manual.

**Reserve vários GB livres** para modelos, arquivos temporários e compilação. Requer internet na primeira instalação; depois, os motores locais não precisam de conexão. Não use `pkg upgrade` ou `git reset --hard` automaticamente; preserve dados e alterações suas.

```sh
# Apenas transcrição (menor consumo, conversa guiada)
LEXICO_WHISPER_SIZE=tiny bash lexico setup whisper
# Instalar apenas voz neural multilíngue (Debian no Termux)
bash lexico tts-mobile
# Pular Debian/TTS na instalação de IA
LEXICO_NEURAL_TTS=0 bash lexico setup mobile
# Rodar sem modelos
bash lexico start --guided
# Diagnóstico
bash lexico doctor
```

## Computador (Linux)
Instale Python 3.10+, git, CMake, curl, compilador C/C++ e make; para TTS neural, Python venv. Em Debian: `sudo apt install python3 python3-venv git cmake curl build-essential`.
```sh
bash lexico setup desktop
bash lexico start
```

Para uma GPU NVIDIA com CUDA toolkit instalado: `LEXICO_CUDA=1 bash lexico setup desktop`. O padrão usa CPU. Modelos maiores são carregados no PC, não no celular. [Manual de voz e perfil remoto](docs/VOICE.md).

## O que está disponível
- 36 lições autorais, 24 tópicos gramaticais, diagnóstico indicativo, rota diária, 600 cartões de recuperação ativa, revisões espaçadas, importação/exportação de conteúdo e biblioteca de textos/áudio autorizado.
- Tutor com 12 situações guiadas em dois idiomas e seis níveis, ou diálogo livre com modelo local configurado.
- Camille (francês) e Alex (inglês), representação animada durante reprodução; transcrição revisável, opção mãos livres, sugestões em português, frases de revisão e histórico persistente.
- Modo texto e exercícios determinísticos continuam sem nenhum modelo baixado.
- Painel administrativo separado; servidor local, sem cadastro online.

## Monorepo

```
lexico/
├── apps/
│   ├── android/      # Kotlin + Jetpack Compose, SDK 35
│   ├── admin/        # painel de gerenciamento
│   └── study/        # cliente web opcional e tutor
├── services/api/
│   ├── server/       # HTTP, SQLite, conteúdo, motores
│   └── tests/        # testes API e persistência
├── scripts/          # instalação e verificações
├── docs/             # arquitetura, produto, voz, roadmap
├── .github/          # workflows e templates
└── lexico            # ponto de entrada
```

Gerados localmente (ignorados pelo Git): `data/` (seu progresso), `.runtime/` (modelos e configuração privada). O banco existente `data/lexico.sqlite3` permanece no mesmo lugar; migração para schema 5 é aditiva. Faça backup pelo painel antes de atualizar.

## Desenvolvimento e build

```sh
bash lexico test
gradle -p apps/android :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Use JDK 17, Gradle 8.9 e SDK 35. O CI do GitHub compila o Android e executa testes Python/JS. O APK release assinado requer secrets do seu próprio keystore. [Guia do GitHub](docs/GITHUB.md).

## Limites importantes
A versão não é uma certificação CEFR nem um curso exaustivo. Whisper transcreve; não mede precisão fonética. A detecção de silêncio é uma heurística e a animação da boca indica fala, não sincronização fonema a fonema. Respostas de IA são sugestões, não verdades garantidas. A fluidez, consumo, compatibilidade das vozes e latência precisam ser validados no dispositivo real. A conversação é alternada (não full duplex). Modelos e licenças externas permanecem separados do código do app.
