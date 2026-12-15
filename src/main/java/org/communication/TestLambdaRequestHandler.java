package org.communication;

/**
 * Test handler for client requests to the server for running lambdas.
 *
 * @author Evan Overman
 * @version 1.0.0
 */
public class TestLambdaRequestHandler implements LambdaRequestHandler {
    public LambdaResult handleLambda(String scriptText) {
        System.out.println("Got request to run this script: " + scriptText);
        return new LambdaResult(0, "Some output");
    }
}
