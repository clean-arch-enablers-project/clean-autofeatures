package com.cae.clean_autofeatures.autoauth;

import com.cae.clean_mapped_exceptions.specifics.InternalMappedException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertThrows;

class ScopeExpressionTest {

    @ParameterizedTest
    @ValueSource(strings = {"scope extra", "(scope", "((scope))"})
    void rejectsMalformedScopeExpressions(String expression) {
        assertThrows(InternalMappedException.class, () -> ScopeExpression.compile(expression, "Sync"));
    }
}
