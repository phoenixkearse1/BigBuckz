package com.bigbuckz.dto;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

/** Prevents Jackson from truncating fractional account numbers during integer binding. */
public class AccountNumberDeserializer extends ValueDeserializer<Integer> {

    @Override
    public Integer deserialize(JsonParser parser, DeserializationContext context) {
        if (parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
            return parser.getIntValue();
        }
        // Preserve compatibility with clients that submit digit-only numeric strings.
        if (parser.hasToken(JsonToken.VALUE_STRING)) {
            String value = parser.getString().trim();
            if (value.matches("[0-9]+")) {
                try {
                    return Integer.valueOf(value);
                } catch (NumberFormatException ignored) {
                    // Report the same safe validation error for overflow and invalid formats.
                }
            }
        }
        return context.reportInputMismatch(
            Integer.class, "Account number must be a positive whole number."
        );
    }
}
