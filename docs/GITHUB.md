# Publicação e builds
Repositório público: https://github.com/eoNaho/lexico. Não acrescente uma licença de código sem escolher seus termos. Não publique dados de estudo, gravações, tokens, modelos baixados ou chaves de assinatura.

## Desenvolvimento e atualização

```sh
git clone https://github.com/eoNaho/lexico.git
cd lexico
git status
bash scripts/check.sh
```

Antes de enviar mudanças, verifique o diff e confira se `data/`, keystores, logs, APKs e outros dados pessoais não aparecem em `git status`. Autentique-se com seu método habitual, nunca colocando tokens nos arquivos, URLs ou commits.

## CI e APK
Na aba Actions, execute Android debug build com Run workflow, ou abra uma PR. Após sucesso, baixe o artefato Lexico-debug-N, extraia o APK e instale no aparelho. A build debug é para testes. Chaves debug de runners distintos podem impedir atualização por cima; use uma assinatura estável para instalar versões futuras. Se o job falhar, consulte logs e os relatórios de lint/testes; não declare a build pronta até corrigir.

## Assinatura de desenvolvimento pessoal
O workflow Signed Android release é manual e **não** publica uma release automaticamente. Para um APK que possa ser atualizado preservando a mesma identidade, use uma chave PKCS12 própria. Gere-a em ambiente privado com JDK (`keytool -genkeypair -storetype PKCS12 -keystore lexico-release.p12 -alias lexico -keyalg RSA -keysize 3072 -validity 10000`). Guarde uma cópia segura fora do Git. A perda da chave impede atualizações assinadas com a mesma identidade.

Configure os quatro segredos do repositório:
- LEXICO_KEYSTORE_BASE64: conteúdo base64 do arquivo PKCS12
- LEXICO_STORE_PASSWORD: senha do armazenamento
- LEXICO_KEY_ALIAS: alias escolhido
- LEXICO_KEY_PASSWORD: senha da chave (para PKCS12, normalmente a mesma do armazenamento)

Nunca envie esses valores em chat, logs ou código. Faça a configuração diretamente na área Secrets and variables → Actions do seu repositório. O job materializa a chave temporariamente, compila, verifica assinatura e entrega o APK como artefato. O workflow ainda não foi executado neste ambiente. A cada versão aumente versionCode.

## Critérios para marcar uma versão utilizável
1. CI local e na nuvem verde.
2. APK compilado e instalado no Edge 30 Ultra; abrir com Termux ligado e desligado.
3. Testar leitura, escuta, digitação, fala (quando suportada), troca de idiomas, plano, diagnóstico, conversas, revisão e restauração do backup.
4. Testar modo avião, permissão de microfone negada e voz offline indisponível.
5. Confirmar atualização do APK com assinatura estável e preservar dados do servidor.
6. Revisar conteúdo pedagógico e remover/adaptar opções confusas antes de expansão.
