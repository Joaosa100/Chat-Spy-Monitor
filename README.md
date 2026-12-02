# Chat-Spy-Monitor

Sistema de monitoramento de mensagens de um chat. Os usuários conversam por **Sockets**
através do **Espião**, que repassa todas as mensagens e, quando encontra palavras suspeitas,
envia uma notificação por **Java RMI** ao servidor do MOM. A notificação é publicada em um
tópico do **Apache ActiveMQ** (JMS) e mostrada na tela do **Mediador**, que assina esse tópico.

## Arquitetura

```
Usuário 1 ─┐
Usuário 2 ─┼─ Sockets ─► Espião ── RMI ──► ServidorMOM ── JMS ──► TOPICO_SUSPEITAS ──► Mediador
Usuário N ─┘            (filtra)          (objeto remoto)         (broker ActiveMQ)   (subscriber)
```

| Componente | Classe | Papel |
|---|---|---|
| Usuário | `chat.Usuario` | Cliente de sockets: envia mensagens e mostra a conversa |
| Espião | `chat.Espiao` | Servidor de sockets do chat; procura as palavras suspeitas e é o **cliente RMI** |
| Interface remota | `chat.NotificadorItf` | Método `notificar(Notificacao)` que o Espião invoca remotamente |
| Servidor MOM | `chat.ServidorMOM` | Objeto remoto: publica cada notificação no tópico (**Publisher**) |
| Registrador | `chat.Registrador` | Cria o servidor de nomes do RMI e registra nele o `ServidorMOM` |
| Mediador | `chat.Mediador` | **Subscriber** durável do tópico: mostra as notificações |

`chat.Config` guarda os endereços (Espião, servidor de nomes RMI e broker) e o nome do tópico.

As notificações são persistentes e a assinatura do Mediador é durável: se ele estiver fechado,
o broker guarda as notificações e as entrega quando ele abrir de novo.

## Requisitos

- Java 17 ou mais recente
- Maven 3.8 ou mais recente
- [Apache ActiveMQ Classic](https://activemq.apache.org/components/classic/download/) 5.18 ou mais recente

## Como executar

1. **Inicie o broker** (na pasta onde o ActiveMQ foi extraído):

   ```
   bin\activemq.bat start
   ```

   O console de administração fica em <http://localhost:8161/admin> (usuário `admin`, senha `admin`)
   e mostra o tópico, os assinantes e as mensagens guardadas.

2. **Gere o executável**:

   ```
   mvn package
   ```

3. **Inicie o servidor de nomes do RMI** (em outro terminal, na pasta do projeto):

   ```
   rmiregistry -J-cp -Jtarget/chat-spy-monitor.jar
   ```

   O `-J-cp` indica o jar para o `rmiregistry` conhecer a interface remota `NotificadorItf`.
   Este passo é opcional: se nenhum `rmiregistry` estiver rodando na porta 1099, o Registrador
   cria o servidor de nomes dentro do próprio processo.

4. **Inicie o servidor do MOM** (cria o objeto remoto e o registra no servidor de nomes):

   ```
   java -cp target/chat-spy-monitor.jar chat.Registrador
   ```

5. **Abra o Mediador**:

   ```
   java -cp target/chat-spy-monitor.jar chat.Mediador
   ```

6. **Abra o Espião** e informe as palavras suspeitas separadas por vírgula:

   ```
   java -cp target/chat-spy-monitor.jar chat.Espiao
   ```

7. **Abra um Usuário por janela** (quantos quiser):

   ```
   java -jar target/chat-spy-monitor.jar
   ```

> O Mediador precisa ter sido aberto ao menos uma vez para a assinatura durável existir no broker.
> A partir daí ele pode ser fechado e reaberto sem perder notificações. Só pode haver um Mediador
> aberto por vez, pois a assinatura usa um identificador fixo (`mediador`).

### Em mais de uma máquina

Acrescente as propriedades logo depois de `java` em cada comando:

| Onde | Propriedade |
|---|---|
| Usuário | `-Despiao.host=<ip do Espião>` |
| Espião | `-Drmi.host=<ip do servidor do MOM>` |
| Registrador | `-Djava.rmi.server.hostname=<ip desta máquina>` e, se o broker estiver em outra máquina, `-Dbroker.url=tcp://<ip do broker>:61616` |
| Mediador | `-Dbroker.url=tcp://<ip do broker>:61616` |
