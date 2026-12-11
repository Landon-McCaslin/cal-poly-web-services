package org.example;

public class Main {
    static void main() {
        try {
            CommunicatorServer server = new CommunicatorServer(
                8080,
                new TestFileRequestHandler(),
                new GraalLambdaRequestHandler()
            );

            Communicator client = new Communicator("localhost", 8080);
            client.uploadFile("somefile", "somefile");
            client.downloadFile("somefile");
            
            LambdaResult result = client.runLambda("console.log('Hallo World!');");
            System.out.println("Return code: " + result.getReturnCode());
            System.out.println("Got back: " + result.getOutput());
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
