# NF-e modelo 55 — plano técnico e estado

## Contexto do repositório

O sistema é um monólito modular com Java 25, Spring Boot 4.1.2, PostgreSQL,
Spring Data JPA e Flyway no backend, e Next.js 16.4.3, React 19.3 e TypeScript no
frontend. Já existem cadastro de clientes, vendas, autenticação JWT por tipos de
conta (`SYSTEM_ADMINISTRATOR` e `COMPANY`), isolamento multiempresa por
`company_id`, tratamento padronizado de erros e trilha de auditoria. Esta
implementação reutiliza essas convenções e não duplica vendas nem compradores.

## Plano de implementação

1. Persistir o inventário rastreável de aves e a configuração fiscal do emitente.
2. Modelar rascunhos NF-e e itens vinculados à venda, com reserva transacional
   de número por série/ambiente, idempotência e histórico de tentativas.
3. Fixar um pacote oficial de schemas vigente, gerar e validar XML, assinar com
   certificado A1 em memória e implementar o transporte SOAP da SVRS atrás de
   interfaces separadas por ambiente.
4. Persistir respostas e XML processado, gerar DANFE, implementar eventos,
   endpoints documentados e as telas Next.js em português.
5. Homologar no ambiente oficial antes de habilitar qualquer emissão real.

## Entregue nesta etapa

Foi criado o cadastro de aves em `/api/v1/fiscal/birds` (POST, GET paginado e
GET por identificador). A anilha é única por empresa no banco
(`uq_birds_company_band_number` em `(company_id, band_number)`), persistindo
espécie, nomes, sexo, data de nascimento e registros ambientais dentro do tenant
da empresa autenticada. A criação registra auditoria; todos os endpoints exigem
uma conta `COMPANY` autenticada (`ROLE_COMPANY`). As migrações Flyway `V21`,
`V23` e `V24` estruturam o armazenamento multiempresa do inventário e da
configuração do emitente (`fiscal_issuer_settings` com `UNIQUE (company_id)`).
A configuração do emitente ainda não é exposta pela API e a tabela não contém
senha de certificado.

As respostas incluem a identificação de fauna necessária para a futura
descrição do item DANFE. O cadastro não muda sozinho a situação de uma ave:
isso será feito junto com o ciclo de vida da nota em uma transação posterior.

## Fontes oficiais consultadas

- Portal Nacional, [MOC 7.0 — Anexo I (leiaute NF-e/NFC-e)](https://www.nfe.fazenda.gov.br/PORTAl/exibirArquivo.aspx?AspxAutoDetectCookieSupport=1&conteudo=J+I+v4eN00E%3D).
- Portal Nacional, [schemas XML oficiais](https://www.nfe.fazenda.gov.br/portal/listaConteudo.aspx?AspxAutoDetectCookieSupport=1&tipoConteudo=BMPFMBoln3w%3D), que apresenta pacotes 010h e Notas Técnicas 2026.008/2026.005 em novembro de 2026.
- Portal Nacional, [relação de Web Services](https://www.nfe.fazenda.gov.br/pOrtal/webServices.aspx?AspxAutoDetectCookieSupport=1&tipoConteudo=OUC%2FYVNWZfo%3D), que lista RJ entre as UFs atendidas pela SVRS para os demais serviços NF-e.
- SVRS, [serviços NF-e](https://dfe-portal.svrs.rs.gov.br/NFE/Servicos) e [disponibilidade](https://dfe-portal.svrs.rs.gov.br/NFE/Disponibilidade).

Essas páginas são fontes mutáveis. Antes da implementação do serializador e do
cliente SOAP, é necessário baixar e versionar os schemas oficiais atuais e
confirmar nos WSDLs os serviços e endpoints de homologação/produção usados pelo
RJ. Não foi incluído endpoint inferido nem simulada uma resposta de autorização.

## Dependências e limites operacionais

Não foi adicionada biblioteca fiscal de terceiros nesta etapa. A pilha Java já
usa Bouncy Castle 1.86 (licença MIT) para criptografia, mas isso sozinho não
implementa assinatura XMLDSig ou integração NF-e. A seleção de biblioteca deve
verificar suporte a Java 25, manutenção, licença e compatibilidade com o perfil
XMLDSig exigido pela NF-e antes de adicionar dependências.

Para transmissão real ainda são necessários: credenciamento do emitente no RJ,
definição fiscal revisada (CRT, CFOP, NCM, CST/CSOSN, tributação e regras de
operação), certificado A1 válido, pacote de schemas/WSDLs oficiais instalados e
configuração isolada dos ambientes. O certificado e sua senha devem ser
montados em segredo no runtime; nunca devem ser enviados à API web nem gravados
em logs. A3 requer middleware/token e interação com dispositivo, não sendo
equivalente a um arquivo PKCS#12.

Até completar esses pontos, o sistema não oferece emissão, autorização,
cancelamento, CC-e, inutilização, XML fiscal ou DANFE. O cadastro de ave não é
uma nota fiscal e não deve ser apresentado como documento autorizado.
