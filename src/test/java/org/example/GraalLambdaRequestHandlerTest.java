package org.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class GraalLambdaRequestHandlerTest {
    private final GraalLambdaRequestHandler handler = new GraalLambdaRequestHandler();

    @Test
    void capturesStandardOutputAndError() {
        LambdaResult result = handler.handleLambda("console.log('Hello, world'); console.error('warning');");

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("Hello, world\nwarning\n", result.getOutput());
    }

    @Test
    void succeedsWithoutConsoleOutput() {
        LambdaResult result = handler.handleLambda("1 + 2;");

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("", result.getOutput());
    }

    @Test
    void returnsSyntaxErrors() {
        LambdaResult result = handler.handleLambda("const = ;");

        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, result.getReturnCode(), result.getOutput());
        assertTrue(result.getOutput().contains("SyntaxError"), result.getOutput());
    }

    @Test
    void preservesOutputBeforeRuntimeErrors() {
        LambdaResult result = handler.handleLambda("print('before'); throw new Error('broken');");

        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, result.getReturnCode(), result.getOutput());
        assertTrue(result.getOutput().startsWith("before\n"), result.getOutput());
        assertTrue(result.getOutput().contains("broken"), result.getOutput());
    }

    @Test
    void cancelsInfiniteLoopsAndAllowsSubsequentExecution() {
        long start = System.nanoTime();
        LambdaResult result = handler.handleLambda("while (true) {}");

        assertEquals(GraalLambdaRequestHandler.RESOURCE_LIMIT, result.getReturnCode(), result.getOutput());
        assertTrue(Duration.ofNanos(System.nanoTime() - start).compareTo(Duration.ofSeconds(20)) < 0);
        assertEquals(GraalLambdaRequestHandler.SUCCESS, handler.handleLambda("print('still running');").getReturnCode());
    }

    @Test
    void deniesJavaFileAndNetworkAccess() {
        for (String className : new String[] {"java.lang.System", "java.nio.file.Files", "java.net.Socket"}) {
            LambdaResult result = handler.handleLambda("Java.type('" + className + "');");

            assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, result.getReturnCode(), result.getOutput());
        }
        LambdaResult result = handler.handleLambda("load('https://example.com/script.js');");
        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, result.getReturnCode(), result.getOutput());
    }

    @Test
    void cancelsExcessiveOutput() {
        LambdaResult result = handler.handleLambda("while (true) { print('x'.repeat(1024)); }");

        assertEquals(GraalLambdaRequestHandler.RESOURCE_LIMIT, result.getReturnCode(), result.getOutput());
        assertTrue(result.getOutput().length() < 70_000);
    }

    @Test
    void doesNotShareGlobalsBetweenRequests() {
        assertEquals(GraalLambdaRequestHandler.SUCCESS,
                handler.handleLambda("globalThis.secret = 'private';").getReturnCode());

        LambdaResult result = handler.handleLambda("print(typeof secret);");

        assertEquals(GraalLambdaRequestHandler.SUCCESS, result.getReturnCode(), result.getOutput());
        assertEquals("undefined\n", result.getOutput());
    }

    @Test
    void boundsGuestErrorMessages() {
        LambdaResult result = handler.handleLambda("throw new Error('x'.repeat(100_000));");

        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, result.getReturnCode(), result.getOutput());
        assertTrue(result.getOutput().length() <= 4096);
    }

    @Test
    void reportsMissingSource() {
        LambdaResult result = handler.handleLambda(null);

        assertEquals(GraalLambdaRequestHandler.SCRIPT_ERROR, result.getReturnCode());
        assertFalse(result.getOutput().isBlank());
    }
}
