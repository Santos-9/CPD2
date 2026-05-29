# Chat Distribuído — CPD 2025/2026

Sistema de chat cliente-servidor em Java 21 utilizando TCP com virtual threads, bloqueios manuais, salas AI (Ollama), e reconexão automática com tokens.

## Requisitos

- **Java 21** ou superior
- **Ollama** (opcional, para salas AI) — `brew install ollama` / [ollama.ai](https://ollama.ai)

## Compilação

```bash
make
```

Ou manualmente:

```bash
mkdir -p out
javac -d out $(find src -name "*.java")
```

## Execução

### Servidor

```bash
make server
# ou
java -cp out chat.server.Server --port 9090
```

### Cliente

```bash
make client
# ou
java -cp out chat.client.Client --host localhost --port 9090
```

### Ollama (para salas AI)

```bash
ollama serve                # Terminal separado
ollama pull llama3.2:1b     # Descarregar modelo
```

## Comandos do Cliente

| Comando | Descrição |
|---------|-----------|
| `/join <sala>` | Entrar numa sala |
| `/leave [sala]` | Sair da sala ativa ou especificada |
| `/create <nome> [ai]` | Criar uma sala (opcionalmente AI) |
| `/rooms` | Listar todas as salas |
| `/room [sala]` | Ver ou mudar a sala ativa |
| `/help` | Mostrar ajuda |
| `/quit` | Desconectar |
| `<texto>` | Enviar mensagem na sala ativa |

## Arquitetura

### Concorrência
- **Virtual Threads (Java 21)**: Cada conexão de cliente é processada por virtual threads (reader + writer).
- **Bloqueios Manuais**: Todas as estruturas de dados partilhadas usam `ReentrantReadWriteLock` e `ReentrantLock` (sem `ConcurrentHashMap` ou outras coleções thread-safe).
- **Slow Clients**: Cada cliente tem uma `MessageQueue` (fila com lock+condition) própria. O broadcast nunca bloqueia — se a fila encher, descarta mensagens antigas.

### Tolerância a Falhas
- **Tokens de Sessão**: Após login, o servidor envia um token UUID. O cliente usa-o para reconectar sem re-autenticação.
- **Rotação de Tokens**: A cada reconexão, o token antigo é invalidado e um novo é emitido.
- **Persistência de Sessão**: O token é guardado em ficheiro (`~/.chat_session`), permitindo reconexão mesmo após o processo do cliente terminar.
- **Reconexão Automática**: O cliente detecta a perda de conexão e tenta reconectar automaticamente com backoff.

### Salas AI
- Salas com o sufixo `ai` na criação (`/create minha-sala ai`) ligam-se ao Ollama local.
- Cada mensagem do utilizador gera um prompt com o contexto da conversa (últimas 20 mensagens).
- A resposta do LLM é transmitida a todos os membros da sala.

## Estrutura do Projeto

```
src/
├── chat/
│   ├── common/protocol/     # Message, MessageType, Protocol (serialização)
│   ├── server/
│   │   ├── Server.java      # Main do servidor
│   │   ├── ClientHandler.java
│   │   ├── auth/            # AuthManager, TokenManager, User, SessionInfo
│   │   ├── room/            # Room, AIRoom, RoomManager
│   │   ├── ai/              # OllamaClient
│   │   └── concurrency/     # GuardedMap, GuardedSet, GuardedList, MessageQueue
│   └── client/
│       ├── Client.java      # Main do cliente
│       ├── ConnectionManager.java
│       ├── InputHandler.java
│       └── OutputHandler.java
```

## Autores

- Grupo XX — CPD 2025/2026, FEUP
