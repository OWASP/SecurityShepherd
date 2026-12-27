package org.w3c.tidy;

/**
 * Thrown by {@link Lexer#ungetToken()} when the parser keeps pushing the same token back without
 * reading any more input, which would otherwise go on until the heap is full. Added to the vendored
 * jtidy r938 source for OWASP Security Shepherd issue #1002; it is not part of upstream jtidy.
 */
public class ParserStalledException extends RuntimeException
{

    private static final long serialVersionUID = 1L;

    /**
     * @param message what stalled
     */
    public ParserStalledException(String message)
    {
        super(message);
    }
}
