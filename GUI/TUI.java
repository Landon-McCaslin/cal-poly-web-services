package GUI;

import java.util.Scanner;

public class TUI { 
    public void run() {

        Switchboard switchboard = new Switchboard();
        Scanner scanner = new Scanner(System.in);

        String error = "Command not found. Type 'Help' for a list of commands.";
        String help = """
                    
                    
                -- COMMANDS --

                [server]
                - connect [string]      | Connects to server
                - disconnect [string]   | Disconnects from server
                - display               | Displays server connection info
                                        |
                [lambda]                |
                - run [string]          | Runs lambda
                                        |
                [file]                  |
                - download [string]     | Downloads file from server
                - upload [string]       | Uploads file to server
                - list                  | Lists server files
                - history               | Lists file edit / access history
                                        |
                - [quit] / [exit]       | Exits application
                - [help]                | Provides commands

            """;
                    



        System.out.println("Cal Poly Web Services TUI\n");
        System.out.println("Type 'Help' for a list of commands.");


        programLoop:
        while (true) {

            String text = scanner.nextLine().toLowerCase();

            if (text.isEmpty()) {
                System.out.println(error);
                continue;
            }

            if (text.indexOf(' ') != -1) {
                String[] splitText = text.split("\\s+");

                switch (splitText[0]) {

                    case "server":

                        if (splitText.length < 2) {
                            System.out.println(error);
                            break;
                        }
                        switch (splitText[1]) {

                            case "connect":
                                if (splitText.length < 3) {
                                    System.out.println(error);
                                    break;
                                }
                                switchboard.serverConnect(splitText[2]);
                                break;
                            case "disconnect":
                                if (splitText.length < 3) {
                                    System.out.println(error);
                                    break;
                                }
                                switchboard.serverDisconnect(splitText[2]);
                                break;
                            case "display":
                                switchboard.serverDisplayInfo();
                                break;
                        }
                        break;

                    case "lambda":

                        if (splitText.length < 3) {
                            System.out.println(error);
                            break;
                        }
                        switch (splitText[1]) {

                            case "run":
                                switchboard.lambdaRun(splitText[2]);
                                break;

                        }
                        break;

                    case "file":
                        if (splitText.length < 2) {
                            System.out.println(error);
                            break;
                        }

                        switch (splitText[1]) {

                            case "upload":
                                if (splitText.length < 3) {
                                    System.out.println(error);
                                    break;
                                }
                                switchboard.fileUpload(splitText[2]);
                                break;

                            case "download":
                                if (splitText.length < 3) {
                                    System.out.println(error);
                                    break;
                                }
                                switchboard.fileDownload(splitText[2]);
                                break;

                            case "delete":
                                if (splitText.length < 3) {
                                    System.out.println(error);
                                    break;
                                }
                                switchboard.fileDelete(splitText[2]);
                                break;

                            case "list":
                                switchboard.fileList();
                                break;

                            case "history":
                                switchboard.fileHistory();
                                break;

                        }
                        break;

                    default:
                        System.out.println(error);

                }


            } else { 

                switch (text) {

                    case "help":
                        System.out.println(help);
                        break;
                    case "exit":
                        System.out.println("Exiting.");
                        scanner.close();
                        break programLoop;
                    case "quit":
                        System.out.println("Exiting.");
                        scanner.close();
                        break programLoop;

                    default:
                        System.out.println(error);
                }

            }
        }
    }

}
