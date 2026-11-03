package com.bigbuckz.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Prevents Jackson from truncating fractional account numbers during integer binding. */
public class AccountNumberDeserializer extends ValueDeserializer<Long> {

    @Override
    public Long deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return parser.getLongValue();
        }
        // Preserve compatibility with clients that submit digit-only numeric strings.
        if (parser.hasToken(JsonToken.VALUE_STRING)) {
            String value = parser.getString().trim();
            if (value.matches("[0-9]+")) {
                try {
                    return Long.valueOf(value);
                } catch (NumberFormatException ignored) {
                    // Report the same safe validation error for overflow and invalid formats.
                }
            }
        }
        return context.reportInputMismatch(
            Long.class, "Account number must be a positive whole number."
        );
    }
}
