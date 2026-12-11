import java.io.IOException;

public class ClientApplication {
    public static void main(String[] args) {
        Client client = new Client("localhost", 5000);
        client.start();
    }
}