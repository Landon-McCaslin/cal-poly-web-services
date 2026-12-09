package org.example;

public class Main {
    static void main() {
        try {
            CommunicatorServer server = new CommunicatorServer(8080, new TestFileRequestHandler());
            Communicator client = new Communicator("localhost", 8080);
            client.uploadFile("somefile", "somefile");
            client.downloadFile("somefile");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
