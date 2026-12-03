package GUI;

public class Switchboard {
    
    String serverConnect(String string) {
        
        System.out.println("Replace this with server connection implementation");
        System.out.println(string);
        return string;

    }
    
    String serverDisconnect(String string) {
        
        System.out.println("Replace this with server disconnection implementation");
        System.out.println(string);
        return string;

    }

    String serverDisplayInfo() {
        
        String information = "Replace this with server information";
        System.out.println(information);
        return information; 

    }

    String lambdaRun(String string) {

        System.out.println("Replace this with running lambda implementation");
        return string;

    }

    String fileUpload(String string) {

        System.out.println("Replace this with file upload implementation");
        return string;

    }


    String fileDownload(String string) {

        System.out.println("Replace this with file download implementation");
        return string;

    }

    String fileDelete(String string) {

        System.out.println("Replace this with file delete implementation");
        return string;

    }

    String[] fileList() {
        String[] outList = {};
        System.out.println("Replace this with file list implementation");
        return outList;
    }

    // Wondering if this should take in an argument or not
    // Would this be regarding the history of *all* files or
    // just one specified file's history?
    String fileHistory() {

        System.out.println("Replace this with file history implementation");
        return "";

    }
}
