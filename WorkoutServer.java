import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

public class WorkoutServer {

    // File where workouts are stored (CSV format)
    private static final String DATA_FILE = "workouts.csv";

    public static void main(String[] args) throws Exception {
        int port = 8000;
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);

        // Serve the homepage
        server.createContext("/", new StaticFileHandler("public/index.html"));

        // API endpoints
        server.createContext("/workouts", new WorkoutsHandler());

        server.setExecutor(null);
        System.out.println("Server running at http://localhost:" + port);
        server.start();
    }

    // Serves a single static file (our index.html)
    static class StaticFileHandler implements HttpHandler {
        private final String filePath;

        StaticFileHandler(String filePath) {
            this.filePath = filePath;
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!exchange.getRequestMethod().equalsIgnoreCase("GET")) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            Path path = Paths.get(filePath);
            if (!Files.exists(path)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            byte[] bytes = Files.readAllBytes(path);
            Headers headers = exchange.getResponseHeaders();
            headers.set("Content-Type", "text/html; charset=utf-8");

            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }
    }

    // Handles GET /workouts (list) and POST /workouts (save)
    static class WorkoutsHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String method = exchange.getRequestMethod().toUpperCase();

            // Allow fetch requests from the same origin
            Headers headers = exchange.getResponseHeaders();
            headers.set("Content-Type", "text/plain; charset=utf-8");

            if (method.equals("GET")) {
                handleGet(exchange);
            } else if (method.equals("POST")) {
                handlePost(exchange);
            } else {
                exchange.sendResponseHeaders(405, -1);
            }
        }

        private void handleGet(HttpExchange exchange) throws IOException {
            File f = new File(DATA_FILE);
            String content;

            if (!f.exists()) {
                content = "";
            } else {
                content = Files.readString(f.toPath(), StandardCharsets.UTF_8);
            }

            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        }

        private void handlePost(HttpExchange exchange) throws IOException {
            // Read JSON body as text
            String body;
            try (InputStream is = exchange.getRequestBody()) {
                body = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }

            // Very simple parsing (good enough for this project stage)
            // Expected keys: date, type, distance, duration, notes
            String date = getJsonValue(body, "date");
            String type = getJsonValue(body, "type");
            String distance = getJsonValue(body, "distance");
            String duration = getJsonValue(body, "duration");
            String notes = getJsonValue(body, "notes");

            // Convert commas/newlines so CSV stays clean
            notes = sanitizeCsv(notes);
            type = sanitizeCsv(type);

            // CSV line format
            String line = String.format("%s,%s,%s,%s,%s%n", date, type, distance, duration, notes);

            // Append to file
            try (FileWriter fw = new FileWriter(DATA_FILE, true)) {
                fw.write(line);
            }

            exchange.sendResponseHeaders(200, -1);
        }

        // Extracts a value from a simple JSON string like {"key":"value"}
        private String getJsonValue(String json, String key) {
            String pattern = "\"" + key + "\"";
            int i = json.indexOf(pattern);
            if (i == -1) return "";
            int colon = json.indexOf(":", i);
            if (colon == -1) return "";

            // find start of value (skip spaces)
            int start = colon + 1;
            while (start < json.length() && Character.isWhitespace(json.charAt(start))) start++;

            // handle quoted strings
            if (start < json.length() && json.charAt(start) == '"') {
                start++;
                int end = json.indexOf("\"", start);
                if (end == -1) return "";
                return json.substring(start, end);
            }

            // handle numbers (unquoted)
            int end = start;
            while (end < json.length() && ",}".indexOf(json.charAt(end)) == -1) end++;
            return json.substring(start, end).trim();
        }

        private String sanitizeCsv(String s) {
            if (s == null) return "";
            return s.replace(",", " ").replace("\n", " ").replace("\r", " ");
        }
    }
}
