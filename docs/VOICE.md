# Voz local · instalação, privacidade e diagnóstico

## Pipeline
Microfone autorizado → captura PCM 16 kHz mono de até 30 s → whisper.cpp → transcrição editável → tutor guiado ou llama.cpp → correção + resposta → TTS offline → novo turno. No modo mãos livres, o envio automático só ocorre após opção explícita. É um fluxo alternado; áudio e microfone nunca deveriam ficar ativos juntos. O avatar indica os estados pronto, ouvindo, transcrevendo, pensando e falando.

O reconhecimento não atribui nota de pronúncia. O tutor guiado compara respostas com modelos autorais, não rejeita semanticamente toda variante. O tutor IA usa JSON restrito e não tem ferramentas; pode produzir sugestões inadequadas. A revisão automática pode ser desativada antes de começar uma sessão. Sessões e texto das respostas ficam no SQLite; áudio de transcrição é temporário.

## Perfis

| Perfil | STT | Diálogo | TTS |
|---|---|---|---|
| guided | Android offline opcional | modelos escritos | voz do sistema offline |
| whisper | Whisper tiny/base/small | modelos escritos | voz do sistema |
| mobile | Whisper base | Qwen3.5 2B Q4_K_M | Supertonic 3 via Debian PRoot opcional; Android offline como fallback |
| desktop | Whisper small | Qwen3 8B Q4_K_M | Supertonic 3 INT8 opcional via Sherpa |

No Edge 30 Ultra, comece com base ou tiny; limite duas threads por padrão para reduzir competição térmica, sem garantia de temperatura ou latência. O Qwen3.5 2B tem cerca de 1,28 GB de pesos; 8B Q4 cerca de 5 GB. A RAM em execução é maior. Use o modo guiado se a experiência ficar lenta. A RTX 3060 de 12 GB é candidata a executar o modelo 8B com GPU, dependendo de VRAM disponível e CUDA. O instalador não força CUDA.

## Instalação e retomada
`bash lexico setup mobile` baixa de fontes oficiais, fixa tags de código e valida hashes dos modelos Whisper/LLM antes de promover o arquivo .part. Reexecutar usa pesos válidos existentes; downloads interrompidos podem reiniciar. O TTS é opcional e seu APK/arquivo não possui checksum fixado neste projeto: vem da fonte indicada e exige revisão antes de instalar. Não redistribuímos pesos nem vozes. Revise as licenças de cada modelo, por exemplo OpenRAIL-M do Supertonic, antes de redistribuir ou mudar o uso.

`bash lexico doctor` verifica configuração/arquivos; não prova inferência ativa. Em caso de problema:
- log do llama.cpp: `.runtime/llama.log`; confira memória e existência do modelo.
- transcrição: veja status no painel, grave em ambiente quieto, confira se o pacote correto de idioma foi escolhido.
- áudio Android: o perfil mobile tenta instalar um Debian PRoot dedicado chamado `lexico-voice`, com Python venv e Sherpa ONNX 2.0.4. O motor atende FR e EN com o mesmo modelo. Não é necessário instalar Debian manualmente nem root; exige espaço adicional e internet na instalação. Se a instalação falhar, repita `bash lexico tts-mobile`; para evitar Debian use `LEXICO_NEURAL_TTS=0 bash lexico setup mobile`. O servidor fornece WAV local ao aplicativo.
- alternativa Android: instale voz offline nos ajustes de texto-para-fala, selecione o motor desejado. Os APKs da Sherpa são específicos por idioma e podem substituir uns aos outros; não prometemos instalação paralela. `bash lexico voice-apk fr` ou `bash lexico voice-apk en` baixa o pacote correspondente, sem instalar. Teste ambos antes de usar mãos livres.
- Termux: não mova o projeto para /sdcard; mantenha a sessão aberta; alterações de política de bateria são opcionais.
- Chrome desktop: permita microfone em localhost. Se não houver voz local, ative o TTS do servidor.
- Se o modelo não estiver pronto, continue no modo guiado. O app não chama serviços de voz online.

## PC como motor privado (opcional)
Execute `bash lexico setup desktop`, depois `bash lexico start` no PC. O llama.cpp escuta **apenas em loopback** na porta 8766 e possui token aleatório em `.runtime/llama.key`. O painel/API do Léxico fica igualmente somente local. Para conexão entre seus dispositivos, instale Tailscale nos dois e configure **Serve privado HTTPS** (não Funnel), seguindo a documentação oficial. Exemplo no PC: `tailscale serve --bg http://127.0.0.1:8766` (verifique o endereço informado no terminal).

No celular, rode `bash lexico remote`, informe a origem HTTPS privada e o conteúdo da chave do PC. A configuração fica em arquivo privado ignorado pelo Git, nunca no APK. Execute `bash lexico start`. Nesse perfil **somente o texto da conversa** vai ao seu PC; o reconhecimento e dados de estudo permanecem no telefone. Volte ao motor do aparelho com `bash lexico local`. Não abra portas no roteador e não habilite acesso público. A voz neural também pode ser instalada localmente no celular; a configuração remota não transfere áudio. O remoto necessita de conexão privada; a configuração não substitui autenticação do Tailscale.

## Teste real (checklist)
1. Instale; confirme que UI, microfone e os dois idiomas funcionam.
2. Desative rede e teste uma conversa guiada. Teste a mesma frase por texto e voz.
3. Inicie o modelo; teste cinco turnos FR e EN no A1 e B2. Compare resposta e sugestões com fontes confiáveis.
4. Registre o tempo de resposta mostrado em segundos e o tempo de inferência em ms. Registre também o tempo entre fala e resposta audível (cronômetro), bateria e temperatura do sistema antes/depois de cinco minutos de uso normal. Pare se o aparelho indicar superaquecimento.
5. Teste mãos livres com pausa, cancelamento e mudança de tela. Ruído e pausas naturais podem causar falsos inícios ou finais; use transcrição manual se necessário.
6. Confirme histórico e cartões após reiniciar. Use o painel para backup.

Testes automatizados cobrem contratos API, persistência, migração e motor simulado. Medidas e qualidade de inferência reais ainda não foram feitas neste hardware.

## Projetos externos
- https://github.com/ggml-org/whisper.cpp
- https://github.com/ggml-org/llama.cpp
- https://huggingface.co/unsloth/Qwen3.5-2B-GGUF
- https://huggingface.co/Qwen/Qwen3-8B-GGUF
- https://k2-fsa.github.io/sherpa/onnx/tts/supertonic.html
- https://tailscale.com/kb/1312/serve
- https://github.com/termux/proot-distro
