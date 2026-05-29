package chat.common.protocol;

import java.io.*;
import java.net.Socket;

/**
 * Serialização/deserialização do protocolo.
 * Formato: TYPE|sender|room|content|timestamp\n
 * Campos separados por '|', com escaping para evitar conflitos.
 */
public final class Protocol {

    private static final String SEPARATOR = "|";
    private static final String ESCAPED_SEPARATOR = "\\|";
    private static final String NEWLINE_ESCAPE = "\\n";

    private Protocol() {}

    public static String serialize(Message msg) {
        StringBuilder sb = new StringBuilder();
        sb.append(msg.type().name());
        sb.append(SEPARATOR);
        sb.append(escape(msg.sender()));
        sb.append(SEPARATOR);
        sb.append(escape(msg.room()));
        sb.append(SEPARATOR);
        sb.append(escape(msg.content()));
        sb.append(SEPARATOR);
        sb.append(msg.timestamp());
        return sb.toString();
    }

    public static Message deserialize(String line) {
        if (line == null || line.isBlank()) return null;

        String[] parts = splitFields(line, 5);
        if (parts.length < 5) {
            throw new IllegalArgumentException("Malformed message: " + line);
        }

        MessageType type = MessageType.valueOf(parts[0]);
        String sender = unescape(parts[1]);
        String room = unescape(parts[2]);
        String content = unescape(parts[3]);
        long timestamp = Long.parseLong(parts[4]);

        return new Message(type, sender, room, content, timestamp);
    }

    public static BufferedReader reader(Socket socket) throws IOException {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), "UTF-8"));
    }

    public static BufferedWriter writer(Socket socket) throws IOException {
        return new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));
    }

    public static void send(BufferedWriter writer, Message msg) throws IOException {
        String serialized = serialize(msg);
        writer.write(serialized);
        writer.newLine();
        writer.flush();
    }

    public static Message receive(BufferedReader reader) throws IOException {
        String line = reader.readLine();
        if (line == null) return null;
        return deserialize(line);
    }

    private static String escape(String value) {
        if (value == null) return "";
        return value
            .replace("\\", "\\\\")
            .replace("|", ESCAPED_SEPARATOR)
            .replace("\n", NEWLINE_ESCAPE)
            .replace("\r", "");
    }

    private static String unescape(String value) {
        if (value == null || value.isEmpty()) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(i + 1);
                switch (next) {
                    case '|' -> { sb.append('|'); i++; }
                    case 'n' -> { sb.append('\n'); i++; }
                    case '\\' -> { sb.append('\\'); i++; }
                    default -> sb.append(c);
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String[] splitFields(String line, int count) {
        String[] result = new String[count];
        int fieldIndex = 0;
        int start = 0;

        for (int i = 0; i < line.length() && fieldIndex < count - 1; i++) {
            if (line.charAt(i) == '|' && (i == 0 || line.charAt(i - 1) != '\\')) {
                result[fieldIndex++] = line.substring(start, i);
                start = i + 1;
            }
        }
        result[fieldIndex] = line.substring(start);

        for (int i = fieldIndex + 1; i < count; i++) {
            result[i] = "";
        }

        return result;
    }
}
