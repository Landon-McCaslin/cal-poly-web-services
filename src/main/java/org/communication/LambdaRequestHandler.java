package org.communication;

/**
 * Handler for client requests to the server for running lambdas.
 *
 * @author Evan Overman
 * @version 1.0.0
 */
public interface LambdaRequestHandler {
    /**
     * Handle a request to run a script as a lambda.
     */
    LambdaResult handleLambda(String scriptText);
}
