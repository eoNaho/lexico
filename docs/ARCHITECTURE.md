# Arquitetura e contratos — v0.5
Android e cliente web temporário são consumidores da API HTTP local. O painel administra o conteúdo e configurações; não substitui o app.

## Componentes
- services/api/server/server.py: roteamento, validações, banco, tentativas de lições, vocabulário, importação/exportação.
- server/learning.py: diagnóstico, gramática, plano, erros, estatísticas e conversas em múltiplos turnos.
- services/api/server/content/: bancos de conteúdo original. As lições narrativas estão em server/curriculum.py.
- apps/android/app/src/main/java/com/lexico/app/: LocalApi.kt, LearningApi.kt, DeviceSpeech.kt, MainActivity.kt, LearningHub.kt e ConversationHub.kt.
- apps/study/: cliente web para testes locais; training.js e conversations.js isolam os novos fluxos.
- apps/admin/: administração, dashboard e edição/importação de conteúdo.

## API v0.5
Todas as rotas começam com /api. GET retorna JSON, exceto backup SQLite. POST aceita objeto JSON e as origens devem coincidir com localhost. A versão usa um aluno por aparelho, sem acesso externo.

| Método | Rota | Função |
|---|---|---|
| GET | /health | Versão e status |
| GET / POST | /settings | Preferências |
| GET | /catalog?language=fr&level=A1 | Catálogo |
| GET | /lesson/:id | Lição |
| POST | /attempt, /complete | Resposta e conclusão |
| GET / POST | /words | Vocabulário de lições |
| POST | /words/custom, /review | Expressões próprias e agendamento |
| GET | /summary, /skills, /errors, /plan | Indicadores e sugestões por idioma |
| GET | /grammar?language=fr | Explicações, exercícios sem chave correta |
| POST | /grammar/answer | Correção e registro |
| GET / POST | /diagnostic | Questionário e submissão |
| GET | /diagnostic/latest?language=fr | Último resultado persistido |
| GET | /conversations?language=fr | Lista de situações |
| GET | /conversation/:id | Roteiro sem modelos de resposta |
| POST | /conversation/answer | Correção por turno |
| GET | /admin/export?language=fr | Pacote JSON |
| POST | /admin/import | Importação atômica; não substitui IDs existentes |
| POST | /admin/lesson, /admin/active | Edição e ativação |
| GET | /backup | Snapshot SQLite |

### Evolução e privacidade
Banco schema v4: tabelas anteriores preservadas; tabelas adicionais grammar_attempts, diagnostics e conversation_attempts. Use o backup consistente antes de atualizar. Estado de conversação por sessão é local ao cliente; resultados por turno persistem. Progresso de conversa mostra turnos que já foram reconhecidos, não avaliação de fluência. O caderno de erros considera tentativas objetivas de lições narrativas; erros gramaticais ficam na seção Gramática. Acerto objetivo não é proficiência: as questões são limitadas e o aluno vê modelos após responder.

Servidor em loopback com validação de Host e Origin; não há autenticação de apps locais. Não expor à internet. Respostas, textos, preferências e gravações futuras devem permanecer fora do Git. Nenhum provedor remoto, sincronização, IA conversacional, publicidade ou telemetria. Whisper opcional processa WAV no próprio Termux, por subprocesso sem shell, e remove arquivos temporários.

### Conteúdo
Pacote JSON contém format = "lexico-lessons-v1" e lessons (lista de objetos de lição). Exporte pelo painel para obter exemplo. Importe apenas material de sua autoria ou autorizado; IDs devem ser únicos e começam por fr- ou en-. Limite de 120 lições e 256 KiB por requisição. Para editar existente, use editor individual. O texto pessoal também pode ser incluído como lição preenchendo exercícios/tradução; a biblioteca independente de texto e áudio está disponível nas rotas de imersão.

## Novos módulos
- server/immersion.py: catálogo, SRT/TXT, glossário, estado de leitura, áudio em SQLite BLOB (HTTP Range).
- server/decks.py: banco determinístico de cartões derivados de lições, gramática e conversas; progresso independente de vocabulário pessoal.
- server/sessions.py: fotografia do plano por dia/idioma; eventos novos de treino determinam o estado das tarefas.
- server/speech.py: bridge local opcional whisper.cpp com validação WAV, timeout, execução serial e sem caminhos fornecidos por cliente.
- Android: ImmersionHub, LocalMediaPlayer, DeckHub, VoiceLab, VoiceRecorder; cliente web temporário possui leitor, baralhos e upload WAV opcional.

| Método | Rota | Função |
|---|---|---|
| GET / POST | /immersion | Materiais e importação |
| GET | /immersion/:id | Trechos, estado, áudio |
| POST | /immersion/state | Retomar, marcar, anotar, concluir trecho |
| POST | /immersion/archive | Arquivar/reativar |
| GET / HEAD / POST | /immersion/audio/:id | Áudio existente local ou anexação binária |
| GET | /immersion/lookup?language=fr&word=bonjour | Glossário exato |
| GET | /decks?language=fr | Contagens por nível |
| GET | /deck/queue?language=fr&level=A1 | Revisões e novos cartões |
| POST | /deck/review | Registrar autoavaliação |
| GET | /session?language=fr | Sessão atual |
| POST | /session/start | Criar/retomar sessão de hoje |
| GET | /speech/status | Estado da configuração Whisper |
| POST | /speech/transcribe?language=fr | WAV binário de gravação própria |

Nota: a sessão captura máximos dos IDs de evento em sua criação; só conta registros posteriores, evitando marcar tarefa por tentativa anterior. Os detalhes de cada cartão são determinísticos, regenerados a partir de materiais ativos; editar texto pode gerar novos IDs, sem apagar o histórico. O backup em SQLite é transmitido em blocos e inclui áudio. Sem fetch remoto de mídias e sem reconhecimento automático de fala na biblioteca. Ver docs/VOICE.md.

## Tutor v0.5
- GET /api/tutor?language=fr|en; GET /api/tutor/session/{id}; GET /api/tutor/status.
- POST /api/tutor/start, /api/tutor/answer, /api/tutor/finish; POST /api/tutor/tts (WAV, motor desktop opcional).
- Schema 5 adiciona tutor_sessions e tutor_turns; preserva o mesmo banco. O motor externo recebe somente texto.
- URL /admin/ aponta a apps/admin, /mobile/ a apps/study, com allowlist de diretórios.
