# Roadmap priorizado — rumo à versão completa

## Agora: v0.4 (imersão e recuperação ativa)
- Trilha de 36 lições, 24 tópicos de gramática, diagnóstico por idioma, plano adaptado por regras, caderno de erros, vocabulário pessoal, 12 conversas.
- Biblioteca pessoal de textos e SRT com áudio autorizado, marcações, notas e dicionário local. Sessão diária persistente. 600 cartões de recuperação ativa e repetição espaçada. Laboratório de voz e bridge opcional whisper.cpp.
- Testes reais de API e persistência; sintaxe JS; workflows CI, debug e assinatura release.
- **Portão de entrega**: executar o CI remoto, resolver erros de compilação/lint, validar a experiência nativa no Edge 30 Ultra.

## P0 — aprendizado e fluência
1. Currículo com unidades e objetivos por habilidade (A1–C2), estruturas em espiral e vários exercícios independentes por estrutura. Revisão humana de traduções e explicações.
2. Diagnóstico de escuta e produção, além de gramática; não forçar salto de nível por poucas perguntas.
3. Expandir leitor: importação de outros formatos autorizados, glossário mais amplo, alinhamento de áudio revisável, transcrição automática opcional (base TXT/SRT já implementada).
4. Treino oral: integrar a gravação/Whisper à resposta de cada turno das conversas e exercícios; feedback de ritmo e pronúncia somente com método validado. Laboratório básico já implementado.
5. Evoluir o agendamento heurístico dos cartões, diversificar exercícios independentes, personalizar limite de cartões, incluir baralhos próprios e velocidades progressivas.
6. Expandir sessão diária persistente com metas personalizadas e duração real, objetivos de escuta e comunicação e métricas confiáveis por habilidade. Diferenciar conclusão, exposição e domínio.

## P1 — assistente local primeiro
- Interface extensível para provedor de tutor: diálogo e feedback offline por regras, assistente opcional com modelo local ou integração autorizada.
- Avaliar disponibilidade de CLI/API oficial e arquitetura ARM64 antes de prometer ChatGPT/Codex via Termux; confirmar autenticação, custo e latência. Não depender de captura de sessão, automação de login ou enviar credenciais no APK.
- Modo online opcional, com consentimento de conteúdo enviado e possibilidade de desativar. Sem exigência de internet para o currículo base.

## P1 — confiabilidade e Android
- Melhorar cache, restauração de sessões, filas de sincronização com servidor local e estado offline quando Termux estiver parado; considerar armazenamento local Android para eliminar dependência do processo.
- Acessibilidade, contraste, tamanhos de texto, suporte a leitor de tela, tablet e tema escuro.
- Revisar fluxo de instalação, atualização assinada, exportação/restauração e migração.
- Testes instrumentados e de interface em aparelho/emulador, além de testes de aceite e revisão pedagógica.

## P2 — expansão
Planos semanais, estatísticas de evolução sem exagero, conteúdos temáticos por interesses (cinema, tecnologia, design), metas flexíveis, possíveis idiomas adicionais, exportação interoperável. Não implementar "todas as funções" sem validar a experiência de aprendizagem.
