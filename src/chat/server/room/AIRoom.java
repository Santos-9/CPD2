package chat.server.room;

import chat.common.protocol.Message;
import chat.common.protocol.MessageType;
import chat.server.ai.OllamaClient;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Sala de chat com AI. Apenas mensagens TEXT são enviadas ao Ollama
 * com as últimas 20 mensagens como contexto. A resposta do LLM é
 * broadcastada a todos os membros. Corre numa virtual thread separada
 * para não bloquear o broadcast.
 */
public class AIRoom extends Room {

    private static final String AI_BOT_NAME = "AI-Bot";
    private final OllamaClient ollama;
    private final String prompt;

    public AIRoom(String name) {
        this(name, null);
    }

    public AIRoom(String name, String prompt) {
        super(name, true);
        this.ollama = new OllamaClient();
        this.prompt = prompt;
    }

    @Override
    public void broadcast(Message msg) {
        super.broadcast(msg);

        if (msg.type() == MessageType.TEXT
                && msg.sender() != null
                && !msg.sender().equals(AI_BOT_NAME)) {
            Thread.startVirtualThread(() -> {
                try {
                    List<Message> history = getHistory();
                    int start = Math.max(0, history.size() - 20);
                    String context = history.subList(start, history.size()).stream()
                        .filter(m -> m.type() == MessageType.TEXT)
                        .map(m -> m.sender() + ": " + m.content())
                        .collect(Collectors.joining("\n"));

                    String response = ollama.chat(prompt, context, msg.content());
                    if (response != null && !response.isBlank()) {
                        Message aiMsg = Message.text(AI_BOT_NAME, getName(), response);
                        super.broadcast(aiMsg);
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    String errorDetail = e.getClass().getSimpleName() + ": " + e.getMessage();
                    System.err.println("[AIRoom] Erro: " + errorDetail);
                    Message errorMsg = Message.text(AI_BOT_NAME, getName(),
                        "Erro ao contactar o LLM. (" + errorDetail + ")");
                    super.broadcast(errorMsg);
                }
            });
        }
    }
}
