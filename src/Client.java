import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.Scanner;

public class Client {
    private final Socket client;

    public Client(String host, int port) {
        try {
            client = new Socket(host, port);
            // This thread is designed to process messages broadcasted by the server
            new Thread(() -> processServerMessages(client)).start();
        } catch (IOException ex) {
            throw new RuntimeException("An error occurred while trying to connect the server " + ex.getMessage());
        }
    }

    public void processServerMessages(Socket server) {
        try(server;
            InputStreamReader isr = new InputStreamReader(server.getInputStream());
            BufferedReader reader = new BufferedReader(isr)) {

            String message;
            while ((message = reader.readLine()) != null) {
                    System.out.println(message);
            }
        } catch (IOException ex) {
            System.out.println("Server disconnected " + ex.getMessage());
        }
    }

    public void start() {
        boolean canWrite = true;
        Scanner scanner = new Scanner(System.in);

        try (client;
            PrintWriter writer = new PrintWriter(client.getOutputStream(), true)
        ){
            while(canWrite) {
                String message = scanner.nextLine();

                if (message.equalsIgnoreCase("/exit")) {
                    canWrite = false;
                    writer.println("/exit");
                } else {
                    writer.println(message);
                }
            }
        } catch (IOException ex) {
            System.out.println("An error occurred while writing to the server " + ex.getMessage());
        }

    }

    // After the client does everything he needs to do, we simply close
    public void close() throws IOException {
        client.close();
    }
}
