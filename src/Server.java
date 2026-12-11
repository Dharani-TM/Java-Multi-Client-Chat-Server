import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Server {
    private final ServerSocket server;
    private final ExecutorService executor;
    private final ConcurrentHashMap<String, PrintWriter> clients = new ConcurrentHashMap<>();

    private final String usernameRegex = "^(?=.*[a-zA-Z])[a-zA-Z0-9_]+$";
    private final Pattern usernamePattern = Pattern.compile(usernameRegex);


    public Server(int port) {
        try {
            server = new ServerSocket(port);
            executor = Executors.newFixedThreadPool(4);
        } catch (IOException ex) {
            throw new RuntimeException("An error occured while trying to create the server " + ex.getMessage());
        }
    }

    // Start the server
    public void start() throws IOException {
        System.out.println("Listening for connections on the port: " + server.getLocalPort() + " and address: " + server.getLocalSocketAddress());

        while (true) {
            Socket clientSocket = server.accept();
            executor.execute(() -> processClient(clientSocket));
        }
    }

    public void processClient(Socket clientSocket) {
        String username = null;
        try (clientSocket;
             InputStreamReader isr = new InputStreamReader(clientSocket.getInputStream());
             BufferedReader reader = new BufferedReader(isr);
             PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true)) {

            writer.println("Welcome to the chat server, before you can talk, please choose a username: ");
            username = reader.readLine();

            if (username == null) {
                System.out.println("Client disconnected!");
                return;
            }

            PrintWriter existingWriter;
            do {
                // If the username is not valid, keep asking the user for a valid username
                // This prevents from breaking the map
                while (!usernameValid(username)) {
                    // Ask the client for a valid username again
                    writer.println("Invalid username! Try again: ");
                    username = reader.readLine();

                    // Client might disconnect during the retry
                    if (username == null) {
                        System.out.println("Client disconnected!");
                        return;
                    }
                }

                // always enforce that the username is always lowercase
                username = username.toLowerCase();

                // The username respects the validity of regex
                existingWriter = clients.putIfAbsent(username, writer);

                // If this is different then null, there's a user with the username already
                if (existingWriter != null) {
                    writer.println("Username already exists! Try again: ");
                    username = reader.readLine();

                    if (username == null) {
                        System.out.println("Client disconnected!");
                        return;
                    }
                }

            } while (existingWriter != null);

            writer.println(String.format("Welcome %s, you can now start chatting, type your message: ", username));

            String message;
            while ((message = reader.readLine()) != null) {

                // Signs the client out
                if (message.startsWith("/exit")) {
                    clients.remove(username);
                    break;
                }

                // Send message for all users in the server
                for (var entry : clients.entrySet()) {
                    if (!entry.getKey().equalsIgnoreCase(username)) {

                        PrintWriter client = entry.getValue();

                        // It's possible that we have a client that for some reason disconnected while we were broadcasting the message
                        // Broadcasting message is a loop operation, so we need to guard against that
                        if (!client.checkError()) {
                            entry.getValue().println(String.format("%s: %s ", username, message));
                        } else {
                            clients.remove(entry.getKey());
                        }
                    }
                }
                writer.println("Type your message: ");
            }
            System.out.println("Client disconnected gracefully!");

        } catch (IOException ex) {
            System.out.println("Client disconnected unexpectedly " + ex.getMessage());
        } finally {
            if (username != null) {
                clients.remove(username);
            }
        }
    }

    public boolean usernameValid(String name) {
        // This is example of shared nothing concurrency model, for demonstration purposes
        Matcher matcher = usernamePattern.matcher(name);
        return matcher.matches();
    }

    public void close() throws IOException {
        server.close();
        executor.shutdown();
    }
}
