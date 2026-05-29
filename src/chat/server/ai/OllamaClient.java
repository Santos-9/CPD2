package chat.server.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Cliente HTTP para a API local do Ollama.
 * Usa java.net.http.HttpClient (Java SE, sem dependências externas).
 * Espera Ollama a correr em localhost:11434.
 */
public class OllamaClient {

    private static final String OLLAMA_URL = "http://localhost:11434/api/generate";
    private static final String DEFAULT_MODEL = "llama3.2:1b";
    private static final Duration TIMEOUT = Duration.ofSeconds(120);

    private final HttpClient httpClient;
    private final String model;

    public OllamaClient() {
        this(DEFAULT_MODEL);
    }

    public OllamaClient(String model) {
        this.model = model;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT)
                .build();
    }

    public String chat(String systemPrompt, String context, String userMessage) throws IOException, InterruptedException {
        String prompt = buildPrompt(systemPrompt, context, userMessage);
        String jsonBody = buildJsonBody(prompt);

        System.out.println("[OllamaClient] A enviar pedido ao modelo '" + model + "'...");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(OLLAMA_URL))
                .header("Content-Type", "application/json")
                .timeout(TIMEOUT)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        System.out.println("[OllamaClient] Status: " + response.statusCode());

        if (response.statusCode() != 200) {
            throw new IOException("Ollama status " + response.statusCode() + ": " + response.body());
        }

        String body = response.body();
        if (body == null || body.isBlank()) {
            throw new IOException("Resposta vazia do Ollama");
        }

        System.out.println("[OllamaClient] Resposta recebida (" + body.length() + " chars)");
        return parseResponse(body);
    }

    private String buildPrompt(String systemPrompt, String context, String userMessage) {
        StringBuilder sb = new StringBuilder();
        
        sb.append("### Instructions: ");
        if (systemPrompt != null && !systemPrompt.isBlank()) {
            sb.append(systemPrompt);
        } else {
            sb.append("You are a helpful assistant in a chat room. Help the users.");
        }
        sb.append("\n\n");

        if (context != null && !context.isBlank()) {
            sb.append("### Recent Conversation History:\n");
            sb.append(context);
            sb.append("\n\n");
        }

        sb.append("### Task: Respond to the message below as 'AI-Bot'.\n");
        sb.append("User Message: ").append(userMessage).append("\n");
        sb.append("AI-Bot:");
        return sb.toString();
    }

    private String buildJsonBody(String prompt) {
        String escaped = prompt
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");

        return "{\"model\":\"" + model + "\",\"prompt\":\"" + escaped + "\",\"stream\":false}";
    }

    private String parseResponse(String json) {
        String key = "\"response\":\"";
        int start = json.indexOf(key);
        if (start == -1) {
            key = "\"response\": \"";
            start = json.indexOf(key);
            if (start == -1) {
                System.err.println("[OllamaClient] Campo 'response' não encontrado no JSON: " + json.substring(0, Math.min(200, json.length())));
                return "Erro: resposta inesperada do Ollama";
            }
        }
        start += key.length();

        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escaped) {
                switch (c) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> {
                        sb.append('\\');
                        sb.append(c);
                    }
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString().trim();
    }
}
