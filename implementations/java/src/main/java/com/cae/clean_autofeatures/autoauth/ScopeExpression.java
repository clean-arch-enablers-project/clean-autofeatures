package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;

import java.util.Set;
import java.util.function.Predicate;

/** Compiles the framework's scope expression syntax into an immutable predicate. */
final class ScopeExpression {

    private final String expression;
    private final String useCaseName;
    private int cursor;

    private ScopeExpression(String expression, String useCaseName) {
        this.expression = expression;
        this.useCaseName = useCaseName;
    }

    static Predicate<Set<String>> compile(String expression, String useCaseName) {
        var parser = new ScopeExpression(expression, useCaseName);
        var scopes = parser.parseOr(false);
        if (parser.cursor != expression.length()) {
            throw parser.invalid("Unexpected token");
        }
        return scopes;
    }

    private Predicate<Set<String>> parseOr(boolean grouped) {
        var predicate = this.parseAnd(grouped);
        while (this.consume("||")) {
            predicate = predicate.or(this.parseAnd(grouped));
        }
        return predicate;
    }

    private Predicate<Set<String>> parseAnd(boolean grouped) {
        var predicate = this.parseUnary(grouped);
        while (this.consume("&&")) {
            predicate = predicate.and(this.parseUnary(grouped));
        }
        return predicate;
    }

    private Predicate<Set<String>> parseUnary(boolean grouped) {
        if (this.consume("!")) {
            return this.parseUnary(grouped).negate();
        }
        if (this.consume("(")) {
            return this.parseGroup(grouped);
        }
        return this.parseScope();
    }

    private Predicate<Set<String>> parseGroup(boolean grouped) {
        if (grouped) {
            throw this.invalid("Nested parentheses are not supported");
        }
        var predicate = this.parseOr(true);
        if (!this.consume(")")) {
            throw this.invalid("Expected a closing parenthesis");
        }
        return predicate;
    }

    private Predicate<Set<String>> parseScope() {
        int start = this.cursor;
        while (this.cursor < this.expression.length() && isScopeCharacter(this.expression.charAt(this.cursor))) {
            this.cursor++;
        }
        if (start == this.cursor) {
            throw this.invalid("Expected a scope");
        }
        String scope = this.expression.substring(start, this.cursor);
        return values -> values.contains(scope);
    }

    private boolean consume(String token) {
        while (this.cursor < this.expression.length() && Character.isWhitespace(this.expression.charAt(this.cursor))) {
            this.cursor++;
        }
        if (!this.expression.startsWith(token, this.cursor)) {
            return false;
        }
        this.cursor += token.length();
        return true;
    }

    private static boolean isScopeCharacter(char character) {
        return !Character.isWhitespace(character) && "()&|!".indexOf(character) < 0;
    }

    private InternalMappedException invalid(String reason) {
        return new InternalMappedException("Invalid Autoauth scope expression",
                this.useCaseName + " at character " + (this.cursor + 1) + ". " + reason);
    }
}
