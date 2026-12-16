package org.communication;

import java.security.InvalidParameterException;

/**
 * Result of running a lambda.
 * 
 * @author Evan Overman
 * @version 1.0.0
 */
public class LambdaResult {
    private int returnCode;
    private String output;

    /**
     * Create a new `LambdaResult` given the success of the lambda's script and
     * its textual output.
     */
    public LambdaResult(int returnCode, String output) {
        this.returnCode = returnCode;
        this.output = output;
    }

    /**
     * Turn the result of serializing a `LambdaResult` back into a `LambdaResult`.
     */
    public static LambdaResult deserialize(String serial) {
        String[] parts = serial.split("\n", 2);

        if (parts.length != 2) {
            throw new InvalidParameterException();
        }
        
        int returnCode = Integer.parseInt(parts[0]);
        return new LambdaResult(returnCode, parts[1]);
    }

    /**
     * Serialize this `LambdaResult` into text.
     */
    public String serialize() {
        return returnCode + "\n" + output;
    }

    /**
     * Did the lambda succeed?
     */
    public int getReturnCode() {
        return returnCode;
    }

    /**
     * The textual console output of the lambda.
     */
    public String getOutput() {
        return output;
    }
}
