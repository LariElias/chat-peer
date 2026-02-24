# 🌐 **Chat P2P Descentralizado em Java**  
Um sistema de chat descentralizado construído em Java, utilizando uma arquitetura Peer-to-Peer (P2P) não estruturada. Sem depender de um servidor central, cada instância atua simultaneamente como cliente e servidor, descobrindo novos participantes e propagando mensagens pela rede.

## 🏗️ **Arquitetura e Decisões Técnicas**  
Multithreading para I/O Assíncrono: O sistema utiliza threads dedicadas para entrada de usuário, aceitação de conexões e leitura de sockets, evitando que operações de I/O bloqueiem a aplicação.

Comunicação Segura entre Threads: Coleções nativas do Java como ConcurrentHashMap.newKeySet() e Collections.synchronizedList() garantem o acesso thread-safe ao histórico e à lista de peers, prevenindo condições de corrida.

Prevenção de Loop de Mensagens: Foi implementado um sistema de identificação única (UUID) para cada mensagem. Cada nó armazena os IDs já vistos (seenMessageIds), descartando mensagens repetidas e evitando o efeito de "tempestade de broadcast".

Descoberta Dinâmica (Gossip Protocol): Ao conectar a um nó na rede, as listas de contatos (knownPeers) são sincronizadas. Assim, os peers se propagam, permitindo conexões em cadeia.

Protocolo Customizado com Base64: Para evitar que caracteres especiais quebrem o parser de rede, as mensagens viajam estruturadas e o conteúdo de texto é codificado em Base64.

## 🚀 **Como Compilar e Rodar**  
O projeto utiliza o Gradle como ferramenta de automação. As instruções abaixo são voltadas para ambientes Windows.

1. Compilação
Abra o seu terminal, navegue até a pasta do projeto e execute a compilação das classes:

2. Execução (Cenário de Teste em Rede)
Para ver a rede P2P em ação, você precisará abrir 3 terminais diferentes e rodar a aplicação em cada um deles usando o seguinte comando base:

### Siga este roteiro de inicialização para testar a comunicação:

**Terminal A (O Primeiro Nó)**

Execute o comando base.

Nome do usuário: ana

Porta: 5000

Conectar a outro peer? n (Não)

**Terminal B (Conectando na Ana)**

Execute o comando base.

Nome do usuário: bia

Porta: 5001

Conectar a outro peer? s (Sim)

Host: localhost

Porta do peer: 5000

**Terminal C (Conectando na Bia, e descobrindo a Ana)**

Execute o comando base.

Nome do usuário: caio

Porta: 5002

Conectar a outro peer? s (Sim)

Host: localhost

Porta do peer: 5001

## 💬 **Testando os Comandos**  
Após estabelecer a rede com os 3 nós, você pode testar o envio de mensagens normais digitando no terminal. Além disso, os seguintes comandos estão disponíveis:

**/peers:** Lista todos os nós da rede que o seu terminal conhece atualmente. Se o Caio se conectou à Bia, ele deve descobrir a porta da Ana automaticamente!

**/history:** Imprime o histórico completo de mensagens recebidas e enviadas na sua sessão atual.

**/connect <host> <porta>:** Conecta manualmente a um peer em tempo de execução.

**/exit:** Encerra o nó de forma segura, avisando os outros peers antes de fechar o socket.
