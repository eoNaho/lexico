# Voz offline — Android e Whisper opcional

O aprendizado principal não utiliza IA generativa. Há três componentes:
1. Android TTS: lê frases e responde ao aluno com vozes locais instaladas. A disponibilidade de francês/inglês depende do sistema. O cliente web usa vozes locais quando disponíveis.
2. Reconhecimento Android: transcreve a fala no aparelho quando o pacote offline e API Android necessários existem. Pode ser usado nas atividades e no diálogo guiado.
3. Whisper.cpp opcional: transcreve a gravação local do Laboratório de voz; o app envia WAV mono PCM 16 kHz 16 bits ao processo Termux em 127.0.0.1. O cliente web aceita um WAV próprio já existente. Não há streaming em tempo real nem tutor livre.

## Instalar
No Termux, a partir da pasta lexico, execute somente se desejar baixar o modelo:
```sh
bash scripts/setup-whisper-termux.sh tiny
bash start-with-whisper.sh
```
O script usa o repositório oficial ggml-org/whisper.cpp, compila pelo CMake e baixa o modelo multilíngue tiny. Para testar um modelo maior, use base. Não use arquivos .en para francês. A instalação exige internet, espaço livre e pode aquecer o celular; não execute em paralelo com outras tarefas pesadas. O desempenho e a compatibilidade da compilação no Motorola ainda precisam ser avaliados. O sistema não baixa o modelo automaticamente ao estudar.

Alternativa: compile whisper.cpp por conta própria e configure caminhos locais absolutos em LEXICO_WHISPER_BIN e LEXICO_WHISPER_MODEL antes de executar start-termux.sh. Nunca passe caminho de executável ou shell pelo HTTP. Consulte:
- https://github.com/ggml-org/whisper.cpp
- https://github.com/ggml-org/whisper.cpp/blob/master/examples/cli/README.md

O bridge usa CLI com -m, -f, -l, -t 2, -otxt, -of, -nt e -nf. O timeout é 180 segundos; processamento serial. Isso foi desenvolvido seguindo a interface CLI documentada, mas ainda não executado com um binário/modelo real neste ambiente.

## Privacidade e limitações
A gravação nativa é temporária, com limite de 30 segundos, mantida em cache privado do aplicativo; é descartada ao sair da tela ou substituir a gravação. Se o processo for encerrado abruptamente, o cache pode permanecer até a limpeza do Android. Recomenda-se descartar antes de sair. No Termux, o WAV fica em diretório temporário durante a transcrição e é removido ao concluir; não é inserido no banco. O bridge recusa WAV inválido, incompleto e silêncio digital evidente. Isso NÃO detecta fala de maneira confiável nem evita toda alucinação do modelo.

Whisper reconhece palavras — não sintetiza áudio, não conversa sozinho e não mede pronúncia. TTS offline e conversas roteirizadas oferecem interlocução básica, sem IA generativa. Uma resposta reconhecida não prova pronúncia correta. Não se atribui nota fonética sem avaliação validada.
